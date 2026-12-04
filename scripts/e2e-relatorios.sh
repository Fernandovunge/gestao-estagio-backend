#!/usr/bin/env bash
# Percurso dos relatórios (passos 1 a 3) contra uma base temporária.
# Cria a base gestao_estagios_e2e_rel, arranca a aplicação na porta 8088 com o email desligado,
# regista e aprova uma empresa e descarrega o relatório em PDF e Excel; verifica também o período inválido, o acesso
# e a preferência do envio semanal (o envio em si não, porque o email está desligado); depois, como a coordenação,
# descarrega os relatórios do ano letivo em PDF e Excel e os mensais (geral, estudantes, orientadores) com e sem mês.
# Uso: bash scripts/e2e-relatorios.sh
set -uo pipefail
cd "$(dirname "$0")/.."

getv() { grep -E "^$1=" .env | head -1 | cut -d= -f2-; }
export PGPASSWORD="$(getv DB_PASSWORD)"
DB_H=$(getv DB_HOST); DB_P=$(getv DB_PORT); DB_U=$(getv DB_USER)
BASE=gestao_estagios_e2e_rel
PORTA=8088
API="http://localhost:$PORTA/api"
TMP=$(mktemp -d)
LOG="$TMP/app.log"
R="$TMP/resposta"
H="$TMP/cabecalhos"
FALHAS=0
PID=""

limpar() {
  [ -n "$PID" ] && kill "$PID" 2>/dev/null && wait "$PID" 2>/dev/null
  psql -q -h "$DB_H" -p "$DB_P" -U "$DB_U" -d postgres -c "drop database if exists $BASE" >/dev/null 2>&1
  rm -rf "$TMP"
}
trap limpar EXIT

pedido() {
  local metodo=$1 caminho=$2 token=$3; shift 3
  local auth=()
  [ -n "$token" ] && auth=(-H "Authorization: Bearer $token")
  C=$(curl -s -o "$R" -D "$H" -w "%{http_code}" -X "$metodo" "${auth[@]}" "$@" "$API$caminho")
}
json() { pedido "$1" "$2" "$3" -H "Content-Type: application/json" -d "$4"; }
campo() { python3 -c "import json,sys; d=json.load(open('$R')); print(eval(sys.argv[1], {'d': d}))" "$1"; }
passo() {
  local nome=$1 esperado=$2 cond=${3:-} ok=1
  [ "$C" = "$esperado" ] || ok=0
  if [ $ok = 1 ] && [ -n "$cond" ]; then eval "$cond" >/dev/null 2>&1 || ok=0; fi
  if [ $ok = 1 ]; then echo "OK      $nome"
  else echo "FALHOU  $nome: código $C (esperado $esperado) $(head -c 300 "$R" | tr -d '\0')"; FALHAS=$((FALHAS+1)); fi
}
login() { json POST /auth/login "" "{\"identificador\":\"$1\",\"senha\":\"$2\"}"; }
trocar_senha() { json POST /auth/alterar-senha "$1" "{\"senhaAtual\":\"$2\",\"novaSenha\":\"$3\"}"; campo "d['token']"; }

# ---------- arranque ----------
psql -q -h "$DB_H" -p "$DB_P" -U "$DB_U" -d postgres \
  -c "drop database if exists $BASE" -c "create database $BASE" >/dev/null 2>&1
./mvnw -o -q package -DskipTests || { echo "A compilação falhou"; exit 1; }
BOOT_SENHA='ArranqueE2e#Kz27'
STORAGE_DIR="$TMP/storage" java -jar target/gestao-estagios-0.0.1-SNAPSHOT.jar --spring.mail.host= \
  --app.bootstrap-admin.senha="$BOOT_SENHA" \
  --server.port=$PORTA --spring.datasource.url="jdbc:postgresql://$DB_H:$DB_P/$BASE" \
  --app.seguranca.limite-ip-por-minuto=1000 >"$LOG" 2>&1 &
PID=$!
for _ in $(seq 1 60); do
  grep -qE "Conta inicial de administrador criada|APPLICATION FAILED" "$LOG" && break; sleep 1
done
grep -q "Conta inicial de administrador criada" "$LOG" || { echo "A aplicação não arrancou"; tail -30 "$LOG"; exit 1; }

SENHA="SenhaForte#2026"
DIA() { TZ=Africa/Luanda date -d "$1 days" +%F; }

# ---------- dados ----------
login "$(getv BOOTSTRAP_ADMIN_EMAIL)" "$BOOT_SENHA"
ADMIN=$(trocar_senha "$(campo "d['token']")" "$BOOT_SENHA" "$SENHA")
json POST /empresas "" "{\"nome\":\"Kianda Tech\",\"nif\":\"5417000801\",\"emailContacto\":\"rh@kianda.ao\",\"senha\":\"$SENHA\"}"; EMP=$(campo "d['id']")
pedido POST "/empresas/$EMP/aprovar" "$ADMIN"
login rh@kianda.ao "$SENHA"; EX=$(campo "d['token']")
json POST /vagas "$EX" "{\"titulo\":\"Backend Java\",\"descricao\":\"Estágio\",\"areaFormacao\":\"Informática\",\"modalidade\":\"HIBRIDO\",\"numeroVagas\":2,\"dataLimiteCandidatura\":\"$(DIA 20)\"}"
V=$(campo "d['id']"); pedido PATCH "/vagas/$V/publicar" "$EX"; passo "vaga publicada" 200

# ---------- relatórios ----------
DE=$(DIA -7); ATE=$(DIA -1)
pedido GET "/relatorios/empresa?de=$DE&ate=$ATE&formato=pdf" "$EX"
passo "PDF descarregado" 200 '[ "$(head -c 4 "$R")" = "%PDF" ] && grep -qi "content-disposition: attachment" "$H"'
pedido GET "/relatorios/empresa?de=$DE&ate=$ATE&formato=xlsx" "$EX"
passo "Excel descarregado" 200 '[ "$(head -c 2 "$R")" = "PK" ] && grep -qi "\.xlsx" "$H"'
pedido GET "/relatorios/empresa?de=$ATE&ate=$DE&formato=pdf" "$EX"; passo "início depois do fim dá 422" 422
pedido GET "/relatorios/empresa?de=$DE&ate=$(DIA 1)&formato=pdf" "$EX"; passo "fim no futuro dá 422" 422
pedido GET "/relatorios/empresa?de=$DE&ate=$ATE&formato=doc" "$EX"; passo "formato desconhecido dá 400" 400
pedido GET "/relatorios/empresa?de=$DE&ate=$ATE&formato=pdf" "$ADMIN"; passo "ADMIN não descarrega o da empresa (403)" 403
C=$(curl -s -o "$R" -w "%{http_code}" "$API/relatorios/empresa?de=$DE&ate=$ATE&formato=pdf"); passo "sem token dá 401" 401
# ---------- envio semanal (preferência) ----------
pedido GET "/relatorios/empresa/envio-semanal" "$EX"
passo "envio semanal ligado por omissão" 200 '[ "$(campo "d[\"ligado\"]")" = "True" ] && [ "$(campo "d[\"email\"]")" = "rh@kianda.ao" ]'
json PUT "/relatorios/empresa/envio-semanal" "$EX" '{"ligado":false}'
passo "desligar o envio semanal" 200 '[ "$(campo "d[\"ligado\"]")" = "False" ]'
pedido GET "/relatorios/empresa/envio-semanal" "$EX"; passo "fica desligado" 200 '[ "$(campo "d[\"ligado\"]")" = "False" ]'
json PUT "/relatorios/empresa/envio-semanal" "$EX" '{}'; passo "sem o campo ligado dá 400" 400
pedido GET "/relatorios/empresa/envio-semanal" "$ADMIN"; passo "ADMIN não vê a preferência da empresa (403)" 403

# ---------- relatórios da coordenação (passo 3) ----------
json POST /usuarios/instituicao "$ADMIN" '{"nomeCompleto":"Coordenação","email":"coord@insutec.ao"}'; TMPC=$(campo "d['senhaTemporaria']")
login coord@insutec.ao "$TMPC"; COORD=$(trocar_senha "$(campo "d['token']")" "$TMPC" "$SENHA")
pedido GET "/relatorios/coordenacao/mapa?formato=pdf" "$COORD"; passo "sem ano letivo ativo dá 422" 422
json POST /cursos "$COORD" '{"nome":"Engenharia Informática","sigla":"EI"}'; CURSO=$(campo "d['id']")
json POST /estudantes "$COORD" "{\"nomeCompleto\":\"Ana Estudante\",\"email\":\"ana@insutec.ao\",\"numeroEstudante\":\"INF001\",\"cursoId\":$CURSO,\"anoCurricular\":4}"
passo "estudante criado" 201
json POST /anos-letivos "$COORD" "{\"designacao\":\"2026/2027\",\"inicio\":\"$(DIA -60)\",\"fim\":\"$(DIA 260)\",\"etapas\":[
 {\"tipo\":\"REGISTO_DOCUMENTACAO\",\"inicio\":\"$(DIA -60)\",\"fim\":\"$(DIA -50)\"},
 {\"tipo\":\"CANDIDATURAS\",\"inicio\":\"$(DIA -49)\",\"fim\":\"$(DIA -30)\"},
 {\"tipo\":\"PREPARACAO\",\"inicio\":\"$(DIA -29)\",\"fim\":\"$(DIA 10)\"},
 {\"tipo\":\"ESTAGIOS\",\"inicio\":\"$(DIA 11)\",\"fim\":\"$(DIA 200)\"},
 {\"tipo\":\"RELATORIOS_AVALIACAO\",\"inicio\":\"$(DIA 201)\",\"fim\":\"$(DIA 260)\"}]}"
passo "ano letivo criado" 201; ANO=$(campo "d['id']")
for T in pauta mapa sem-estagio taxa horas entidades documentacao; do
  pedido GET "/relatorios/coordenacao/$T?formato=pdf" "$COORD"
  passo "$T em PDF" 200 '[ "$(head -c 4 "$R")" = "%PDF" ] && grep -qi "content-disposition: attachment" "$H"'
  pedido GET "/relatorios/coordenacao/$T?anoLetivoId=$ANO&cursoId=$CURSO&formato=xlsx" "$COORD"
  passo "$T em Excel, de um curso" 200 '[ "$(head -c 2 "$R")" = "PK" ] && grep -qi "_2026-2027_Engenharia_Informatica\.xlsx" "$H"'
done
MES=$(date +%Y-%m); MES_ANTERIOR=$(date -d "$(date +%Y-%m-01) -1 month" +%Y-%m)
for T in geral estudantes orientadores; do
  pedido GET "/relatorios/coordenacao/$T?formato=pdf" "$COORD"
  passo "$T em PDF, do mês atual" 200 '[ "$(head -c 4 "$R")" = "%PDF" ] && grep -qi "_'"$MES"'\.pdf" "$H"'
done
pedido GET "/relatorios/coordenacao/geral?mes=$MES_ANTERIOR&formato=pdf" "$COORD"
passo "geral do mês anterior" 200 '[ "$(head -c 4 "$R")" = "%PDF" ] && grep -qi "_'"$MES_ANTERIOR"'\.pdf" "$H"'
pedido GET "/relatorios/coordenacao/orientadores?anoLetivoId=$ANO&cursoId=$CURSO&mes=$MES&formato=xlsx" "$COORD"
passo "orientadores em Excel, de um curso" 200 '[ "$(head -c 2 "$R")" = "PK" ] && grep -qi "_'"$MES"'_Engenharia_Informatica\.xlsx" "$H"'
pedido GET "/relatorios/coordenacao/geral?formato=xlsx" "$COORD"; passo "geral em Excel dá 422" 422
pedido GET "/relatorios/coordenacao/estudantes?mes=2000-01&formato=pdf" "$COORD"; passo "mês fora do ano letivo dá 422" 422
pedido GET "/relatorios/coordenacao/geral?mes=2026-13&formato=pdf" "$COORD"; passo "mês mal escrito dá 400" 400
json POST /orientadores "$COORD" '{"nomeCompleto":"Luís Almeida","email":"luis@insutec.ao","departamento":"Informática"}'
passo "orientador criado" 201; ORI=$(campo "d['id']")
pedido GET "/relatorios/coordenacao/declaracao-orientacao/$ORI?anoLetivoId=$ANO" "$COORD"
passo "declaração sem estágios avaliados dá 422" 422
pedido GET "/relatorios/coordenacao/declaracao-orientacao/999999" "$COORD"; passo "declaração de orientador inexistente dá 404" 404
pedido GET "/relatorios/coordenacao/declaracao-orientacao/$ORI" "$ADMIN"; passo "ADMIN não emite a declaração (403)" 403
pedido GET "/relatorios/coordenacao/inexistente?formato=pdf" "$COORD"; passo "relatório desconhecido dá 400" 400
pedido GET "/relatorios/coordenacao/mapa?anoLetivoId=999999&formato=pdf" "$COORD"; passo "ano letivo inexistente dá 404" 404
pedido GET "/relatorios/coordenacao/mapa?cursoId=999999&formato=pdf" "$COORD"; passo "curso inexistente dá 404" 404
pedido GET "/relatorios/coordenacao/mapa?formato=pdf" "$EX"; passo "EMPRESA não descarrega os da coordenação (403)" 403
pedido GET "/relatorios/coordenacao/mapa?formato=pdf" "$ADMIN"; passo "ADMIN não descarrega os da coordenação (403)" 403

pedido GET "/seguranca/acessos?evento=RELATORIO_EMITIDO" "$ADMIN"
passo "emissão fica no registo de acessos" 200 '[ "$(campo "d[\"totalElements\"]")" = "21" ]'

C=200; grep -qE " ERROR " "$LOG" && C=500; printf '{}' > "$R"
passo "log sem erros" 200

echo
if [ $FALHAS = 0 ]; then echo "TODOS OS PASSOS OK"; exit 0
else echo "$FALHAS PASSO(S) FALHARAM"; grep -E "ERROR|Exception" "$LOG" | head -10; exit 1; fi

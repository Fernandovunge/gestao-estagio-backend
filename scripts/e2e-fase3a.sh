#!/usr/bin/env bash
# Percurso da Fase 3 (tipos com origem e validação, ano letivo, painel da coordenação) numa base temporária.
# Cria a base gestao_estagios_e2e_fase3a, arranca a aplicação na porta 8096,
# corre o percurso e apaga tudo no fim (também em caso de erro).
# Uso: bash scripts/e2e-fase3a.sh
set -uo pipefail
cd "$(dirname "$0")/.."

getv() { grep -E "^$1=" .env | head -1 | cut -d= -f2-; }
export PGPASSWORD="$(getv DB_PASSWORD)"
DB_H=$(getv DB_HOST); DB_P=$(getv DB_PORT); DB_U=$(getv DB_USER)
BASE=gestao_estagios_e2e_fase3a
PORTA=8096
API="http://localhost:$PORTA/api"
TMP=$(mktemp -d)
LOG="$TMP/app.log"
R="$TMP/resposta"
FALHAS=0
PID=""

limpar() {
  [ -n "$PID" ] && kill "$PID" 2>/dev/null && wait "$PID" 2>/dev/null
  psql -q -h "$DB_H" -p "$DB_P" -U "$DB_U" -d postgres -c "drop database if exists $BASE" >/dev/null 2>&1
  rm -rf "$TMP"
}
trap limpar EXIT

# ---------- utilitários ----------
# pedido METODO CAMINHO TOKEN [args curl...]  -> define $C (código) e grava o corpo em $R
pedido() {
  local metodo=$1 caminho=$2 token=$3; shift 3
  local auth=()
  [ -n "$token" ] && auth=(-H "Authorization: Bearer $token")
  C=$(curl -s -o "$R" -w "%{http_code}" -X "$metodo" "${auth[@]}" "$@" "$API$caminho")
}
json() { pedido "$1" "$2" "$3" -H "Content-Type: application/json" -d "$4"; }
campo() { python3 -c "import json,sys; d=json.load(open('$R')); print(eval(sys.argv[1], {'d': d}))" "$1"; }

passo() {  # passo NOME CODIGO_ESPERADO [expressão python que deve ser True]
  local nome=$1 esperado=$2 cond=${3:-}
  local ok=1
  [ "$C" = "$esperado" ] || ok=0
  if [ $ok = 1 ] && [ -n "$cond" ]; then
    [ "$(campo "$cond" 2>/dev/null)" = "True" ] || ok=0
  fi
  if [ $ok = 1 ]; then echo "OK      $nome"
  else echo "FALHOU  $nome: código $C (esperado $esperado) $(head -c 300 "$R")"; FALHAS=$((FALHAS+1)); fi
}

login() { json POST /auth/login "" "{\"identificador\":\"$1\",\"senha\":\"$2\"}"; }
trocar_senha() {  # trocar_senha TOKEN ATUAL NOVA -> imprime novo token
  json POST /auth/alterar-senha "$1" "{\"senhaAtual\":\"$2\",\"novaSenha\":\"$3\"}"
  campo "d['token']"
}
pdf() { printf '%%PDF-1.4\n1 0 obj<</Type/Catalog/Pages 2 0 R>>endobj\n2 0 obj<</Type/Pages/Kids[3 0 R]/Count 1>>endobj\n3 0 obj<</Type/Page/Parent 2 0 R/MediaBox[0 0 612 792]>>endobj\ntrailer<</Root 1 0 R>>\n%%%%EOF\n' > "$1"; }

# ---------- arranque ----------
psql -q -h "$DB_H" -p "$DB_P" -U "$DB_U" -d postgres \
  -c "drop database if exists $BASE" -c "create database $BASE" >/dev/null 2>&1
./mvnw -o -q package -DskipTests || { echo "A compilação falhou"; exit 1; }

# ADMIN inicial do teste com uma senha forte própria (não depende do .env; spec senhas fortes 2026-11-20).
BOOT_SENHA='ArranqueE2e#Kz27'
STORAGE_DIR="$TMP/storage" java -jar target/gestao-estagios-0.0.1-SNAPSHOT.jar --spring.mail.host= \
  --app.bootstrap-admin.senha="$BOOT_SENHA" \
  --server.port=$PORTA --spring.datasource.url="jdbc:postgresql://$DB_H:$DB_P/$BASE" \
  --app.seguranca.limite-ip-por-minuto=1000 >"$LOG" 2>&1 &
PID=$!
for _ in $(seq 1 60); do
  grep -qE "Conta inicial de administrador criada|APPLICATION FAILED" "$LOG" && break; sleep 1
done
# O admin inicial é criado logo depois de "Started": esperar por ele evita um 401 no primeiro login.
grep -q "Conta inicial de administrador criada" "$LOG" || { echo "A aplicação não arrancou"; tail -30 "$LOG"; exit 1; }

pdf "$TMP/doc.pdf"
SENHA="SenhaForte#2026"
sql() { psql -q -At -h "$DB_H" -p "$DB_P" -U "$DB_U" -d "$BASE" -c "$1"; }
HOJE=$(TZ=Africa/Luanda date +%F)
DAQUI() { TZ=Africa/Luanda date -d "$1 days" +%F; }
AMANHA_ISO=$(date -d "+1 day" +%Y-%m-%dT10:00:00%:z)
ONTEM_ISO=$(date -d "-1 day" +%Y-%m-%dT10:00:00%:z)

# ---------- preparação ----------
login "$(getv BOOTSTRAP_ADMIN_EMAIL)" "$BOOT_SENHA"
ADMIN=$(trocar_senha "$(campo "d['token']")" "$BOOT_SENHA" "$SENHA")
json POST /usuarios/instituicao "$ADMIN" '{"nomeCompleto":"Coordenação","email":"coord@insutec.ao"}'; TMPC=$(campo "d['senhaTemporaria']")
login coord@insutec.ao "$TMPC"; COORD=$(trocar_senha "$(campo "d['token']")" "$TMPC" "$SENHA")
json POST /cursos "$COORD" '{"nome":"Engenharia Informática","sigla":"EI"}'; CURSO=$(campo "d['id']")

# ---------- tipos de documento com origem ----------
json POST /tipos-documento "$COORD" '{"nome":"Declaração de frequência","obrigatorio":true,"visivelParaEmpresa":true,"origem":"INSTITUICAO"}'
passo "tipo do INSUTEC não exige validação" 201 "d['origem'] == 'INSTITUICAO' and d['exigeValidacao'] == False"; T_FREQ=$(campo "d['id']")
json POST /tipos-documento "$COORD" '{"nome":"Declaração com notas","obrigatorio":true,"visivelParaEmpresa":true,"origem":"INSTITUICAO"}'; T_NOTAS=$(campo "d['id']")
json POST /tipos-documento "$COORD" '{"nome":"Bilhete de identidade","obrigatorio":true,"exigeValidacao":false}'
passo "BI do estudante sem validação" 201 "d['origem'] == 'ESTUDANTE' and d['exigeValidacao'] == False"; T_BI=$(campo "d['id']")
json POST /tipos-documento "$COORD" '{"nome":"Carta de recomendação","obrigatorio":false}'
passo "carta exige validação por omissão" 201 "d['exigeValidacao'] == True"; T_CARTA=$(campo "d['id']")

criar_estudante() {  # criar_estudante NUMERO EMAIL -> imprime "id token"
  json POST /estudantes "$COORD" "{\"nomeCompleto\":\"Estudante $1\",\"email\":\"$2\",\"numeroEstudante\":\"$1\",\"cursoId\":$CURSO,\"anoCurricular\":4}"
  local id tmp tok; id=$(campo "d['id']"); tmp=$(campo "d['senhaTemporaria']")
  login "$1" "$tmp"; tok=$(trocar_senha "$(campo "d['token']")" "$tmp" "$SENHA")
  echo "$id $tok"
}
read EA_ID EA < <(criar_estudante INF3A01 a@insutec.ao)
read EB_ID EB < <(criar_estudante INF3A14 b@insutec.ao)

# ---------- ano letivo ----------
ANO_JSON="{\"designacao\":\"2026/2027\",\"inicio\":\"$(DAQUI -45)\",\"fim\":\"$(DAQUI 270)\",\"etapas\":[
 {\"tipo\":\"REGISTO_DOCUMENTACAO\",\"inicio\":\"$(DAQUI -45)\",\"fim\":\"$(DAQUI 1)\"},
 {\"tipo\":\"CANDIDATURAS\",\"inicio\":\"$(DAQUI -29)\",\"fim\":\"$(DAQUI 31)\"},
 {\"tipo\":\"PREPARACAO\",\"inicio\":\"$(DAQUI 32)\",\"fim\":\"$(DAQUI 77)\"},
 {\"tipo\":\"ESTAGIOS\",\"inicio\":\"$(DAQUI 80)\",\"fim\":\"$(DAQUI 210)\"},
 {\"tipo\":\"RELATORIOS_AVALIACAO\",\"inicio\":\"$(DAQUI 213)\",\"fim\":\"$(DAQUI 270)\"}]}"
json POST /anos-letivos "$COORD" "$ANO_JSON"
passo "primeiro ano letivo fica ativo, etapa atual candidaturas" 201 "d['ativo'] and d['etapaAtual'] == 'CANDIDATURAS' and d['diasAteFimEtapa'] == 31"
json POST /anos-letivos "$COORD" "$ANO_JSON"; passo "ano letivo repetido dá 409" 409

pedido GET /painel/coordenacao "$COORD"
passo "painel com o ano letivo" 200 "d['anoLetivo']['etapaAtual'] == 'CANDIDATURAS' and d['totais']['cursosAtivos'] == 1 and set(d['pendentes']) == {'cartasPorValidar','estagiosSemOrientador'}"

# ---------- o estudante envia tudo, incluindo as declarações do INSUTEC ----------
enviar() { pedido POST "/estudantes/me/documentos/$2" "$1" -F "ficheiro=@$TMP/doc.pdf;type=application/pdf"; }
enviar "$EA" "$T_BI"; passo "BI sem validação fica validado" 201 "d['estado'] == 'VALIDADO' and d['origemValidacao'] == 'DISPENSADA'"
enviar "$EA" "$T_FREQ"; passo "declaração do INSUTEC enviada pelo estudante fica entregue sem validação" 201 "d['estado'] == 'VALIDADO' and d['origemValidacao'] == 'DISPENSADA'"
enviar "$EA" "$T_NOTAS"; passo "declaração com notas também" 201 "d['estado'] == 'VALIDADO'"
enviar "$EA" "$T_NOTAS"; passo "pode substituir enquanto não tem estágio" 201
enviar "$EB" "$T_BI"
pedido GET /documentos/pendentes "$COORD"; passo "nada disto entra na fila de validação" 200 "d['totalElements'] == 0"

json POST /empresas "" '{"nome":"Tech Angola","nif":"5417000301","emailContacto":"rh@tech.ao"}'; EMP_ID=$(campo "d['id']")
pedido POST "/empresas/$EMP_ID/aprovar" "$ADMIN"; TOKC=$(campo "d['linkAtivacao'].split('token=')[1]")
json POST /empresas/ativar-conta "" "{\"token\":\"$TOKC\",\"definirSenha\":\"$SENHA\"}"
login rh@tech.ao "$SENHA"; EMP=$(campo "d['token']")
json POST /vagas "$EMP" "{\"titulo\":\"Backend\",\"descricao\":\"Estágio\",\"areaFormacao\":\"Informática\",\"modalidade\":\"HIBRIDO\",\"numeroVagas\":1,\"dataLimiteCandidatura\":\"$(DAQUI 20)\"}"
VAGA=$(campo "d['id']"); pedido PATCH "/vagas/$VAGA/publicar" "$EMP"

json POST "/vagas/$VAGA/candidaturas" "$EB" '{}'
passo "sem as declarações não se candidata" 422 "'Declaração com notas' in d['mensagem'] and 'Declaração de frequência' in d['mensagem']"
json POST "/vagas/$VAGA/candidaturas" "$EA" '{}'; passo "com tudo entregue candidata-se" 201; CAND=$(campo "d['id']")
pedido GET "/candidaturas/$CAND/candidato/documentos" "$EMP"
passo "empresa vê as declarações com o rótulo do INSUTEC" 200 "sorted(x['tipoNome'] for x in d if x['origem'] == 'INSTITUICAO') == ['Declaração com notas','Declaração de frequência']"

# ---------- carta: fila de validação ----------
enviar "$EA" "$T_CARTA"; passo "carta fica pendente" 201 "d['estado'] == 'PENDENTE'"
pedido GET /documentos/pendentes "$COORD"; passo "fila só com a carta" 200 "d['totalElements'] == 1 and d['content'][0]['tipoNome'] == 'Carta de recomendação'"

# ---------- painel e regra "apto" ----------
pedido GET /estudantes/me/perfil "$EA"; A_APTO=$(campo "d['documentacao']['podeCandidatar']")
pedido GET /estudantes/me/perfil "$EB"; B_APTO=$(campo "d['documentacao']['podeCandidatar']")
pedido GET /painel/coordenacao "$COORD"
passo "painel: aptos por curso iguais à situação documental (A=$A_APTO, B=$B_APTO)" 200 "d['porCurso'][0]['aptos'] == [$A_APTO, $B_APTO].count(True) == 1 and d['porCurso'][0]['estudantes'] == 2"
passo "painel: candidaturas, carta e totais" 200 "d['candidaturas']['porAnalisar'] == 1 and d['porCurso'][0]['candidaturas'] == 1 and d['pendentes']['cartasPorValidar'] == 1 and d['totais']['empresas'] == 1 and d['totais']['empresasAprovadas'] == 1"
pedido GET /painel/coordenacao "$EA"; passo "estudante não vê o painel" 403

# ---------- resultado ----------
echo
if [ $FALHAS = 0 ]; then echo "TODOS OS PASSOS OK"; exit 0
else echo "$FALHAS PASSO(S) FALHARAM"; grep -E "ERROR|Exception" "$LOG" | head -10; exit 1; fi

#!/usr/bin/env bash
# Percurso da carta de estágio digital (spec 2026-12-06) contra uma base temporária.
# Cria a base gestao_estagios_e2e_cartas, arranca a aplicação na porta 8089 com o email desligado e percorre o fluxo:
# coordenador de curso com assinatura, carimbo, pedido do estudante, triagem, assinatura, PDF, verificação pública
# (sem login), anulação e a consulta só de leitura do coordenador de curso; mais os 403/404/422 principais.
# Uso: bash scripts/e2e-cartas.sh
set -uo pipefail
cd "$(dirname "$0")/.."

getv() { grep -E "^$1=" .env | head -1 | cut -d= -f2-; }
export PGPASSWORD="$(getv DB_PASSWORD)"
DB_H=$(getv DB_HOST); DB_P=$(getv DB_PORT); DB_U=$(getv DB_USER)
BASE=gestao_estagios_e2e_cartas
PORTA=8089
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
json POST /usuarios/instituicao "$ADMIN" '{"nomeCompleto":"Coordenação","email":"coord@insutec.ao"}'; TMPC=$(campo "d['senhaTemporaria']")
login coord@insutec.ao "$TMPC"; COORD=$(trocar_senha "$(campo "d['token']")" "$TMPC" "$SENHA")
json POST /cursos "$COORD" '{"nome":"Engenharia Informática","sigla":"EI"}'; CURSO=$(campo "d['id']")
json POST /cursos "$COORD" '{"nome":"Gestão de Empresas","sigla":"GE"}'; GESTAO=$(campo "d['id']")
json POST /anos-letivos "$COORD" "{\"designacao\":\"2026/2027\",\"inicio\":\"$(DIA -60)\",\"fim\":\"$(DIA 260)\",\"etapas\":[
 {\"tipo\":\"REGISTO_DOCUMENTACAO\",\"inicio\":\"$(DIA -60)\",\"fim\":\"$(DIA -50)\"},
 {\"tipo\":\"CANDIDATURAS\",\"inicio\":\"$(DIA -49)\",\"fim\":\"$(DIA -30)\"},
 {\"tipo\":\"PREPARACAO\",\"inicio\":\"$(DIA -29)\",\"fim\":\"$(DIA 10)\"},
 {\"tipo\":\"ESTAGIOS\",\"inicio\":\"$(DIA 11)\",\"fim\":\"$(DIA 200)\"},
 {\"tipo\":\"RELATORIOS_AVALIACAO\",\"inicio\":\"$(DIA 201)\",\"fim\":\"$(DIA 260)\"}]}"
passo "ano letivo criado" 201
json POST /orientadores "$COORD" '{"nomeCompleto":"Luís Almeida","email":"luis@insutec.ao","departamento":"Informática"}'; ORI=$(campo "d['id']")
json POST /estudantes "$COORD" "{\"nomeCompleto\":\"Ana Lemos\",\"email\":\"ana@insutec.ao\",\"numeroEstudante\":\"INF001\",\"cursoId\":$CURSO,\"anoCurricular\":4}"
passo "estudante criado" 201; ALUNO_ID=$(campo "d['id']"); TMPA=$(campo "d['senhaTemporaria']")
login ana@insutec.ao "$TMPA"; ALUNO=$(trocar_senha "$(campo "d['token']")" "$TMPA" "$SENHA")
json POST /estudantes "$COORD" "{\"nomeCompleto\":\"Gil Gestão\",\"email\":\"gil@insutec.ao\",\"numeroEstudante\":\"GES001\",\"cursoId\":$GESTAO,\"anoCurricular\":4}"
GIL=$(campo "d['id']")

# Uma imagem PNG verdadeira (assinatura e carimbo).
python3 -c "
import zlib,struct
w,h=60,30
raw=b''.join(b'\x00'+bytes([0,0,120,255]*w) for _ in range(h))
def c(t,d): return struct.pack('>I',len(d))+t+d+struct.pack('>I',zlib.crc32(t+d)&0xffffffff)
open('$TMP/img.png','wb').write(b'\x89PNG\r\n\x1a\n'+c(b'IHDR',struct.pack('>IIBBBBB',w,h,8,6,0,0,0))+c(b'IDAT',zlib.compress(raw))+c(b'IEND',b''))"
printf '%%PDF-1.4' > "$TMP/falso.pdf"

# ---------- coordenador de curso ----------
json POST /coordenadores-curso "$COORD" "{\"nomeCompleto\":\"Rui Neto\",\"email\":\"rui@insutec.ao\",\"titulo\":\"MSc.\",\"cargo\":\"Coordenador dos Cursos das Engenharias\",\"cursoIds\":[$CURSO]}"
passo "coordenador de curso criado" 201; TMPR=$(campo "d['senhaTemporaria']"); RUI_ID=$(campo "d['id']")
json POST /coordenadores-curso "$COORD" "{\"nomeCompleto\":\"Outro\",\"email\":\"outro@insutec.ao\",\"cargo\":\"Coordenador\",\"cursoIds\":[$CURSO]}"
passo "curso já com coordenador dá 409" 409
login rui@insutec.ao "$TMPR"; RUI=$(trocar_senha "$(campo "d['token']")" "$TMPR" "$SENHA")
pedido PUT /coordenador-curso/assinatura "$RUI" -F "ficheiro=@$TMP/falso.pdf;type=application/pdf"; passo "assinatura que não é PNG dá 422" 422
pedido PUT /coordenador-curso/assinatura "$RUI" -F "ficheiro=@$TMP/img.png;type=image/png"
passo "assinatura carregada" 200 '[ "$(campo "d[\"temAssinatura\"]")" = "True" ]'
pedido GET /coordenador-curso/carimbo "$RUI"; passo "coordenador sem carimbo para pré-visualizar (404)" 404
pedido PUT /cartas/configuracao/carimbo "$COORD" -F "ficheiro=@$TMP/img.png;type=image/png"; passo "carimbo carregado" 200
pedido GET /coordenador-curso/carimbo "$RUI"; passo "coordenador vê o carimbo da instituição" 200 '[ "$(head -c 4 "$R" | tail -c 3)" = "PNG" ]'
json PUT /cartas/configuracao "$COORD" '{"texto":"Olá {nome}."}'; passo "campo desconhecido no texto dá 400" 400
pedido GET /cartas/configuracao/pre-visualizacao "$COORD"; passo "pré-visualização em PDF" 200 '[ "$(head -c 4 "$R")" = "%PDF" ]'

# ---------- pedido, triagem e assinatura ----------
json POST /cartas "$ALUNO" '{"entidade":"UNITEL S.A.","destinatario":"Departamento de Tecnologias da Informação"}'
passo "estudante pede a carta" 201; CARTA=$(campo "d['id']")
json POST /cartas "$ALUNO" '{"entidade":"unitel, s.a.","destinatario":"RH"}'; passo "segundo pedido para a mesma entidade dá 422" 422
pedido GET /cartas "$ADMIN"; passo "ADMIN não vê as cartas (403)" 403
json POST "/cartas/$CARTA/triar" "$ALUNO" "{\"orientadorId\":$ORI}"; passo "estudante não faz a triagem (403)" 403
json POST "/cartas/$CARTA/triar" "$COORD" "{\"orientadorId\":$ORI}"
passo "triagem envia para assinatura" 200 '[ "$(campo "d[\"estado\"]")" = "PARA_ASSINATURA" ]'
pedido GET "/cartas/$CARTA/pdf" "$ALUNO"; passo "PDF antes de assinar dá 422" 422
pedido GET /cartas/para-assinar "$RUI"; passo "coordenador vê a carta para assinar" 200 '[ "$(campo "len(d)")" = "1" ]'
pedido GET "/cartas/$CARTA/pre-visualizacao" "$RUI"; passo "coordenador pré-visualiza" 200 '[ "$(head -c 4 "$R")" = "%PDF" ]'
pedido POST "/cartas/$CARTA/assinar" "$RUI"
passo "coordenador assina e a carta é emitida" 200 '[ "$(campo "d[\"estado\"]")" = "EMITIDA" ] && campo "d[\"numero\"]" | grep -q "^CE-"'
pedido GET "/cartas/$CARTA/pdf" "$ALUNO"
passo "estudante descarrega a carta" 200 '[ "$(head -c 4 "$R")" = "%PDF" ] && grep -qi "Carta_de_Estagio_UNITEL_S_A_CE-" "$H"'

# ---------- verificação pública ----------
CODIGO=$(psql -tA -h "$DB_H" -p "$DB_P" -U "$DB_U" -d "$BASE" -c "select codigo from pedido_carta where id = $CARTA")
C=$(curl -s -o "$R" -w "%{http_code}" "$API/publico/cartas/$CODIGO")
passo "verificação sem login: válida" 200 '[ "$(campo "d[\"estado\"]")" = "VALIDA" ] && [ "$(campo "d[\"estudante\"]")" = "Ana Lemos" ] && ! grep -q "@" "$R"'
C=$(curl -s -o "$R" -w "%{http_code}" "$API/publico/cartas/$(echo "$CODIGO" | tr 'A-Z' 'a-z' | tr -d '-')")
passo "verificação aceita minúsculas e sem hífenes" 200
C=$(curl -s -o "$R" -w "%{http_code}" "$API/publico/cartas/AAAA-BBBB-CCCC"); passo "código inexistente dá 404" 404

# ---------- consulta só de leitura ----------
pedido GET /coordenador-curso/estudantes "$RUI"
passo "coordenador vê os estudantes do seu curso" 200 '[ "$(campo "d[\"totalElements\"]")" = "1" ]'
pedido GET "/coordenador-curso/estudantes/$GIL" "$RUI"; passo "estudante de outro curso dá 404" 404
pedido PATCH "/estudantes/$ALUNO_ID/desativar" "$RUI"; passo "coordenador não altera estudantes (403)" 403

# ---------- anulação ----------
json POST "/cartas/$CARTA/anular" "$COORD" '{"motivo":"Emitida com o destinatário errado."}'
passo "coordenação anula a carta" 200 '[ "$(campo "d[\"estado\"]")" = "ANULADA" ]'
C=$(curl -s -o "$R" -w "%{http_code}" "$API/publico/cartas/$CODIGO"); passo "verificação: anulada" 200 '[ "$(campo "d[\"estado\"]")" = "ANULADA" ]'

# ---------- coordenador desativado ----------
pedido PATCH "/coordenadores-curso/$RUI_ID/desativar" "$COORD"; passo "coordenação desativa o coordenador" 200
pedido GET /cartas/para-assinar "$RUI"; passo "token do coordenador desativado deixa de servir (403)" 403

C=200; grep -qE " ERROR " "$LOG" && C=500; printf '{}' > "$R"
passo "log sem erros" 200

echo
if [ $FALHAS = 0 ]; then echo "TODOS OS PASSOS OK"; exit 0
else echo "$FALHAS PASSO(S) FALHARAM"; grep -E "ERROR|Exception" "$LOG" | head -10; exit 1; fi

#!/usr/bin/env bash
# Percurso das estatísticas do ano letivo (Fase 7 A) contra uma base temporária.
# Cria a base gestao_estagios_e2e_est, arranca a aplicação na porta 8094 com o email desligado,
# monta um ano letivo à volta de hoje, uma candidatura que chega a estágio e um estudante que procura sem conseguir,
# e verifica a rota /api/estatisticas/coordenacao (números, ano sem dados, 403 e 404).
# Uso: bash scripts/e2e-estatisticas.sh
set -uo pipefail
cd "$(dirname "$0")/.."

getv() { grep -E "^$1=" .env | head -1 | cut -d= -f2-; }
export PGPASSWORD="$(getv DB_PASSWORD)"
DB_H=$(getv DB_HOST); DB_P=$(getv DB_PORT); DB_U=$(getv DB_USER)
BASE=gestao_estagios_e2e_est
PORTA=8094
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

pedido() {
  local metodo=$1 caminho=$2 token=$3; shift 3
  local auth=()
  [ -n "$token" ] && auth=(-H "Authorization: Bearer $token")
  C=$(curl -s -o "$R" -w "%{http_code}" -X "$metodo" "${auth[@]}" "$@" "$API$caminho")
}
json() { pedido "$1" "$2" "$3" -H "Content-Type: application/json" -d "$4"; }
campo() { python3 -c "import json,sys; d=json.load(open('$R')); print(eval(sys.argv[1], {'d': d}))" "$1"; }
passo() {
  local nome=$1 esperado=$2 cond=${3:-} ok=1
  [ "$C" = "$esperado" ] || ok=0
  if [ $ok = 1 ] && [ -n "$cond" ]; then [ "$(campo "$cond" 2>/dev/null)" = "True" ] || ok=0; fi
  if [ $ok = 1 ]; then echo "OK      $nome"
  else echo "FALHOU  $nome: código $C (esperado $esperado) $(head -c 300 "$R")"; FALHAS=$((FALHAS+1)); fi
}
login() { json POST /auth/login "" "{\"identificador\":\"$1\",\"senha\":\"$2\"}"; }
trocar_senha() { json POST /auth/alterar-senha "$1" "{\"senhaAtual\":\"$2\",\"novaSenha\":\"$3\"}"; campo "d['token']"; }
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
grep -q "Conta inicial de administrador criada" "$LOG" || { echo "A aplicação não arrancou"; tail -30 "$LOG"; exit 1; }

pdf "$TMP/doc.pdf"
SENHA="SenhaForte#2026"
DIA() { TZ=Africa/Luanda date -d "$1 days" +%F; }

# ---------- dados ----------
login "$(getv BOOTSTRAP_ADMIN_EMAIL)" "$BOOT_SENHA"
ADMIN=$(trocar_senha "$(campo "d['token']")" "$BOOT_SENHA" "$SENHA")
json POST /usuarios/instituicao "$ADMIN" '{"nomeCompleto":"Coordenação","email":"coord@insutec.ao"}'; T=$(campo "d['senhaTemporaria']")
login coord@insutec.ao "$T"; COORD=$(trocar_senha "$(campo "d['token']")" "$T" "$SENHA")
json POST /anos-letivos "$COORD" "{\"designacao\":\"2026/2027\",\"inicio\":\"$(DIA -60)\",\"fim\":\"$(DIA 250)\",\"etapas\":[
  {\"tipo\":\"REGISTO_DOCUMENTACAO\",\"inicio\":\"$(DIA -60)\",\"fim\":\"$(DIA 20)\"},
  {\"tipo\":\"CANDIDATURAS\",\"inicio\":\"$(DIA -30)\",\"fim\":\"$(DIA 30)\"},
  {\"tipo\":\"PREPARACAO\",\"inicio\":\"$(DIA 31)\",\"fim\":\"$(DIA 60)\"},
  {\"tipo\":\"ESTAGIOS\",\"inicio\":\"$(DIA 61)\",\"fim\":\"$(DIA 200)\"},
  {\"tipo\":\"RELATORIOS_AVALIACAO\",\"inicio\":\"$(DIA 201)\",\"fim\":\"$(DIA 250)\"}]}"
passo "ano letivo criado" 201; ANO=$(campo "d['id']")
json POST /anos-letivos "$COORD" "{\"designacao\":\"2024/2025\",\"inicio\":\"$(DIA -800)\",\"fim\":\"$(DIA -500)\",\"etapas\":[
  {\"tipo\":\"REGISTO_DOCUMENTACAO\",\"inicio\":\"$(DIA -800)\",\"fim\":\"$(DIA -700)\"},
  {\"tipo\":\"CANDIDATURAS\",\"inicio\":\"$(DIA -700)\",\"fim\":\"$(DIA -650)\"},
  {\"tipo\":\"PREPARACAO\",\"inicio\":\"$(DIA -650)\",\"fim\":\"$(DIA -600)\"},
  {\"tipo\":\"ESTAGIOS\",\"inicio\":\"$(DIA -600)\",\"fim\":\"$(DIA -550)\"},
  {\"tipo\":\"RELATORIOS_AVALIACAO\",\"inicio\":\"$(DIA -550)\",\"fim\":\"$(DIA -500)\"}]}"
ANTIGO=$(campo "d['id']")
json POST /cursos "$COORD" '{"nome":"Engenharia Informática","sigla":"EI"}'; CURSO=$(campo "d['id']")
json POST /tipos-documento "$COORD" '{"nome":"Declaração de frequência","obrigatorio":true}'; T_FREQ=$(campo "d['id']")

estudante() {  # estudante NUMERO EMAIL -> imprime token
  json POST /estudantes "$COORD" "{\"nomeCompleto\":\"Estudante $1\",\"email\":\"$2\",\"numeroEstudante\":\"$1\",\"cursoId\":$CURSO,\"anoCurricular\":4}"
  local t; t=$(campo "d['senhaTemporaria']")
  login "$1" "$t"; trocar_senha "$(campo "d['token']")" "$t" "$SENHA"
}
EA=$(estudante INF701 ana@insutec.ao)
EB=$(estudante INF702 bruno@insutec.ao)
for E in "$EA" "$EB"; do pedido POST "/estudantes/me/documentos/$T_FREQ" "$E" -F "ficheiro=@$TMP/doc.pdf;type=application/pdf"; done
pedido GET /documentos/pendentes?size=50 "$COORD"
LISTA=$(python3 -c "import json; d=json.load(open('$R')); print(json.dumps([{'id': x['id'], 'ficheiroId': x['ficheiroId']} for x in d['content']]))")
json POST /documentos/validar "$COORD" "{\"documentos\":$LISTA}"

json POST /empresas "" '{"nome":"Tech; Angola","nif":"5417000701","emailContacto":"rh@tech.ao"}'; EMP=$(campo "d['id']")
pedido POST "/empresas/$EMP/aprovar" "$ADMIN"; TOKC=$(campo "d['linkAtivacao'].split('token=')[1]")
json POST /empresas/ativar-conta "" "{\"token\":\"$TOKC\",\"definirSenha\":\"$SENHA\"}"
login rh@tech.ao "$SENHA"; EX=$(campo "d['token']")
json POST /vagas "$EX" "{\"titulo\":\"Backend Java\",\"descricao\":\"Estágio\",\"areaFormacao\":\"Informática\",\"modalidade\":\"HIBRIDO\",\"numeroVagas\":2,\"dataLimiteCandidatura\":\"$(DIA 20)\"}"
V=$(campo "d['id']"); pedido PATCH "/vagas/$V/publicar" "$EX"
json POST "/vagas/$V/candidaturas" "$EA" '{}'; CA=$(campo "d['id']")
json POST "/vagas/$V/candidaturas" "$EB" '{}'; passo "segundo estudante candidata-se" 201
json PUT "/candidaturas/$CA/entrevista" "$EX" "{\"dataHora\":\"$(date -d '+1 day' +%Y-%m-%dT10:00:00%:z)\",\"formato\":\"PRESENCIAL\",\"local\":\"Sede\"}"
json POST "/candidaturas/$CA/aprovar" "$EX" '{}'
pedido POST "/candidaturas/$CA/confirmar" "$EA"; passo "estudante confirma a oferta" 200

# ---------- estatísticas ----------
pedido GET "/estatisticas/coordenacao" "$COORD"
passo "sem ano: usa o ativo" 200 "d['anoLetivo']['id'] == $ANO"
passo "procuraram 2, colocados 1, taxa 50" 200 "d['resumo']['procuraram'] == 2 and d['resumo']['colocados'] == 1 and d['resumo']['taxaColocacao'] == 50.0"
passo "por curso" 200 "[c for c in d['porCurso'] if c['nome'] == 'Engenharia Informática'][0]['colocados'] == 1"
passo "funil: 2 submetidas, 1 entrevista, 1 com oferta, 1 confirmada" 200 "d['funil']['submetidas'] == 2 and d['funil']['entrevista'] == 1 and d['funil']['oferta'] == 1 and d['funil']['confirmadas'] == 1"
passo "empresas: a do estágio" 200 "d['empresas']['total'] == 1 and d['empresas']['top'][0]['nome'] == 'Tech; Angola'"
passo "notas sem avaliações fechadas" 200 "d['notas']['concluidos'] == 0 and d['notas']['taxaAprovacao'] is None and len(d['notas']['distribuicao']) == 6"
pedido GET "/estatisticas/coordenacao?anoLetivoId=$ANTIGO" "$COORD"
passo "ano sem dados: zeros e nulos" 200 "d['anoLetivo']['designacao'] == '2024/2025' and d['resumo']['procuraram'] == 0 and d['resumo']['taxaColocacao'] is None"
pedido GET "/estatisticas/coordenacao?anoLetivoId=999999" "$COORD"; passo "ano inexistente dá 404" 404
pedido GET "/estatisticas/coordenacao" "$EA"; passo "estudante não tem acesso (403)" 403
pedido GET "/estatisticas/coordenacao" "$ADMIN"; passo "ADMIN tem acesso" 200
C=$(curl -s -o /dev/null -w "%{http_code}" "$API/estatisticas/coordenacao"); passo "sem token dá 401" 401

C=200; grep -qE " ERROR " "$LOG" && C=500; printf '{}' > "$R"
passo "log sem erros" 200

echo
if [ $FALHAS = 0 ]; then echo "TODOS OS PASSOS OK"; exit 0
else echo "$FALHAS PASSO(S) FALHARAM"; grep -E "ERROR|Exception" "$LOG" | head -10; exit 1; fi

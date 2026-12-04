#!/usr/bin/env bash
# Percurso do relatório da empresa (relatórios, passo 1) contra uma base temporária.
# Cria a base gestao_estagios_e2e_rel, arranca a aplicação na porta 8088 com o email desligado,
# regista e aprova uma empresa e descarrega o relatório em PDF e Excel; verifica também o período inválido, o acesso
# e a preferência do envio semanal (o envio em si não, porque o email está desligado).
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

pedido GET "/seguranca/acessos?evento=RELATORIO_EMITIDO" "$ADMIN"
passo "emissão fica no registo de acessos" 200 '[ "$(campo "d[\"totalElements\"]")" = "2" ]'

C=200; grep -qE " ERROR " "$LOG" && C=500; printf '{}' > "$R"
passo "log sem erros" 200

echo
if [ $FALHAS = 0 ]; then echo "TODOS OS PASSOS OK"; exit 0
else echo "$FALHAS PASSO(S) FALHARAM"; grep -E "ERROR|Exception" "$LOG" | head -10; exit 1; fi

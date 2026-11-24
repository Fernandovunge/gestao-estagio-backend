#!/usr/bin/env bash
# Percurso do histórico do ADMIN (Fase 7 B) contra uma base temporária.
# Cria a base gestao_estagios_e2e_hist, arranca a aplicação na porta 8093 com o email desligado,
# acrescenta uma conta de há dois meses e uma falha de login, e verifica a rota /api/painel/admin/historico
# (meses, mês fechado calculado, mês corrente, 400, 403 e 401).
# Uso: bash scripts/e2e-historico-admin.sh
set -uo pipefail
cd "$(dirname "$0")/.."

getv() { grep -E "^$1=" .env | head -1 | cut -d= -f2-; }
export PGPASSWORD="$(getv DB_PASSWORD)"
DB_H=$(getv DB_HOST); DB_P=$(getv DB_PORT); DB_U=$(getv DB_USER)
BASE=gestao_estagios_e2e_hist
PORTA=8093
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
pdf_nao_usado() { printf '%%PDF-1.4\n1 0 obj<</Type/Catalog/Pages 2 0 R>>endobj\n2 0 obj<</Type/Pages/Kids[3 0 R]/Count 1>>endobj\n3 0 obj<</Type/Page/Parent 2 0 R/MediaBox[0 0 612 792]>>endobj\ntrailer<</Root 1 0 R>>\n%%%%EOF\n' > "$1"; }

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

SENHA="SenhaForte#2026"
sql() { psql -q -t -A -h "$DB_H" -p "$DB_P" -U "$DB_U" -d "$BASE" -c "$1"; }
MES() { TZ=Africa/Luanda date -d "$(TZ=Africa/Luanda date +%Y-%m-15) $1 months" +%Y-%m; }

# ---------- dados ----------
login "$(getv BOOTSTRAP_ADMIN_EMAIL)" "$BOOT_SENHA"
ADMIN=$(trocar_senha "$(campo "d['token']")" "$BOOT_SENHA" "$SENHA")
json POST /usuarios/instituicao "$ADMIN" '{"nomeCompleto":"Coordenação","email":"coord@insutec.ao"}'; T=$(campo "d['senhaTemporaria']")
login coord@insutec.ao "$T"; COORD=$(trocar_senha "$(campo "d['token']")" "$T" "$SENHA")
login coord@insutec.ao "SenhaErrada#2026"; passo "senha errada recusada" 401
ANTES=$(MES -2)
sql "insert into usuario (nome_completo, email, hash_senha, conta_ativa, conta_nao_bloqueada, alteracao_senha_obrigatoria, criado_em, atualizado_em)
     values ('Antiga', 'antiga@insutec.ao', 'hash', true, true, false, '$ANTES-10 12:00+01', '$ANTES-10 12:00+01');
     insert into usuario_papel (usuario_id, papel_id) select u.id, p.id from usuario u, papel p where u.email = 'antiga@insutec.ao' and p.nome = 'ESTUDANTE';"

# ---------- histórico ----------
pedido GET "/painel/admin/historico" "$ADMIN"
passo "12 meses por omissão, o último é o corrente" 200 "len(d['meses']) == 12 and d['meses'][-1]['mes'] == '$(MES 0)' and d['meses'][-1]['fechado'] is False and d['meses'][-2]['fechado'] is True"
passo "mês corrente: contas e falha de login" 200 "d['meses'][-1]['contas']['outras'] >= 2 and d['meses'][-1]['falhasLogin'] >= 1 and d['meses'][-1]['entradas'] >= 2"
passo "mês de há dois meses calculado (sem linha guardada)" 200 "d['meses'][-3]['mes'] == '$ANTES' and d['meses'][-3]['contas']['estudantes'] == 1"
passo "mês antes da primeira conta: sem dados" 200 "d['meses'][0]['contas'] is None and d['meses'][0]['entradas'] is None"
passo "resumo: contas novas e falhas" 200 "d['resumo']['contasNovas'] >= 3 and d['resumo']['falhasLogin'] >= 1 and d['resumo']['contasPeriodoAnterior'] is None"
pedido GET "/painel/admin/historico?meses=24" "$ADMIN"; passo "24 meses" 200 "len(d['meses']) == 24"
pedido GET "/painel/admin/historico?meses=6" "$ADMIN"; passo "6 meses" 200 "len(d['meses']) == 6"
pedido GET "/painel/admin/historico?meses=7" "$ADMIN"; passo "período inválido dá 400" 400 "d['mensagem'] == 'O período tem de ser 6, 12 ou 24 meses.'"
pedido GET "/painel/admin/historico" "$COORD"; passo "coordenação não tem acesso (403)" 403
C=$(curl -s -o /dev/null -w "%{http_code}" "$API/painel/admin/historico"); passo "sem token dá 401" 401

C=200; grep -qE " ERROR " "$LOG" && C=500; printf '{}' > "$R"
passo "log sem erros" 200

echo
if [ $FALHAS = 0 ]; then echo "TODOS OS PASSOS OK"; exit 0
else echo "$FALHAS PASSO(S) FALHARAM"; grep -E "ERROR|Exception" "$LOG" | head -10; exit 1; fi

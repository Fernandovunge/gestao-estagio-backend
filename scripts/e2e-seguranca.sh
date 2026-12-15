#!/usr/bin/env bash
# Percurso da segurança do login (bloqueio, registo de acessos, limite por IP)
# contra uma base temporária.
# Cria a base gestao_estagios_e2e_seg, arranca a aplicação na porta 8099,
# corre o percurso e apaga tudo no fim (também em caso de erro).
# Uso: bash scripts/e2e-seguranca.sh
set -uo pipefail
cd "$(dirname "$0")/.."

getv() { grep -E "^$1=" .env | head -1 | cut -d= -f2-; }
export PGPASSWORD="$(getv DB_PASSWORD)"
DB_H=$(getv DB_HOST); DB_P=$(getv DB_PORT); DB_U=$(getv DB_USER)
BASE=gestao_estagios_e2e_seg
PORTA=8099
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
sql() { psql -qtA -h "$DB_H" -p "$DB_P" -U "$DB_U" -d "$BASE" -c "$1"; }

# ---------- arranque ----------
psql -q -h "$DB_H" -p "$DB_P" -U "$DB_U" -d postgres \
  -c "drop database if exists $BASE" -c "create database $BASE" >/dev/null 2>&1
./mvnw -o -q package -DskipTests || { echo "A compilação falhou"; exit 1; }

# Limite por IP mais alto que o normal (o percurso faz ~16 logins) e limpeza
# do registo de 5 em 5 segundos para a poder verificar.
# ADMIN inicial do teste com uma senha forte própria (não depende do .env; spec senhas fortes 2026-11-20).
BOOT_SENHA='ArranqueE2e#Kz27'
STORAGE_DIR="$TMP/storage" java -jar target/gestao-estagios-0.0.1-SNAPSHOT.jar --spring.mail.host= \
  --app.bootstrap-admin.senha="$BOOT_SENHA" \
  --server.port=$PORTA --spring.datasource.url="jdbc:postgresql://$DB_H:$DB_P/$BASE" \
  --app.seguranca.limite-ip-por-minuto=40 \
  "--app.seguranca.limpeza-acessos-cron=*/5 * * * * *" >"$LOG" 2>&1 &
PID=$!
for _ in $(seq 1 60); do
  grep -qE "Conta inicial de administrador criada|APPLICATION FAILED" "$LOG" && break; sleep 1
done
# O admin inicial é criado logo depois de "Started": esperar por ele evita um 401 no primeiro login.
grep -q "Conta inicial de administrador criada" "$LOG" || { echo "A aplicação não arrancou"; tail -30 "$LOG"; exit 1; }

SENHA="SenhaForte#2026"

# ---------- contas ----------
login "$(getv BOOTSTRAP_ADMIN_EMAIL)" "$BOOT_SENHA"; passo "admin entra" 200
ADMIN=$(trocar_senha "$(campo "d['token']")" "$BOOT_SENHA" "$SENHA")

json POST /usuarios/instituicao "$ADMIN" '{"nomeCompleto":"Coordenação","email":"coord@insutec.ao"}'
passo "admin cria a coordenação" 201
COORD_ID=$(campo "d['id']"); TMPC=$(campo "d['senhaTemporaria']")

# ---------- senha de 12+ para a gestão ----------
login coord@insutec.ao "$TMPC"; TOK=$(campo "d['token']")
json POST /auth/alterar-senha "$TOK" "{\"senhaAtual\":\"$TMPC\",\"novaSenha\":\"Curta#2026\"}"
passo "coordenação não pode ter senha de 10 caracteres" 422 \
  "d['mensagem'] == 'A senha deve ter entre 12 e 72 caracteres.'"
json POST /auth/alterar-senha "$TOK" "{\"senhaAtual\":\"$TMPC\",\"novaSenha\":\"$SENHA\"}"
passo "coordenação troca para 15 caracteres" 200

# ---------- bloqueio de uma conta real ----------
for i in 1 2 3 4; do login coord@insutec.ao "Errada#$i"; done
passo "4.ª senha errada dá 401" 401
login coord@insutec.ao "Errada#5"
passo "5.ª senha errada bloqueia: 429 com a hora e os segundos" 429 \
  "d['mensagem'].startswith('Demasiadas tentativas falhadas. Por segurança, só pode tentar de novo às ') and 890 < d['segundos'] <= 900"
login COORD@insutec.ao "$SENHA"
passo "bloqueada: até a senha certa dá 429" 429 "d['segundos'] > 0"

# ---------- bloqueio de um email inexistente ----------
for i in 1 2 3 4 5; do login ninguem@insutec.ao "Errada#$i"; done
login ninguem@insutec.ao "Errada#6"; passo "email inexistente também bloqueia (429, igual a uma conta real)" 429

# ---------- repor a senha tira o bloqueio ----------
pedido POST "/usuarios/$COORD_ID/repor-senha" "$ADMIN"; passo "admin repõe a senha da coordenação" 200
NOVA=$(campo "d['senhaTemporaria']")
login coord@insutec.ao "$NOVA"; passo "coordenação entra logo com a senha nova" 200

# ---------- registo de acessos ----------
pedido GET "/seguranca/acessos?evento=BLOQUEIO_ATIVADO" "$ADMIN"
passo "admin vê 2 bloqueios ativados, com IP" 200 \
  "d['totalElements'] == 2 and all(r['ip'] for r in d['content'])"
pedido GET "/seguranca/acessos?identificador=COORD&evento=LOGIN_SENHA_ERRADA" "$ADMIN"
passo "filtro por identificador encontra as senhas erradas" 200 \
  "d['totalElements'] == 5 and d['content'][0]['nomeUsuario'] == 'Coordenação'"
pedido GET "/seguranca/acessos?evento=SENHA_REPOSTA" "$ADMIN"
passo "reposição registada com o autor" 200 "d['content'][0]['identificador'] == '$(getv BOOTSTRAP_ADMIN_EMAIL | tr A-Z a-z)'"
pedido GET "/seguranca/acessos?size=500" "$ADMIN"; passo "página limitada a 100" 200 "d['size'] == 100"
pedido GET "/seguranca/acessos?evento=XPTO" "$ADMIN"; passo "evento desconhecido dá 400" 400
login coord@insutec.ao "$NOVA"; NOVO_COORD=$(trocar_senha "$(campo "d['token']")" "$NOVA" "$SENHA")
pedido GET "/seguranca/acessos" "$NOVO_COORD"; passo "coordenação não vê o registo (403)" 403

# ---------- limpeza dos antigos ----------
sql "insert into registo_acesso (evento, identificador, criado_em) values ('LOGIN_SUCESSO', 'antigo@x.ao', now() - interval '181 days')"
sql "insert into tentativa_login (identificador, falhas, ultima_falha) values ('velho@x.ao', 2, now() - interval '1 hour')"
sleep 7
[ "$(sql "select count(*) from tentativa_login where identificador = 'velho@x.ao'")" = 0 ] \
  && echo "OK      tentativa com 1 hora apagada pela limpeza" \
  || { echo "FALHOU  tentativa antiga continua lá"; FALHAS=$((FALHAS+1)); }
[ "$(sql "select count(*) from tentativa_login where identificador = 'ninguem@insutec.ao'")" = 1 ] \
  && echo "OK      bloqueio em curso fica" \
  || { echo "FALHOU  a limpeza apagou um bloqueio em curso"; FALHAS=$((FALHAS+1)); }
[ "$(sql "select count(*) from registo_acesso where identificador = 'antigo@x.ao'")" = 0 ] \
  && echo "OK      registo com 181 dias apagado pela limpeza" \
  || { echo "FALHOU  registo antigo continua lá"; FALHAS=$((FALHAS+1)); }
[ "$(sql "select count(*) from registo_acesso")" -gt 10 ] \
  && echo "OK      registos recentes ficam" \
  || { echo "FALHOU  a limpeza apagou registos recentes"; FALHAS=$((FALHAS+1)); }

# ---------- limite por IP (no fim: depois disto o login fica fechado 1 minuto) ----------
C=""; N=0
while [ "$C" != 429 ] && [ $N -lt 41 ]; do
  N=$((N+1))
  C=$(curl -s -D "$TMP/cab" -o "$R" -w "%{http_code}" -X POST -H "Content-Type: application/json" \
      -d "{\"identificador\":\"ip-$N@x.ao\",\"senha\":\"x\"}" "$API/auth/login")
done
passo "excesso de logins do mesmo IP dá 429" 429 \
  "d['mensagem'] == 'Demasiadas tentativas. Tente novamente dentro de instantes.'"
C=$(curl -s -o "$R" -w "%{http_code}" -X POST -H "Content-Type: application/json" \
    -d '{"identificador":"ip-x@x.ao","senha":"x"}' "$API/auth/%6Cogin")
passo "caminho codificado (/auth/%6Cogin) também dá 429" 429
grep -qi "^Retry-After: [0-9]" "$TMP/cab" && echo "OK      429 traz Retry-After" \
  || { echo "FALHOU  429 sem Retry-After"; FALHAS=$((FALHAS+1)); }
pedido GET "/seguranca/acessos?evento=LIMITE_IP" "$ADMIN"
passo "recusa por IP registada uma vez" 200 "d['totalElements'] == 1"

# ---------- resultado ----------
echo
if [ $FALHAS = 0 ]; then echo "TODOS OS PASSOS OK"; exit 0
else echo "$FALHAS PASSO(S) FALHARAM"; tail -40 "$LOG" | grep -E "ERROR|Exception" | head -10; exit 1; fi

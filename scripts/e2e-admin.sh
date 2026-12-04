#!/usr/bin/env bash
# Percurso da área do ADMIN contra uma base temporária.
# Cria a base gestao_estagios_e2e_admin, arranca a aplicação na porta 8092 com o email desligado,
# e verifica o painel, as empresas, as contas ADMIN (criar, proteções), os bloqueios e o link de redefinição.
# Uso: bash scripts/e2e-admin.sh
set -uo pipefail
cd "$(dirname "$0")/.."

getv() { grep -E "^$1=" .env | head -1 | cut -d= -f2-; }
export PGPASSWORD="$(getv DB_PASSWORD)"
DB_H=$(getv DB_HOST); DB_P=$(getv DB_PORT); DB_U=$(getv DB_USER)
BASE=gestao_estagios_e2e_admin
PORTA=8092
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

# Email desligado; a fila de email e as transições correm de poucos em poucos segundos.
# ADMIN inicial do teste com uma senha forte própria (não depende do .env; spec senhas fortes 2026-11-20).
BOOT_SENHA='ArranqueE2e#Kz27'
STORAGE_DIR="$TMP/storage" java -jar target/gestao-estagios-0.0.1-SNAPSHOT.jar --spring.mail.host= \
  --app.bootstrap-admin.senha="$BOOT_SENHA" \
  --server.port=$PORTA --spring.datasource.url="jdbc:postgresql://$DB_H:$DB_P/$BASE" \
  --app.seguranca.limite-ip-por-minuto=1000 --app.email.intervalo-ms=2000 --app.email.atraso-inicial-ms=1000 \
  "--app.estagios.transicoes-cron=*/5 * * * * *" >"$LOG" 2>&1 &
PID=$!
for _ in $(seq 1 60); do
  grep -qE "Conta inicial de administrador criada|APPLICATION FAILED" "$LOG" && break; sleep 1
done
grep -q "Conta inicial de administrador criada" "$LOG" || { echo "A aplicação não arrancou"; tail -30 "$LOG"; exit 1; }

pdf "$TMP/doc.pdf"
SENHA="SenhaForte#2026"
sql() { psql -q -At -h "$DB_H" -p "$DB_P" -U "$DB_U" -d "$BASE" -c "$1"; }
DIA() { TZ=Africa/Luanda date -d "$1 days" +%F; }
T=$(DIA 0)
AMANHA_ISO=$(date -d "+1 day" +%Y-%m-%dT10:00:00%:z)
TODOS_DIAS='["MONDAY","TUESDAY","WEDNESDAY","THURSDAY","FRIDAY","SATURDAY","SUNDAY"]'
avisos() { pedido GET "/notificacoes?size=50" "$1"; }   # avisos TOKEN
tem() { echo "any(n['tipo'] == '$1' for n in d['content'])"; }
nao_tem() { echo "not any(n['tipo'] == '$1' for n in d['content'])"; }

# ---------- 1. contas: com o email desligado a senha vem na resposta ----------
login "$(getv BOOTSTRAP_ADMIN_EMAIL)" "$BOOT_SENHA"
ADMIN=$(trocar_senha "$(campo "d['token']")" "$BOOT_SENHA" "$SENHA")
json POST /usuarios/instituicao "$ADMIN" '{"nomeCompleto":"Coordenação","email":"coord@insutec.ao"}'; TMPC=$(campo "d['senhaTemporaria']")
login coord@insutec.ao "$TMPC"; COORD=$(trocar_senha "$(campo "d['token']")" "$TMPC" "$SENHA")
pedido GET "/usuarios?papel=ADMIN" "$ADMIN"; ADMIN_ID=$(campo "d['content'][0]['id']")

# ---------- 1. painel ----------
pedido GET /painel/admin "$ADMIN"
passo "painel do ADMIN com um só administrador" 200 "d['contas']['adminsAtivos'] == 1 and len(d['acessos']['falhasPorHora24h']) == 24 and len(d['empresas']['porAprovarUltimos7Dias']) == 7"
pedido GET /painel/admin "$COORD"; passo "a coordenação não vê o painel do ADMIN" 403

# ---------- 2. empresas ----------
json POST /empresas "" "{\"nome\":\"Empresa Admin\",\"nif\":\"5417000701\",\"emailContacto\":\"rh@empresaadmin.ao\",\"senha\":\"$SENHA\"}"; EMP_ID=$(campo "d['id']")
pedido GET "/usuarios?papel=EMPRESA" "$ADMIN"; RH_ID=$(campo "d['content'][0]['id']")
pedido PATCH "/usuarios/$RH_ID/ativar" "$ADMIN"
passo "a conta de uma empresa por aprovar não se ativa em Contas" 422 "d['mensagem'] == 'Esta conta é de uma empresa por aprovar ou desativada. Trate da empresa em Empresas.'"
pedido GET /painel/admin "$ADMIN"; passo "empresa nova aparece por aprovar" 200 "d['empresas']['porAprovar'] == 1 and d['empresas']['maisAntiga']['nome'] == 'Empresa Admin'"
pedido POST "/empresas/$EMP_ID/aprovar" "$ADMIN"
pedido GET "/empresas/$EMP_ID" "$ADMIN"; passo "aprovada com a senha do registo: nada por ativar, sem convite" 200 "d['contaPorAtivar'] == False and d['conviteExpiraEm'] is None"

# ---------- 3. contas ADMIN ----------
json POST /usuarios/admin "$ADMIN" '{"nomeCompleto":"Segundo Admin","email":"admin2@insutec.ao"}'
passo "criar outro administrador (email desligado: senha na resposta)" 201 "d['papel'] == 'ADMIN' and d['credenciaisEnviadas'] == False and bool(d['senhaTemporaria'])"
ADMIN2_ID=$(campo "d['id']"); TMPA=$(campo "d['senhaTemporaria']")
login admin2@insutec.ao "$TMPA"; ADMIN2=$(trocar_senha "$(campo "d['token']")" "$TMPA" "$SENHA")
pedido GET /painel/admin "$ADMIN2"; passo "o novo administrador entra no painel" 200 "d['contas']['adminsAtivos'] == 2"
json POST /usuarios/admin "$COORD" '{"nomeCompleto":"X","email":"x@insutec.ao"}'; passo "a coordenação não cria administradores" 403

pedido PATCH "/usuarios/$ADMIN_ID/desativar" "$ADMIN"; passo "não se desativa a própria conta" 422 "d['mensagem'] == 'Não pode desativar a sua própria conta.'"
pedido PATCH "/usuarios/$ADMIN2_ID/desativar" "$ADMIN"; passo "desativa o outro administrador" 200 "d['contaAtiva'] == False"
pedido PATCH "/usuarios/$ADMIN_ID/desativar" "$ADMIN"; passo "continua a não se poder desativar" 422
pedido PATCH "/usuarios/$ADMIN2_ID/ativar" "$ADMIN"; passo "reativa o outro administrador" 200 "d['contaAtiva'] == True"

pedido POST "/usuarios/$ADMIN2_ID/repor-senha" "$ADMIN"
passo "repor a senha de um ADMIN sem email dá 422" 422 "d['mensagem'] == 'O email não está ligado: não é possível enviar o link de redefinição.'"
pedido POST "/usuarios/$ADMIN_ID/repor-senha" "$ADMIN"; passo "a própria senha não se repõe por aqui" 422
pedido POST "/usuarios/$ADMIN2_ID/repor-senha" "$COORD"; passo "a coordenação não repõe a senha de um ADMIN" 403

# ---------- 4. bloqueios ----------
for _ in 1 2 3 4 5; do login coord@insutec.ao "errada-123456"; done
pedido GET /seguranca/bloqueios "$ADMIN"
passo "a coordenação aparece nos bloqueios em curso" 200 "any(b['identificador'] == 'coord@insutec.ao' and b['falhas'] == 5 and b['nomeUsuario'] == 'Coordenação' for b in d)"
pedido GET "/usuarios?papel=INSTITUICAO" "$ADMIN"; passo "a lista de contas mostra 'bloqueada até'" 200 "d['content'][0]['bloqueadaAte'] is not None and d['content'][0]['ultimoAcesso'] is not None"
pedido GET /painel/admin "$ADMIN"; passo "painel conta o bloqueio e as falhas" 200 "d['contas']['bloqueadasAgora'] == 1 and d['acessos']['falhas24h'] >= 5 and d['acessos']['bloqueios24h'] == 1"
pedido GET /seguranca/bloqueios "$COORD"; passo "a coordenação não vê os bloqueios" 403

# ---------- 5. link de redefinição e emails falhados ----------
json POST /auth/redefinir-senha "" '{"token":"inventado","novaSenha":"UmaSenhaNova#2026"}'
passo "link inventado dá 400" 400 "d['mensagem'] == 'Este link já não é válido. Peça outro a um administrador.'"
pedido GET /painel/admin/emails-falhados "$ADMIN"; passo "sem emails falhados" 200 "d == []"

# ---------- 5b. falhas em segundo plano ----------
psql -q -h "$DB_H" -p "$DB_P" -U "$DB_U" -d "$BASE" -c "insert into falha_sistema (tipo, chave, descricao, mensagem, ocorrencias, primeira_em, ultima_em) values ('IA_LOTE', 'lote', 'Cálculo de vetores da IA', 'erro de teste', 3, now(), now())" >/dev/null
pedido GET /admin/falhas "$ADMIN"; passo "a falha aparece em aberto" 200 "len(d) == 1 and d[0]['tipo'] == 'IA_LOTE' and d[0]['ocorrencias'] == 3 and d[0]['resolvidaEm'] is None"
FALHA_ID=$(campo "d[0]['id']")
pedido GET /painel/admin "$ADMIN"; passo "painel conta a falha em aberto" 200 "d['falhasEmAberto'] == 1"
pedido GET /admin/falhas "$COORD"; passo "a coordenação não vê as falhas" 403
pedido POST "/admin/falhas/$FALHA_ID/resolver" "$ADMIN"; passo "marcar como resolvida dá 204" 204
pedido POST "/admin/falhas/$FALHA_ID/resolver" "$ADMIN"; passo "resolver de novo dá 409" 409 "d['mensagem'] == 'Esta falha já foi resolvida.'"
pedido POST /admin/falhas/999999/resolver "$ADMIN"; passo "falha inexistente dá 404" 404
pedido GET "/admin/falhas?resolvidas=true" "$ADMIN"; passo "aparece nas resolvidas com quem resolveu" 200 "len(d) == 1 and d[0]['resolvidaPor'] is not None"
pedido GET /admin/falhas "$ADMIN"; passo "já não está em aberto" 200 "d == []"

# ---------- 6. log limpo ----------
C=200; printf '{}' > "$R"; grep -qE " ERROR |already committed" "$LOG" && C=500
passo "log sem erros" 200

# ---------- resultado ----------
echo
if [ $FALHAS = 0 ]; then echo "TODOS OS PASSOS OK"; exit 0
else echo "$FALHAS PASSO(S) FALHARAM"; tail -40 "$LOG" | grep -E "ERROR|Exception" | head -10; exit 1; fi

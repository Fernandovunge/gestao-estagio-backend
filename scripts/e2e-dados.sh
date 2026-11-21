#!/usr/bin/env bash
# Edição de dados e atributos novos (spec 2026-11-21) contra uma base temporária.
# Cria a base gestao_estagios_e2e_dados, arranca a aplicação na porta 8089,
# corre o percurso e apaga tudo no fim (também em caso de erro).
# Uso: bash scripts/e2e-dados.sh
set -uo pipefail
cd "$(dirname "$0")/.."

getv() { grep -E "^$1=" .env | head -1 | cut -d= -f2-; }
export PGPASSWORD="$(getv DB_PASSWORD)"
DB_H=$(getv DB_HOST); DB_P=$(getv DB_PORT); DB_U=$(getv DB_USER)
BASE=gestao_estagios_e2e_dados
PORTA=8089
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

SENHA="SenhaForte#2026"

# ---------- contas ----------
login "$(getv BOOTSTRAP_ADMIN_EMAIL)" "$BOOT_SENHA"
ADMIN=$(trocar_senha "$(campo "d['token']")" "$BOOT_SENHA" "$SENHA")
json POST /usuarios/instituicao "$ADMIN" '{"nomeCompleto":"Coordenação","email":"coord@insutec.ao"}'; TMPC=$(campo "d['senhaTemporaria']")
login coord@insutec.ao "$TMPC"; COORD=$(trocar_senha "$(campo "d['token']")" "$TMPC" "$SENHA")
json POST /orientadores "$COORD" '{"nomeCompleto":"Docente Orientador","email":"ori@insutec.ao","departamento":"Informática"}'
O_ID=$(campo "d['id']"); TMPO=$(campo "d['senhaTemporaria']")
login ori@insutec.ao "$TMPO"; ORI=$(trocar_senha "$(campo "d['token']")" "$TMPO" "$SENHA")
json POST /estudantes "$COORD" '{"nomeCompleto":"Ana Estudante","email":"ana@insutec.ao","numeroEstudante":"INF501"}'
E_ID=$(campo "d['id']"); TMPE=$(campo "d['senhaTemporaria']")
login INF501 "$TMPE"; EST=$(trocar_senha "$(campo "d['token']")" "$TMPE" "$SENHA")
json POST /empresas "" '{"nome":"Empresa Dados","nif":"5417000501","emailContacto":"rh@dados.ao"}'; EMP_ID=$(campo "d['id']")
pedido POST "/empresas/$EMP_ID/aprovar" "$ADMIN"; TOK=$(campo "d['linkAtivacao'].split('token=')[1]")
json POST /empresas/ativar-conta "" "{\"token\":\"$TOK\",\"definirSenha\":\"$SENHA\"}"
login rh@dados.ao "$SENHA"; EMP=$(campo "d['token']")
json POST /empresas/me/supervisores "$EMP" '{"nomeCompleto":"Maria Supervisora","email":"sup@dados.ao","cargo":"Engenheira","telefone":"923456789"}'
S_ID=$(campo "d['id']"); TMPS=$(campo "d['senhaTemporaria']")
login sup@dados.ao "$TMPS"; SUP=$(trocar_senha "$(campo "d['token']")" "$TMPS" "$SENHA")

# ---------- quem gere edita ----------
json PUT "/empresas/me/supervisores/$S_ID" "$EMP" '{"nomeCompleto":"Maria Silva","cargo":"Chefe","telefone":"923 111 222","departamento":"TI","formacao":"Eng. Informática"}'
passo "a empresa edita o supervisor (telefone normalizado)" 200 "d['telefone'] == '+244 923 111 222' and d['departamento'] == 'TI' and d['nomeCompleto'] == 'Maria Silva'"
json PUT "/empresas/me/supervisores/$S_ID" "$EMP" '{"nomeCompleto":"Maria Silva","telefone":"12345"}'
passo "telefone fora da regra dá 400" 400 "'9 dígitos' in d['mensagem']"
json PUT "/empresas/me/supervisores/$S_ID" "$EMP" '{"nomeCompleto":"Maria Silva","email":"x@x.ao"}'
passo "o email não muda pela edição do supervisor" 400 "d['mensagem'] == 'O campo «email» não existe neste pedido.'"
json PUT "/orientadores/$O_ID" "$COORD" '{"nomeCompleto":"Prof. Orientador","telefone":"222123456","areaEspecialidade":"Redes"}'
passo "a coordenação edita o orientador" 200 "d['areaEspecialidade'] == 'Redes' and d['telefone'] == '+244 222 123 456'"
json PUT "/estudantes/$E_ID" "$COORD" '{"nomeCompleto":"Ana Estudante","numeroBi":"000000000la000","turma":"EISI 4.º A","turno":"DIURNO"}'
passo "a coordenação grava BI (maiúsculas), turma e turno" 200 "d['numeroBi'] == '000000000LA000' and d['turno'] == 'DIURNO'"
json PUT "/estudantes/$E_ID" "$COORD" '{"nomeCompleto":"Ana Estudante","numeroBi":"123"}'
passo "BI fora do formato dá 400" 400 "'BI' in d['mensagem']"

# ---------- os meus dados ----------
json PUT /conta/meus-dados "$SUP" '{"telefone":"923999888","formacao":"Mestrado em TI"}'
passo "o supervisor grava os seus dados" 200 "d['formacao'] == 'Mestrado em TI' and d['papel'] == 'SUPERVISOR'"
json PUT /conta/meus-dados "$SUP" '{"telefone":"923999888","nomeCompleto":"Outra"}'
passo "o nome não muda em 'os meus dados'" 400 "d['mensagem'] == 'O campo «nomeCompleto» não existe neste pedido.'"
json PUT /conta/meus-dados "$EST" '{"emergenciaNome":"Rosa Silva","emergenciaParentesco":"Mãe","emergenciaTelefone":"923000222"}'
passo "o estudante grava o contacto de emergência" 200 "d['emergenciaTelefone'] == '+244 923 000 222'"
json PUT /conta/meus-dados "$ORI" '{"formacao":"x"}'
passo "campo de outro papel dá 422" 422 "d['mensagem'] == 'Este campo não se aplica à sua conta.'"
pedido GET /conta/meus-dados "$ORI"; passo "o orientador vê a sua área" 200 "d['areaEspecialidade'] == 'Redes'"

# ---------- a minha empresa ----------
json PUT /empresas/me "$EMP" '{"telefone":"222333444","localidade":"Luanda, Talatona","website":"https://dados.ao","representanteNome":"Rui Costa","representanteCargo":"Diretor-geral"}'
passo "a empresa edita a sua ficha" 200 "d['website'] == 'https://dados.ao' and d['representanteNome'] == 'Rui Costa'"
json PUT /empresas/me "$EMP" '{"nif":"1"}'; passo "o NIF não muda pela empresa" 400 "'nif' in d['mensagem']"
json PUT /empresas/me "$EMP" '{"website":"dados.ao"}'; passo "website sem http dá 400" 400 "'http' in d['mensagem']"

# ---------- email ----------
json POST "/usuarios/$S_ID/email" "$EMP" '{"emailNovo":"maria@dados.ao"}'
passo "com o email desligado, o pedido de mudança dá 422" 422 "'não está ligado' in d['mensagem']"
json POST "/usuarios/$S_ID/email" "$COORD" '{"emailNovo":"maria@dados.ao"}'
passo "a coordenação não gere o supervisor (404)" 404
json POST /auth/confirmar-email "" '{"token":"inventado"}'; passo "link inventado dá 400" 400 "'já não é válido' in d['mensagem']"

# ---------- resultado ----------
echo
if [ $FALHAS = 0 ]; then echo "TODOS OS PASSOS OK"; exit 0
else echo "$FALHAS PASSO(S) FALHARAM"; tail -40 "$LOG" | grep -E "ERROR|Exception" | head -10; exit 1; fi

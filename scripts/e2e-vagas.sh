#!/usr/bin/env bash
# Vagas da empresa (Fase 4 C): editar (rascunho livre; publicada com críticas confirmadas), histórico,
# competências e cursos críticos, aviso VAGA_ALTERADA aos candidatos, lugares mínimos e o funil em /vagas/minhas.
# Base e porta próprias; tudo é apagado no fim.
set -uo pipefail
cd "$(dirname "$0")/.."

getv() { grep -E "^$1=" .env | head -1 | cut -d= -f2-; }
export PGPASSWORD="$(getv DB_PASSWORD)"
DB_H=$(getv DB_HOST); DB_P=$(getv DB_PORT); DB_U=$(getv DB_USER)
BASE=gestao_estagios_e2e_vagas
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

psql -q -h "$DB_H" -p "$DB_P" -U "$DB_U" -d postgres \
  -c "drop database if exists $BASE" -c "create database $BASE" >/dev/null 2>&1
./mvnw -o -q package -DskipTests || { echo "A compilação falhou"; exit 1; }

# ADMIN inicial do teste com uma senha forte própria (não depende do .env; spec senhas fortes 2026-11-20).
BOOT_SENHA='ArranqueE2e#Kz27'
STORAGE_DIR="$TMP/storage" java -jar target/gestao-estagios-0.0.1-SNAPSHOT.jar --spring.mail.host= \
  --app.bootstrap-admin.senha="$BOOT_SENHA" \
  --server.port=$PORTA --spring.datasource.url="jdbc:postgresql://$DB_H:$DB_P/$BASE" \
  --app.seguranca.limite-ip-por-minuto=1000 \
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
AMANHA_ISO=$(date -d "+1 day" +%Y-%m-%dT10:00:00%:z)
multipart_json() { printf '%s' "$4" > "$TMP/dados.json"; pedido "$1" "$2" "$3" -F "dados=@$TMP/dados.json;type=application/json" -F "$5=@$6;type=$7"; }

# ---------- contas ----------
login "$(getv BOOTSTRAP_ADMIN_EMAIL)" "$BOOT_SENHA"
ADMIN=$(trocar_senha "$(campo "d['token']")" "$BOOT_SENHA" "$SENHA")
json POST /usuarios/instituicao "$ADMIN" '{"nomeCompleto":"Coordenação","email":"coord@insutec.ao"}'; TMPC=$(campo "d['senhaTemporaria']")
login coord@insutec.ao "$TMPC"; COORD=$(trocar_senha "$(campo "d['token']")" "$TMPC" "$SENHA")
json POST /tipos-documento "$COORD" '{"nome":"Declaração de frequência","obrigatorio":true}'; T_FREQ=$(campo "d['id']")
json POST /orientadores "$COORD" '{"nomeCompleto":"Docente Orientador","email":"ori@insutec.ao","departamento":"Informática"}'
O_ID=$(campo "d['id']"); TMPO=$(campo "d['senhaTemporaria']")
login ori@insutec.ao "$TMPO"; ORI=$(trocar_senha "$(campo "d['token']")" "$TMPO" "$SENHA")
criar_estudante() {  # NUMERO EMAIL -> "id token"
  json POST /estudantes "$COORD" "{\"nomeCompleto\":\"Estudante $1\",\"email\":\"$2\",\"numeroEstudante\":\"$1\"}"
  local id tmp tok; id=$(campo "d['id']"); tmp=$(campo "d['senhaTemporaria']")
  login "$1" "$tmp"; tok=$(trocar_senha "$(campo "d['token']")" "$tmp" "$SENHA")
  pedido POST "/estudantes/me/documentos/$T_FREQ" "$tok" -F "ficheiro=@$TMP/doc.pdf;type=application/pdf"
  echo "$id $tok"
}
read _ EA < <(criar_estudante INF701 a@insutec.ao)
read _ EB < <(criar_estudante INF702 b@insutec.ao)
read _ EC < <(criar_estudante INF703 c@insutec.ao)
read _ ED < <(criar_estudante INF704 d@insutec.ao)
pedido GET "/documentos/pendentes?size=50" "$COORD"
LISTA=$(python3 -c "import json; d=json.load(open('$R')); print(json.dumps([{'id': x['id'], 'ficheiroId': x['ficheiroId']} for x in d['content']]))")
json POST /documentos/validar "$COORD" "{\"documentos\":$LISTA}"

json POST /empresas "" '{"nome":"Tech Angola","nif":"5417000701","emailContacto":"rh@tech.ao"}'; EMP_ID=$(campo "d['id']")
pedido POST "/empresas/$EMP_ID/aprovar" "$ADMIN"; TOKC=$(campo "d['linkAtivacao'].split('token=')[1]")
json POST /empresas/ativar-conta "" "{\"token\":\"$TOKC\",\"definirSenha\":\"$SENHA\"}"
login rh@tech.ao "$SENHA"; EMP=$(campo "d['token']")
json POST /empresas/me/supervisores "$EMP" '{"nomeCompleto":"Supervisor","email":"sup@tech.ao","cargo":"Engenheiro"}'
S_ID=$(campo "d['id']"); TMPS=$(campo "d['senhaTemporaria']"); login sup@tech.ao "$TMPS"; SUP=$(trocar_senha "$(campo "d['token']")" "$TMPS" "$SENHA")


VAGA_JSON() {  # TITULO MODALIDADE LUGARES DIAS_LIMITE [DESCRICAO]
  echo "{\"titulo\":\"$1\",\"descricao\":\"${5:-Estágio de desenvolvimento.}\",\"requisitos\":\"Java\",\"areaFormacao\":\"Informática\",\"modalidade\":\"$2\",\"localizacao\":\"Luanda\",\"numeroVagas\":$3,\"dataLimiteCandidatura\":\"$(DIA $4)\"}"
}
J=$(sql "insert into competencia (nome, nome_normalizado) values ('Java', 'java') on conflict (nome_normalizado) do update set nome = excluded.nome returning id")

# ---------- 1. rascunho ----------
json POST /vagas "$EMP" "$(VAGA_JSON 'Backend Java' REMOTO 2 20)"; passo "criar a vaga em rascunho" 201 "d['estado'] == 'RASCUNHO'"
V=$(campo "d['id']")
json PUT "/vagas/$V" "$EMP" "$(VAGA_JSON 'Backend Java Júnior' PRESENCIAL 3 25)"
passo "no rascunho muda-se tudo" 200 "d['titulo'] == 'Backend Java Júnior' and d['modalidade'] == 'PRESENCIAL' and d['numeroVagas'] == 3"
pedido GET "/vagas/$V/alteracoes" "$EMP"; passo "o rascunho não tem histórico" 200 "d == []"
pedido GET "/vagas/minhas/$V" "$EMP"; passo "a empresa abre o seu rascunho" 200 "d['estado'] == 'RASCUNHO'"

# ---------- 2. publicar e candidaturas ----------
pedido PATCH "/vagas/$V/publicar" "$EMP"; passo "publicar" 200 "d['estado'] == 'PUBLICADA'"
json POST "/vagas/$V/candidaturas" "$EA" '{}'; passo "Ana candidata-se" 201; CA=$(campo "d['id']")
json POST "/vagas/$V/candidaturas" "$EB" '{}'; passo "Bruno candidata-se" 201; CB=$(campo "d['id']")

# ---------- 3. alterações simples e críticas ----------
json PUT "/vagas/$V" "$EMP" "$(VAGA_JSON 'Backend Java Júnior' PRESENCIAL 3 30 'Nova descrição.')"
passo "alteração simples grava logo" 200 "d['descricao'] == 'Nova descrição.'"
pedido GET "/vagas/$V/alteracoes" "$EMP"
passo "o histórico tem a descrição e a data" 200 "sorted(x['campo'] for x in d) == ['dataLimiteCandidatura', 'descricao']"
json PUT "/vagas/$V" "$EMP" "$(VAGA_JSON 'Backend Java Júnior' REMOTO 3 30 'Nova descrição.')"
passo "crítica sem confirmar dá 409" 409 "d['camposCriticos'] == ['modalidade'] and d['candidatosAtivos'] == 2"
json PUT "/vagas/$V" "$EMP" "$(VAGA_JSON 'Backend Java Júnior' REMOTO 3 20 'Nova descrição.')"
passo "a data-limite só pode ser adiada" 422 "d['mensagem'] == 'A data-limite só pode ser adiada.'"
CONF=$(VAGA_JSON 'Backend Java Júnior' REMOTO 3 30 'Nova descrição.' | sed 's/}$/,"confirmarCriticas":true}/')
json PUT "/vagas/$V" "$EMP" "$CONF"; passo "crítica confirmada grava" 200 "d['modalidade'] == 'REMOTO'"
pedido GET "/notificacoes?size=50" "$EA"
passo "a Ana recebe VAGA_ALTERADA" 200 "any(x['tipo'] == 'VAGA_ALTERADA' and 'modalidade (Presencial → Remoto)' in x['mensagem'] for x in d['content'])"

# ---------- 4. competências e cursos ----------
json PUT "/vagas/$V/competencias" "$EMP" "{\"competencias\":[{\"competenciaId\":$J,\"obrigatoria\":true,\"nivelMinimo\":3}]}"
passo "competência obrigatória sem confirmar dá 409" 409 "d['camposCriticos'] == ['competencias']"
json PUT "/vagas/$V/competencias?confirmarCriticas=true" "$EMP" "{\"competencias\":[{\"competenciaId\":$J,\"obrigatoria\":true,\"nivelMinimo\":3}]}"
passo "com a confirmação grava" 200 "len(d) == 1"
pedido GET "/vagas/$V/alteracoes" "$EMP"; passo "o histórico tem as competências" 200 "d[0]['campo'] == 'competencias' and d[0]['depois'] == 'Java (obrigatória, 3)'"

json PUT "/vagas/$V" "$EMP" "$(VAGA_JSON 'Backend Java Sénior' REMOTO 3 30 'Nova descrição.' | sed "s/}$/,\"competencias\":[{\"competenciaId\":$J,\"obrigatoria\":true,\"nivelMinimo\":4}],\"cursoIds\":[]}/")"
passo "dados e competências num só pedido: um só 409 com os dois campos" 409 "d['camposCriticos'] == ['titulo', 'competencias'] and d['candidatosAtivos'] == 2"
pedido GET "/vagas/$V" "$EMP"; passo "e nada foi gravado" 200 "d['titulo'] == 'Backend Java Júnior'"

# ---------- 5. lugares e funil ----------
for c in $CA $CB; do
  json PUT "/candidaturas/$c/entrevista" "$EMP" "{\"dataHora\":\"$AMANHA_ISO\",\"formato\":\"PRESENCIAL\",\"local\":\"Sede\"}" >/dev/null
  json POST "/candidaturas/$c/aprovar" "$EMP" '{}' >/dev/null
done
json PUT "/vagas/$V" "$EMP" "$(VAGA_JSON 'Backend Java Júnior' REMOTO 1 30 'Nova descrição.')"
passo "menos lugares do que ofertas dá 422" 422 "d['mensagem'] == 'Não pode ter menos lugares do que ofertas e confirmações (2).'"
pedido GET "/vagas/minhas?estado=PUBLICADA" "$EMP"
passo "o funil em /vagas/minhas" 200 "[x['candidaturas'] for x in d['content'] if x['id'] == $V][0] == {'porAnalisar': 0, 'entrevista': 0, 'oferta': 2, 'confirmadas': 0}"
pedido GET "/vagas/$V" "$EMP"; passo "a rota pública não traz o funil" 200 "d['candidaturas'] is None"

# ---------- 6. acessos ----------
json POST /empresas "" '{"nome":"Outra SA","nif":"5417000799","emailContacto":"rh@outra.ao"}'; O_ID=$(campo "d['id']")
pedido POST "/empresas/$O_ID/aprovar" "$ADMIN"; TOKO=$(campo "d['linkAtivacao'].split('token=')[1]")
json POST /empresas/ativar-conta "" "{\"token\":\"$TOKO\",\"definirSenha\":\"$SENHA\"}"
login rh@outra.ao "$SENHA"; OUTRA=$(campo "d['token']")
json PUT "/vagas/$V" "$OUTRA" "$(VAGA_JSON 'X' REMOTO 3 30)"; passo "outra empresa não edita" 404
pedido GET "/vagas/$V/alteracoes" "$OUTRA"; passo "outra empresa não vê o histórico" 404
json PUT "/vagas/$V" "$EA" "$(VAGA_JSON 'X' REMOTO 3 30)"; passo "o estudante não edita" 403

# ---------- resultado ----------
echo
if [ $FALHAS = 0 ]; then echo "TODOS OS PASSOS OK"; exit 0
else echo "$FALHAS PASSO(S) FALHARAM"; grep -E "ERROR|Exception" "$LOG" | head -10; exit 1; fi

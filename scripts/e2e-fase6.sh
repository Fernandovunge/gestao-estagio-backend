#!/usr/bin/env bash
# Percurso da Fase 6 (notificações) contra uma base temporária.
# Cria a base gestao_estagios_e2e_f6, arranca a aplicação na porta 8093 com o email desligado,
# percorre candidatura → estágio → registo devolvido e verifica os avisos de cada pessoa,
# a contagem, marcar como lido, o bloqueio aos avisos de outros e o tempo real (SSE).
# Uso: bash scripts/e2e-fase6.sh
set -uo pipefail
cd "$(dirname "$0")/.."

getv() { grep -E "^$1=" .env | head -1 | cut -d= -f2-; }
export PGPASSWORD="$(getv DB_PASSWORD)"
DB_H=$(getv DB_HOST); DB_P=$(getv DB_PORT); DB_U=$(getv DB_USER)
BASE=gestao_estagios_e2e_f6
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
json POST /usuarios/instituicao "$ADMIN" '{"nomeCompleto":"Coordenação","email":"coord@insutec.ao"}'
passo "conta criada: email desligado, senha na resposta" 201 "d['credenciaisEnviadas'] == False and bool(d['senhaTemporaria'])"
TMPC=$(campo "d['senhaTemporaria']")
login coord@insutec.ao "$TMPC"; COORD=$(trocar_senha "$(campo "d['token']")" "$TMPC" "$SENHA")
json POST /tipos-documento "$COORD" '{"nome":"Declaração de frequência","obrigatorio":true}'; T_FREQ=$(campo "d['id']")
json POST /orientadores "$COORD" '{"nomeCompleto":"Docente Orientador","email":"ori@insutec.ao","departamento":"Informática"}'
O_ID=$(campo "d['id']"); TMPO=$(campo "d['senhaTemporaria']")
login ori@insutec.ao "$TMPO"; ORI=$(trocar_senha "$(campo "d['token']")" "$TMPO" "$SENHA")
json POST /estudantes "$COORD" '{"nomeCompleto":"Ana Silva","email":"ana@insutec.ao","numeroEstudante":"INF601"}'
passo "estudante registado: senha na resposta" 201 "d['credenciaisEnviadas'] == False and bool(d['senhaTemporaria'])"
TMPE=$(campo "d['senhaTemporaria']")
login INF601 "$TMPE"; EA=$(trocar_senha "$(campo "d['token']")" "$TMPE" "$SENHA")
pedido POST "/estudantes/me/documentos/$T_FREQ" "$EA" -F "ficheiro=@$TMP/doc.pdf;type=application/pdf"

json POST /empresas "" '{"nome":"Empresa X","nif":"5417000601","emailContacto":"rh@empresax.ao"}'; EMP_ID=$(campo "d['id']")
avisos "$ADMIN"; passo "admin recebe EMPRESA_REGISTADA" 200 "$(tem EMPRESA_REGISTADA)"
pedido POST "/empresas/$EMP_ID/aprovar" "$ADMIN"
passo "empresa aprovada: link na resposta" 200 "d['credenciaisEnviadas'] == False and 'token=' in d['linkAtivacao']"
TOKC=$(campo "d['linkAtivacao'].split('token=')[1]")
json POST /empresas/ativar-conta "" "{\"token\":\"$TOKC\",\"definirSenha\":\"$SENHA\"}"
login rh@empresax.ao "$SENHA"; EX=$(campo "d['token']")
json POST /empresas/me/supervisores "$EX" '{"nomeCompleto":"Supervisor X","email":"sup@empresax.ao","cargo":"Engenheiro"}'
S_ID=$(campo "d['id']"); TMPS=$(campo "d['senhaTemporaria']")
login sup@empresax.ao "$TMPS"; SUP=$(trocar_senha "$(campo "d['token']")" "$TMPS" "$SENHA")
json POST /vagas "$EX" "{\"titulo\":\"Backend Java\",\"descricao\":\"Estágio\",\"areaFormacao\":\"Informática\",\"modalidade\":\"HIBRIDO\",\"numeroVagas\":1,\"dataLimiteCandidatura\":\"$(DIA +20)\"}"
V1=$(campo "d['id']"); pedido PATCH "/vagas/$V1/publicar" "$EX"

# ---------- 2. candidatura ----------
pedido GET /documentos/pendentes?size=50 "$COORD"
LISTA=$(python3 -c "import json; d=json.load(open('$R')); print(json.dumps([{'id': x['id'], 'ficheiroId': x['ficheiroId']} for x in d['content']]))")
json POST /documentos/validar "$COORD" "{\"documentos\":$LISTA}"
avisos "$EA"; passo "estudante recebe DOCUMENTO_VALIDADO" 200 "$(tem DOCUMENTO_VALIDADO)"

json POST "/vagas/$V1/candidaturas" "$EA" '{}'; passo "estudante candidata-se" 201; CA=$(campo "d['id']")
avisos "$EX"; passo "empresa recebe CANDIDATURA_NOVA" 200 "$(tem CANDIDATURA_NOVA)"
avisos "$EA"; passo "o estudante não recebe aviso da sua própria candidatura" 200 "$(nao_tem CANDIDATURA_NOVA)"
json PUT "/candidaturas/$CA/entrevista" "$EX" "{\"dataHora\":\"$AMANHA_ISO\",\"formato\":\"PRESENCIAL\",\"local\":\"Sede\"}"
avisos "$EA"; passo "estudante recebe ENTREVISTA_MARCADA" 200 "$(tem ENTREVISTA_MARCADA)"
avisos "$EX"; passo "a empresa não recebe aviso da sua própria ação" 200 "$(nao_tem ENTREVISTA_MARCADA)"
json POST "/candidaturas/$CA/aprovar" "$EX" '{}'
avisos "$EA"; passo "estudante recebe OFERTA_RECEBIDA" 200 "$(tem OFERTA_RECEBIDA)"
pedido POST "/candidaturas/$CA/confirmar" "$EA"; passo "estudante confirma" 200
avisos "$EX"; passo "empresa recebe OFERTA_RESPONDIDA" 200 "$(tem OFERTA_RESPONDIDA)"

# ---------- 3. estágio ----------
pedido GET /estagios/meu "$EA"; ESTA=$(campo "d['id']")
PREP="{\"supervisorId\":$S_ID,\"dataInicio\":\"$T\",\"dataFim\":\"$(DIA +60)\",\"diasTrabalho\":$TODOS_DIAS,\"horaEntrada\":\"08:00\",\"horaSaida\":\"17:00\",\"pausaMinutos\":60,\"modalidade\":\"REMOTO\"}"
json PUT "/estagios/$ESTA/preparacao" "$EX" "$PREP"; passo "empresa prepara o estágio" 200
json PATCH "/estagios/$ESTA/orientador" "$COORD" "{\"orientadorId\":$O_ID}"
avisos "$ORI"; passo "orientador recebe ORIENTADOR_ATRIBUIDO" 200 "$(tem ORIENTADOR_ATRIBUIDO)"
json PUT "/estagios/$ESTA/atividades" "$EX" "{\"atividades\":[{\"titulo\":\"Ecrã de login\",\"prazo\":\"$(DIA +5)\"},{\"titulo\":\"Testes\",\"prazo\":\"$(DIA +20)\"}]}"
passo "empresa define o plano de atividades" 200; A1=$(campo "d[0]['id']")
avisos "$EA"; passo "na preparação o estudante não é avisado do plano (ainda não o vê)" 200 "not $(tem PLANO_ALTERADO)"
sleep 7
pedido GET /estagios/meu "$EA"; passo "o estágio começou" 200 "d['estado'] == 'EM_CURSO'"
avisos "$EA"; passo "estudante recebe ESTAGIO_INICIADO" 200 "$(tem ESTAGIO_INICIADO)"
avisos "$SUP"; passo "supervisor recebe ESTAGIO_INICIADO" 200 "$(tem ESTAGIO_INICIADO)"
avisos "$ORI"; passo "orientador recebe ESTAGIO_INICIADO" 200 "$(tem ESTAGIO_INICIADO)"

sql "update estagio set inicio_efetivo = inicio_efetivo - 14, data_inicio = data_inicio - 14 where id = $ESTA"
json POST "/estagios/$ESTA/registos" "$EA" "{\"data\":\"$(DIA -2)\",\"atividades\":\"Trabalhei no módulo de login.\",\"horas\":8}"
R2=$(campo "d['id']")
json POST "/registos/$R2/devolver" "$SUP" '{"comentario":"Descreva melhor o que fez."}'
avisos "$EA"; passo "estudante recebe REGISTO_DEVOLVIDO com o motivo" 200 \
  "any(n['tipo'] == 'REGISTO_DEVOLVIDO' and 'Descreva melhor' in n['mensagem'] for n in d['content'])"

# ---------- 4. contagem e marcar como lido ----------
pedido GET /notificacoes/contagem "$EA"; N=$(campo "d['naoLidas']")
passo "contagem das não lidas" 200 "d['naoLidas'] >= 5"
pedido GET "/notificacoes?apenasNaoLidas=true&size=1" "$EA"; ID1=$(campo "d['content'][0]['id']")
pedido PATCH "/notificacoes/$ID1/lida" "$EA"; passo "marca um aviso como lido" 204
pedido GET /notificacoes/contagem "$EA"; passo "contagem desce 1" 200 "d['naoLidas'] == $N - 1"
avisos "$EX"; ID_EMP=$(campo "d['content'][0]['id']")
pedido PATCH "/notificacoes/$ID_EMP/lida" "$EA"; passo "aviso de outra pessoa dá 404" 404
pedido PATCH /notificacoes/lidas "$EA"; passo "marca todos como lidos" 204
pedido GET /notificacoes/contagem "$EA"; passo "contagem a zero" 200 "d['naoLidas'] == 0"
pedido GET "/notificacoes?size=200" "$EA"; passo "a página tem no máximo 50" 200 "d['size'] == 50"

# ---------- 5. tempo real (SSE) ----------
curl -s -N -H "Authorization: Bearer $SUP" "$API/notificacoes/stream" > "$TMP/sse" &
CURL=$!
sleep 2
pedido POST "/atividades/$A1/submeter" "$EA" -F "descricao=Fiz o formulário de login com validação dos campos."
passo "estudante submete uma atividade" 200
sleep 2
kill "$CURL" 2>/dev/null; wait "$CURL" 2>/dev/null
C=200; printf '{}' > "$R"
grep -q "event:contagem" "$TMP/sse" || C=500; passo "SSE envia a contagem ao ligar" 200
C=200; grep -q "event:notificacao" "$TMP/sse" && grep -q "ATIVIDADE_SUBMETIDA" "$TMP/sse" || C=500
passo "SSE do supervisor entrega a atividade submetida em tempo real" 200
C=$(curl -s -o /dev/null -w "%{http_code}" "$API/notificacoes/stream"); passo "SSE sem token dá 401" 401

# ---------- 5b. documento obrigatório novo ----------
json POST /tipos-documento "$COORD" '{"nome":"Seguro escolar","obrigatorio":true}'; passo "coordenação pede um documento novo" 201
sleep 1
avisos "$EA"; passo "estudante recebe DOCUMENTO_PEDIDO" 200 \
  "any(n['tipo'] == 'DOCUMENTO_PEDIDO' and 'Seguro escolar' in n['mensagem'] for n in d['content'])"
json POST /tipos-documento "$COORD" '{"nome":"Inscrição na feira","obrigatorio":true,"aplicaA":"SEM_ESTAGIO"}'
passo "tipo só para quem não tem estágio" 201 "d['aplicaA'] == 'SEM_ESTAGIO'"
sleep 1
avisos "$EA"; passo "a estudante em estágio não recebe o aviso de um tipo só sem estágio" 200 \
  "not any('Inscrição na feira' in n['mensagem'] for n in d['content'])"
pedido GET /estudantes/me/documentos "$EA"; passo "nem vê esse tipo nos seus documentos" 200 \
  "not any(t['tipoNome'] == 'Inscrição na feira' for t in d)"
json POST /tipos-documento "$COORD" '{"nome":"Carta opcional","obrigatorio":false}'
avisos "$EA"; passo "um documento opcional não gera aviso" 200 \
  "not any(n['tipo'] == 'DOCUMENTO_PEDIDO' and 'Carta opcional' in n['mensagem'] for n in d['content'])"

# ---------- 6. email desligado e log limpo ----------
sleep 3
C=200; [ "$(sql "select count(*) from notificacao where email_estado = 'PENDENTE'")" = "0" ] || C=500
passo "com o email desligado não ficam emails pendentes" 200
C=200; grep -qE " ERROR |already committed" "$LOG" && C=500
passo "log sem erros" 200

# ---------- resultado ----------
echo
if [ $FALHAS = 0 ]; then echo "TODOS OS PASSOS OK"; exit 0
else echo "$FALHAS PASSO(S) FALHARAM"; tail -40 "$LOG" | grep -E "ERROR|Exception" | head -10; exit 1; fi

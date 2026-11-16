#!/usr/bin/env bash
# Percurso do plano de atividades da empresa (spec 2026-11-15) contra uma base temporária.
# Cria a base gestao_estagios_e2e_plano, arranca a aplicação na porta 8091,
# corre o percurso e apaga tudo no fim (também em caso de erro).
# Uso: bash scripts/e2e-plano.sh
set -uo pipefail
cd "$(dirname "$0")/.."

getv() { grep -E "^$1=" .env | head -1 | cut -d= -f2-; }
export PGPASSWORD="$(getv DB_PASSWORD)"
DB_H=$(getv DB_HOST); DB_P=$(getv DB_PORT); DB_U=$(getv DB_USER)
BASE=gestao_estagios_e2e_plano
PORTA=8091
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

# A tarefa automática corre de 5 em 5 segundos (em produção é de hora a hora).
STORAGE_DIR="$TMP/storage" java -jar target/gestao-estagios-0.0.1-SNAPSHOT.jar --spring.mail.host= \
  --server.port=$PORTA --spring.datasource.url="jdbc:postgresql://$DB_H:$DB_P/$BASE" \
  --app.seguranca.limite-ip-por-minuto=1000 \
  "--app.estagios.transicoes-cron=*/5 * * * * *" >"$LOG" 2>&1 &
PID=$!
for _ in $(seq 1 60); do
  grep -qE "Conta inicial de administrador criada|APPLICATION FAILED" "$LOG" && break; sleep 1
done
# O admin inicial é criado logo depois de "Started": esperar por ele evita um 401 no primeiro login.
grep -q "Conta inicial de administrador criada" "$LOG" || { echo "A aplicação não arrancou"; tail -30 "$LOG"; exit 1; }

pdf "$TMP/doc.pdf"
SENHA="SenhaForte#2026"
sql() { psql -q -At -h "$DB_H" -p "$DB_P" -U "$DB_U" -d "$BASE" -c "$1"; }
DIA() { TZ=Africa/Luanda date -d "$1 days" +%F; }   # DIA -3 · DIA +60
T=$(DIA 0)
AMANHA_ISO=$(date -d "+1 day" +%Y-%m-%dT10:00:00%:z)
TODOS_DIAS='["MONDAY","TUESDAY","WEDNESDAY","THURSDAY","FRIDAY","SATURDAY","SUNDAY"]'
registo() { json POST "/estagios/$1/registos" "$2" "{\"data\":\"$3\",\"atividades\":\"Trabalhei no módulo de login.\",\"horas\":8}"; }

# ---------- contas ----------
login "$(getv BOOTSTRAP_ADMIN_EMAIL)" "$(getv BOOTSTRAP_ADMIN_SENHA)"
ADMIN=$(trocar_senha "$(campo "d['token']")" "$(getv BOOTSTRAP_ADMIN_SENHA)" "$SENHA")
json POST /usuarios/instituicao "$ADMIN" '{"nomeCompleto":"Coordenação","email":"coord@insutec.ao"}'; TMPC=$(campo "d['senhaTemporaria']")
login coord@insutec.ao "$TMPC"; COORD=$(trocar_senha "$(campo "d['token']")" "$TMPC" "$SENHA")

json POST /tipos-documento "$COORD" '{"nome":"Declaração de frequência","obrigatorio":true}'; T_FREQ=$(campo "d['id']")
json POST /tipos-documento "$COORD" '{"nome":"Declaração com notas","obrigatorio":true}'; T_NOTAS=$(campo "d['id']")

json POST /orientadores "$COORD" '{"nomeCompleto":"Docente Orientador","email":"ori@insutec.ao","departamento":"Informática"}'
O_ID=$(campo "d['id']"); TMPO=$(campo "d['senhaTemporaria']")
login ori@insutec.ao "$TMPO"; ORI=$(trocar_senha "$(campo "d['token']")" "$TMPO" "$SENHA")

criar_estudante() {  # criar_estudante NUMERO EMAIL -> imprime "id token"
  json POST /estudantes "$COORD" "{\"nomeCompleto\":\"Estudante $1\",\"email\":\"$2\",\"numeroEstudante\":\"$1\"}"
  local id tmp tok; id=$(campo "d['id']"); tmp=$(campo "d['senhaTemporaria']")
  login "$1" "$tmp"; tok=$(trocar_senha "$(campo "d['token']")" "$tmp" "$SENHA")
  echo "$id $tok"
}
enviar() { pedido POST "/estudantes/me/documentos/$2" "$1" -F "ficheiro=@$TMP/doc.pdf;type=application/pdf"; }
read EA_ID EA < <(criar_estudante INF401 a@insutec.ao)
read EB_ID EB < <(criar_estudante INF402 b@insutec.ao)
enviar "$EA" "$T_FREQ"; enviar "$EA" "$T_NOTAS"
enviar "$EB" "$T_FREQ"; enviar "$EB" "$T_NOTAS"

criar_empresa() {  # criar_empresa NIF EMAIL -> imprime token
  json POST /empresas "" "{\"nome\":\"Empresa $1\",\"nif\":\"$1\",\"emailContacto\":\"$2\"}"
  local id tok; id=$(campo "d['id']")
  pedido POST "/empresas/$id/aprovar" "$ADMIN"; tok=$(campo "d['linkAtivacao'].split('token=')[1]")
  json POST /empresas/ativar-conta "" "{\"token\":\"$tok\",\"definirSenha\":\"$SENHA\"}"
  login "$2" "$SENHA"; campo "d['token']"
}
criar_vaga() {  # criar_vaga TOKEN TITULO LUGARES -> imprime id
  json POST /vagas "$1" "{\"titulo\":\"$2\",\"descricao\":\"Estágio\",\"areaFormacao\":\"Informática\",\"modalidade\":\"HIBRIDO\",\"numeroVagas\":$3,\"dataLimiteCandidatura\":\"$(DIA +20)\"}"
  local id; id=$(campo "d['id']"); pedido PATCH "/vagas/$id/publicar" "$1"; echo "$id"
}
criar_supervisor() {  # criar_supervisor TOKEN_EMPRESA EMAIL -> imprime "id token"
  json POST /empresas/me/supervisores "$1" "{\"nomeCompleto\":\"Supervisor $2\",\"email\":\"$2\",\"cargo\":\"Engenheiro\"}"
  local id tmp tok; id=$(campo "d['id']"); tmp=$(campo "d['senhaTemporaria']")
  login "$2" "$tmp"; tok=$(trocar_senha "$(campo "d['token']")" "$tmp" "$SENHA")
  echo "$id $tok"
}
EX=$(criar_empresa 5417000401 rh@empresax.ao)
EY=$(criar_empresa 5417000402 rh@empresay.ao)
read S_ID SUP < <(criar_supervisor "$EX" sup@empresax.ao)
read S2_ID SUP2 < <(criar_supervisor "$EX" sup2@empresax.ao)
V1=$(criar_vaga "$EX" "Backend Java" 2)
V2=$(criar_vaga "$EY" "Frontend" 1)

oferta() {  # oferta TOKEN_ESTUDANTE VAGA -> imprime id da candidatura aprovada pela empresa X
  json POST "/vagas/$2/candidaturas" "$1" '{}'; local c; c=$(campo "d['id']")
  json PUT "/candidaturas/$c/entrevista" "$EX" "{\"dataHora\":\"$AMANHA_ISO\",\"formato\":\"PRESENCIAL\",\"local\":\"Sede\"}"
  json POST "/candidaturas/$c/aprovar" "$EX" '{}'
  echo "$c"
}
CA=$(oferta "$EA" "$V1")

# ---------- 1. modelo da empresa e pendência ----------
pedido POST "/candidaturas/$CA/confirmar" "$EA"; pedido GET /estagios/meu "$EA"; ESTA=$(campo "d['id']")
HORARIO='"horaEntrada":"08:00","horaSaida":"17:00","pausaMinutos":60,"modalidade":"REMOTO"'
json PUT "/estagios/$ESTA/preparacao" "$EX" "{\"supervisorId\":$S_ID,\"dataInicio\":\"$T\",\"dataFim\":\"$(DIA +60)\",\"diasTrabalho\":$TODOS_DIAS,$HORARIO}"
json PATCH "/estagios/$ESTA/orientador" "$COORD" "{\"orientadorId\":$O_ID}"
pedido GET "/documentos/pendentes?size=50" "$COORD"
LISTA=$(python3 -c "import json; d=json.load(open('$R')); print(json.dumps([{'id': x['id'], 'ficheiroId': x['ficheiroId']} for x in d['content']]))")
json POST /documentos/validar "$COORD" "{\"documentos\":$LISTA}"
sleep 7
pedido GET "/estagios/$ESTA" "$EX"
passo "sem plano o estágio não começa" 200 "d['estado'] == 'EM_PREPARACAO' and d['pendencias'] == ['Falta o plano de atividades.']"

json POST /planos-modelo "$EX" '{"nome":"Backend — 8 semanas","atividades":[{"titulo":"Ambiente","diaPrazo":1},{"titulo":"API de login","diaPrazo":5}]}'
passo "empresa cria um modelo de plano" 201 "len(d['atividades']) == 2"; MOD=$(campo "d['id']")
json POST /planos-modelo "$EY" '{"nome":"Backend — 8 semanas","atividades":[{"titulo":"Integração","diaPrazo":1}]}'
passo "outra empresa pode ter um modelo com o mesmo nome" 201
json POST "/estagios/$ESTA/atividades/aplicar-modelo" "$EY" "{\"modeloId\":$MOD}"; passo "outra empresa não aplica no estágio" 404
json POST "/estagios/$ESTA/atividades/aplicar-modelo" "$EX" "{\"modeloId\":$MOD}"
passo "empresa aplica o modelo: prazos a partir do início" 200 "[a['prazo'] for a in d] == ['$T', '$(DIA +4)']"
A1=$(campo "d[0]['id']"); A2=$(campo "d[1]['id']")
pedido GET /notificacoes "$EA"; passo "estudante recebe PLANO_ALTERADO" 200 "any(n['tipo'] == 'PLANO_ALTERADO' for n in d['content'])"
sleep 7
pedido GET "/estagios/$ESTA" "$EA"; passo "com plano o estágio começa" 200 "d['estado'] == 'EM_CURSO'"

# ---------- 2. entrega fechada ----------
pdf "$TMP/prova.pdf"
pedido POST "/atividades/$A1/submeter" "$EA" -F "descricao=Ambiente configurado e testes a correr." -F "anexos=@$TMP/prova.pdf;type=application/pdf"
passo "estudante entrega com anexo" 200 "d['atividade']['estado'] == 'SUBMETIDA' and len(d['submissoes'][0]['anexos']) == 1"
FIC=$(campo "d['submissoes'][0]['anexos'][0]['ficheiroId']")
pedido POST "/atividades/$A1/submeter" "$EA" -F "descricao=Quero acrescentar mais uma coisa à entrega."
passo "a entrega já submetida não se altera" 422 "d['mensagem'] == 'Só é possível submeter atividades por submeter.'"
pedido PUT "/atividades/$A1" "$EA"; passo "não há rota para alterar uma entrega" 405
pedido GET "/atividades/anexos/$FIC" "$SUP"; passo "o supervisor abre o anexo" 200
pedido GET "/atividades/anexos/$FIC" "$EY"; passo "outra empresa não abre o anexo" 404
pedido GET /atividades/por-validar "$SUP"; passo "a atividade está na fila do supervisor" 200 "[x['atividadeId'] for x in d] == [$A1]"
pedido GET /notificacoes "$SUP"; passo "supervisor recebe ATIVIDADE_SUBMETIDA" 200 "any(n['tipo'] == 'ATIVIDADE_SUBMETIDA' for n in d['content'])"

# ---------- 3. rejeitar, novo prazo, validar ----------
json POST "/atividades/$A1/rejeitar" "$SUP" '{}'; passo "rejeitar sem comentário dá 400" 400 "d['mensagem'] == 'Indique o motivo da rejeição.'"
json POST "/atividades/$A1/rejeitar" "$SUP" '{"comentario":"Faltam os testes de integração."}'
passo "supervisor rejeita" 200 "d['atividade']['estado'] == 'REJEITADA'"
pedido GET /notificacoes "$EA"; passo "estudante recebe ATIVIDADE_DECIDIDA" 200 "any(n['tipo'] == 'ATIVIDADE_DECIDIDA' and 'rejeitada' in n['mensagem'] for n in d['content'])"
json POST "/atividades/$A1/novo-prazo" "$SUP" "{\"prazo\":\"$(DIA +2)\",\"motivo\":\"Mais uma oportunidade.\"}"
passo "supervisor dá novo prazo" 200 "d['atividade']['estado'] == 'POR_SUBMETER'"
pedido POST "/atividades/$A1/submeter" "$EA" -F "descricao=Ambiente configurado, agora com testes de integração."
passo "segunda entrega guarda a primeira" 200 "[s['numero'] for s in d['submissoes']] == [1, 2] and d['submissoes'][0]['decisao'] == 'REJEITADA'"
json POST "/atividades/$A1/validar" "$SUP" '{}'; passo "supervisor valida" 200 "d['atividade']['estado'] == 'VALIDADA'"

# ---------- 4. prazo falhado ----------
sql "update atividade set prazo = current_date - 1 where id = $A2"
sleep 7
pedido GET "/estagios/$ESTA/atividades" "$EA"; passo "a tarefa automática marca não entregue" 200 "[a['estado'] for a in d if a['id'] == $A2] == ['NAO_ENTREGUE']"
pedido POST "/atividades/$A2/submeter" "$EA" -F "descricao=Tentei entregar depois do prazo terminar."
passo "não se entrega depois do prazo" 422 "d['mensagem'] == 'Só é possível submeter atividades por submeter.'"
pedido GET /notificacoes "$EA"; passo "estudante recebe ATIVIDADE_NAO_ENTREGUE" 200 "any(n['tipo'] == 'ATIVIDADE_NAO_ENTREGUE' for n in d['content'])"
pedido GET "/estagios/$ESTA/resumo" "$COORD"; passo "o resumo conta o plano" 200 "d['atividades']['validadas'] == 1 and d['atividades']['naoEntregues'] == 1"

# ---------- 5. plano depois do início ----------
pedido GET "/estagios/$ESTA/atividades" "$EX"
ATUAL=$(python3 -c "import json; d=json.load(open('$R')); print(json.dumps({'atividades':[{'id':a['id'],'titulo':a['titulo'],'descricao':a['descricao'],'prazo':a['prazo']} for a in d if a['estado'] != 'CANCELADA'] + [{'titulo':'Documentação da API','prazo':'$(DIA +10)'}]}))")
json PUT "/estagios/$ESTA/atividades" "$EX" "$ATUAL"; passo "empresa acrescenta uma atividade depois do início" 200 "len(d) == 3"
json PUT "/estagios/$ESTA/atividades" "$SUP" "$ATUAL"; passo "o supervisor não mexe no plano" 403
pedido GET "/estagios/$ESTA/tarefas" "$SUP"; passo "as tarefas do supervisor já não existem" 404

# ---------- resultado ----------
echo
if [ $FALHAS = 0 ]; then echo "TODOS OS PASSOS OK"; exit 0
else echo "$FALHAS PASSO(S) FALHARAM"; tail -40 "$LOG" | grep -E "ERROR|Exception" | head -10; exit 1; fi

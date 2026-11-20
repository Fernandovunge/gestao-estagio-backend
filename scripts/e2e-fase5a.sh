#!/usr/bin/env bash
# Percurso da Fase 5A (presença: entrada/saída, localização, horário, avisos, falta).
# Cria a base gestao_estagios_e2e_f5a, arranca a aplicação na porta 8099,
# corre o percurso e apaga tudo no fim (também em caso de erro).
# Uso: bash scripts/e2e-fase5a.sh
set -uo pipefail
cd "$(dirname "$0")/.."

getv() { grep -E "^$1=" .env | head -1 | cut -d= -f2-; }
export PGPASSWORD="$(getv DB_PASSWORD)"
DB_H=$(getv DB_HOST); DB_P=$(getv DB_PORT); DB_U=$(getv DB_USER)
BASE=gestao_estagios_e2e_f5a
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
psql -q -h "$DB_H" -p "$DB_P" -U "$DB_U" -d postgres \
  -c "drop database if exists $BASE" -c "create database $BASE" >/dev/null 2>&1
./mvnw -o -q package -DskipTests || { echo "A compilação falhou"; exit 1; }

# A tarefa automática corre de 5 em 5 segundos (em produção é de hora a hora).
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
login "$(getv BOOTSTRAP_ADMIN_EMAIL)" "$BOOT_SENHA"
ADMIN=$(trocar_senha "$(campo "d['token']")" "$BOOT_SENHA" "$SENHA")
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
CB=$(oferta "$EB" "$V1")

# ---------- 1. confirmação e preparação com local e horário ----------
pedido POST "/candidaturas/$CA/confirmar" "$EA"; passo "estudante confirma a oferta" 200
pedido GET /estagios/meu "$EA"; ESTA=$(campo "d['id']")
passo "estágio novo tem 7 pendências" 200 "len(d['pendencias']) == 7 and 'Falta o local do estágio.' in d['pendencias'] and 'Falta o plano de atividades.' in d['pendencias']"

LOCAL='"local":{"latitude":-8.8147,"longitude":13.2302,"raioMetros":300}'
HORARIO='"horaEntrada":"08:00","horaSaida":"17:00","pausaMinutos":60'
json PUT "/estagios/$ESTA/preparacao" "$EX" "{\"supervisorId\":$S_ID,\"dataInicio\":\"$T\",\"dataFim\":\"$(DIA +1)\",\"diasTrabalho\":$TODOS_DIAS,$HORARIO,\"modalidade\":\"PRESENCIAL\",$LOCAL}"
passo "menos de 80 horas previstas dá 422" 422 "d['mensagem'] == 'O estágio prevê 16 horas; o mínimo é 80.'"
json PUT "/estagios/$ESTA/preparacao" "$EX" "{\"supervisorId\":$S_ID,\"dataInicio\":\"$T\",\"dataFim\":\"$(DIA +60)\",\"diasTrabalho\":$TODOS_DIAS,$HORARIO,\"modalidade\":\"PRESENCIAL\"}"
passo "presencial sem local dá 422" 422 "d['mensagem'] == 'O local do estágio é obrigatório para estágios presenciais ou híbridos.'"
json PUT "/estagios/$ESTA/preparacao" "$EX" "{\"supervisorId\":$S_ID,\"dataInicio\":\"$T\",\"dataFim\":\"$(DIA +60)\",\"diasTrabalho\":$TODOS_DIAS,$HORARIO,\"modalidade\":\"PRESENCIAL\",$LOCAL}"
passo "empresa prepara com horário e local" 200 "float(d['horasSemanais']) == 56 and d['local']['raioMetros'] == 300"
pedido GET "/estagios/$ESTA" "$EA"; passo "o estudante não vê o local" 200 "d['local'] is None and d['horaEntrada'] == '08:00:00'"
json PATCH "/estagios/$ESTA/orientador" "$COORD" "{\"orientadorId\":$O_ID}"; passo "coordenação atribui o orientador" 200
json PUT "/estagios/$ESTA/atividades" "$EX" "{\"atividades\":[{\"titulo\":\"Ecrã de login\",\"prazo\":\"$(DIA +5)\"}]}"; passo "empresa define o plano de atividades" 200

# ---------- 2. início automático ----------
pedido GET "/documentos/pendentes?size=50" "$COORD"
LISTA=$(python3 -c "import json; d=json.load(open('$R')); print(json.dumps([{'id': x['id'], 'ficheiroId': x['ficheiroId']} for x in d['content']]))")
json POST /documentos/validar "$COORD" "{\"documentos\":$LISTA}"
sleep 7
pedido GET /estagios/meu "$EA"; passo "a tarefa automática inicia o estágio" 200 "d['estado'] == 'EM_CURSO'"
# O estágio "começou" há 7 dias, para haver dias passados.
sql "update estagio set inicio_efetivo = inicio_efetivo - 7, data_inicio = data_inicio - 7 where id = $ESTA"

# ---------- 3. Cheguei / Saí ----------
pedido GET "/estagios/$ESTA/presenca/hoje" "$EA"; passo "hoje ainda sem registo" 200 "d['registo'] is None and d['diaDeTrabalho']"
json POST "/estagios/$ESTA/presenca/saida" "$EA" '{"atividades":"Trabalho do dia feito."}'
passo "saída sem entrada dá 422" 422 "d['mensagem'] == 'Ainda não marcou a entrada hoje.'"
json POST "/estagios/$ESTA/presenca/entrada" "$EA" '{"latitude":-8.8150,"longitude":13.2305,"precisaoMetros":10}'
passo "Cheguei dentro do raio" 201 "d['estado'] == 'ABERTO' and 'FORA_DO_LOCAL' not in d['avisos'] and d['entrada'] is None"
RH=$(campo "d['id']")
json POST "/estagios/$ESTA/presenca/entrada" "$EA" '{}'; passo "segunda entrada dá 409" 409 "d['mensagem'] == 'Já marcou a entrada hoje.'"
# Uma hora depois (por SQL), para o dia ter mais de meia hora.
sql "update registo_diario set entrada_em = entrada_em - interval '1 hour', submetido_em = submetido_em - interval '1 hour' where id = $RH"
json POST "/estagios/$ESTA/presenca/saida" "$EA" '{"atividades":"Configurei o ambiente de desenvolvimento.","latitude":-8.8584,"longitude":13.2312,"precisaoMetros":20}'
passo "Saí longe do local fica com FORA_DO_LOCAL" 200 \
  "d['estado'] == 'SUBMETIDO' and 'FORA_DO_LOCAL' in d['avisos'] and float(d['horas']) >= 0.5 and d['saida'] is None"
pedido GET "/estagios/$ESTA/registos" "$SUP"
passo "o supervisor vê as coordenadas e a distância" 200 \
  "d['content'][0]['saida']['distanciaMetros'] > 4000 and d['content'][0]['horaEntradaPrevista'] == '08:00:00'"
pedido GET "/estagios/$ESTA/registos" "$EA"; passo "o estudante vê os avisos mas não as coordenadas" 200 "d['content'][0]['saida'] is None and 'FORA_DO_LOCAL' in d['content'][0]['avisos']"

# ---------- 4. registo tardio e falta ----------
json POST "/estagios/$ESTA/registos" "$EA" "{\"data\":\"$T\",\"atividades\":\"Registo à mão para hoje.\",\"horas\":8}"
passo "registo tardio para hoje dá 422" 422 "d['mensagem'] == 'Para hoje use a marcação de entrada e saída.'"
json POST "/estagios/$ESTA/registos" "$EA" "{\"data\":\"$(DIA -1)\",\"atividades\":\"Esqueci-me de marcar ontem.\",\"horas\":8}"
passo "registo tardio de ontem fica com SEM_MARCACAO" 201 "d['avisos'] == ['SEM_MARCACAO']"; RO=$(campo "d['id']")
json POST "/registos/$RO/falta" "$SUP" '{"motivo":"Não esteve na empresa ontem."}'
passo "supervisor marca falta" 200 "d['estado'] == 'FALTA' and d['motivoFalta'] == 'Não esteve na empresa ontem.'"
json PUT "/registos/$RO" "$EA" "{\"data\":\"$(DIA -1)\",\"atividades\":\"Tentativa de alterar a falta.\",\"horas\":8}"
passo "falta não se altera" 422 "d['mensagem'] == 'Um registo marcado como falta não pode ser alterado.'"
pedido POST "/registos/$RH/validar" "$SUP"; passo "supervisor valida o dia de hoje" 200
json POST "/registos/$RH/falta" "$SUP" '{"motivo":"Engano."}'
passo "falta num validado dá 422" 422 "d['mensagem'] == 'Um registo validado não pode ser marcado como falta.'"

# ---------- 5. horário ----------
json PATCH "/estagios/$ESTA/horario" "$SUP" '{"horaEntrada":"07:30","horaSaida":"16:30","pausaMinutos":60}'
passo "supervisor muda o horário" 200 "d['horaEntrada'] == '07:30:00'"
pedido GET "/estagios/$ESTA/historico" "$COORD"
passo "a mudança fica no histórico" 200 "any(h['evento'] == 'HORARIO_ALTERADO' and h['detalhe'] == '08:00–17:00 → 07:30–16:30' for h in d)"

# ---------- 6. resumo ----------
pedido GET "/estagios/$ESTA/resumo" "$COORD"
passo "resumo com pontualidade, avisos e faltas" 200 \
  "d['pontualidadeChegada'] is not None and d['avisos']['FORA_DO_LOCAL'] == 1 and d['registos']['faltas'] == 1"

# ---------- resultado ----------
echo
if [ $FALHAS = 0 ]; then echo "TODOS OS PASSOS OK"; exit 0
else echo "$FALHAS PASSO(S) FALHARAM"; tail -40 "$LOG" | grep -E "ERROR|Exception" | head -10; exit 1; fi

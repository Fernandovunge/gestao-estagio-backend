#!/usr/bin/env bash
# Percurso do supervisor e das ações de grupo (Fase 4 do frontend, entrega A):
# painel do supervisor, fila "Por validar" (registos e atividades), validar entre estágios, dia especial para vários.
# Base e porta próprias; tudo é apagado no fim.
set -uo pipefail
cd "$(dirname "$0")/.."

getv() { grep -E "^$1=" .env | head -1 | cut -d= -f2-; }
export PGPASSWORD="$(getv DB_PASSWORD)"
DB_H=$(getv DB_HOST); DB_P=$(getv DB_PORT); DB_U=$(getv DB_USER)
BASE=gestao_estagios_e2e_supervisor
PORTA=8095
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
json POST /vagas "$EMP" "{\"titulo\":\"Backend Java\",\"descricao\":\"Estágio\",\"areaFormacao\":\"Informática\",\"modalidade\":\"HIBRIDO\",\"numeroVagas\":3,\"dataLimiteCandidatura\":\"$(DIA +20)\"}"
V=$(campo "d['id']"); pedido PATCH "/vagas/$V/publicar" "$EMP"

estagio_normal() {  # TOKEN_ESTUDANTE -> id do estágio, em curso há 14 dias
  json POST "/vagas/$V/candidaturas" "$1" '{}'; local c e; c=$(campo "d['id']")
  json PUT "/candidaturas/$c/entrevista" "$EMP" "{\"dataHora\":\"$AMANHA_ISO\",\"formato\":\"PRESENCIAL\",\"local\":\"Sede\"}"
  json POST "/candidaturas/$c/aprovar" "$EMP" '{}'; pedido POST "/candidaturas/$c/confirmar" "$1"
  pedido GET /estagios/meu "$1"; e=$(campo "d['id']")
  json PUT "/estagios/$e/preparacao" "$EMP" "{\"supervisorId\":$S_ID,\"dataInicio\":\"$(DIA 0)\",\"dataFim\":\"$(DIA +50)\",\"diasTrabalho\":[\"MONDAY\",\"TUESDAY\",\"WEDNESDAY\",\"THURSDAY\",\"FRIDAY\",\"SATURDAY\",\"SUNDAY\"],\"horaEntrada\":\"08:00\",\"horaSaida\":\"17:00\",\"pausaMinutos\":60,\"modalidade\":\"REMOTO\"}" >/dev/null
  json PATCH "/estagios/$e/orientador" "$COORD" "{\"orientadorId\":$O_ID}" >/dev/null
  sql "update estagio set estado = 'EM_CURSO', data_inicio = current_date - 14, inicio_efetivo = current_date - 14 where id = $e"
  sql "insert into avaliacao (estagio_id, estado, criada_em) values ($e, 'EM_CURSO', now()) on conflict do nothing"
  echo "$e"
}
ESTA=$(estagio_normal "$EA"); ESTB=$(estagio_normal "$EB")
submetido() {  # ESTAGIO DIAS_ATRAS
  sql "insert into registo_diario (estagio_id, data, atividades, horas, estado, no_prazo, submetido_em)
       values ($1, current_date - $2, 'Trabalho do dia.', 8, 'SUBMETIDO', true, now()) returning id"
}
RA=$(submetido "$ESTA" 2); RB1=$(submetido "$ESTB" 2); RB2=$(submetido "$ESTB" 3)

# Externo do orientador, em curso, com um registo submetido.
HOR="{\"dataInicio\":\"$(DIA 0)\",\"dataFim\":\"$(DIA +60)\",\"diasTrabalho\":[\"MONDAY\",\"TUESDAY\",\"WEDNESDAY\",\"THURSDAY\",\"FRIDAY\",\"SATURDAY\",\"SUNDAY\"],\"horaEntrada\":\"08:00\",\"horaSaida\":\"17:00\",\"pausaMinutos\":60,\"modalidade\":\"REMOTO\"}"
multipart_json POST /estagios-externos/pedidos "$EC" "{\"empresaNome\":\"Padaria Central\",\"empresaNif\":\"5000654321\",\"empresaContacto\":\"rh@ext.ao\",\"empresaLocalidade\":\"Luanda\",\"empresaSetor\":\"Comércio\",\"empresaTipo\":\"PRIVADA\",\"horario\":$HOR}" comprovativo "$TMP/doc.pdf" application/pdf
P_C=$(campo "d['id']"); json POST "/estagios-externos/pedidos/$P_C/aprovar" "$COORD" "{\"orientadorId\":$O_ID}"; ESTC=$(campo "d['pedido']['estagioId']")
pedido PATCH "/estagios/$ESTC/confirmar-horario" "$ORI"
sql "update estagio set estado = 'EM_CURSO', data_inicio = current_date - 10, inicio_efetivo = current_date - 10 where id = $ESTC"
RC=$(submetido "$ESTC" 2)

# ---------- 1. painel do supervisor ----------
pedido GET /estagios/acompanhamento "$SUP"
passo "o painel do supervisor mostra os seus 2 estágios com 3 por validar" 200 \
  "sorted(x['estagioId'] for x in d) == sorted([$ESTA, $ESTB]) and sum(x['registosPorValidar'] for x in d) == 3 and all(x['fichaSubmetida'] is False and x['prazoFicha'] for x in d)"
pedido GET /estagios/acompanhamento "$EA"; passo "o estudante não abre o painel" 403

# ---------- 2. fila "Por validar" ----------
pedido GET /registos/por-validar "$SUP"
passo "a fila do supervisor tem os 3 registos, do mais antigo para o mais recente" 200 \
  "[x['registoId'] for x in d][0] == $RB2 and len(d) == 3 and {x['estagioId'] for x in d} == {$ESTA, $ESTB}"
pedido GET /registos/por-validar "$ORI"; passo "a fila do orientador só tem o externo" 200 "[x['registoId'] for x in d] == [$RC]"
pedido GET /registos/por-validar "$EA"; passo "o estudante não abre a fila" 403
json POST /registos/validar-lote "$SUP" "{\"registoIds\":[$RA,$RB1]}"
passo "validar de uma vez registos de dois estágios" 200 "len(d) == 2 and all(x['estado'] == 'VALIDADO' for x in d)"
json POST /registos/validar-lote "$SUP" "{\"registoIds\":[$RA,$RB2]}"
passo "lote com um já validado não valida nenhum" 422 "d['mensagem'] == 'Alguns registos não podem ser validados: $RA.'"
pedido GET /registos/por-validar "$SUP"; passo "o que ficou por validar continua na fila" 200 "[x['registoId'] for x in d] == [$RB2]"
json POST /registos/validar-lote "$SUP" "{\"registoIds\":[$RC]}"; passo "o supervisor não valida o externo do orientador" 422
AT=$(sql "insert into atividade (estagio_id, ordem, titulo, prazo, estado, lembrete_enviado, criada_em)
          values ($ESTA, 1, 'Ecrã de login', current_date + 3, 'SUBMETIDA', false, now()) returning id")
sql "insert into atividade_submissao (atividade_id, numero, descricao, submetida_em)
     values ($AT, 1, 'Fiz o formulário de login com validação.', now())" >/dev/null
pedido GET /atividades/por-validar "$SUP"; passo "a fila de atividades do supervisor" 200 "[x['atividadeId'] for x in d] == [$AT]"
pedido GET /atividades/por-validar "$ORI"; passo "a fila de atividades do orientador não tem estágios normais" 200 "d == []"
json POST "/atividades/$AT/rejeitar" "$SUP" '{"comentario":"Falta a ligação à API."}'
passo "supervisor rejeita com comentário" 200 "d['atividade']['estado'] == 'REJEITADA'"

# ---------- 3. ações para vários ----------
json POST /tarefas/lote "$SUP" "{\"estagioIds\":[$ESTA,$ESTB],\"titulo\":\"Relatório semanal\",\"dataPrevista\":\"$(DIA +3)\"}"
passo "já não há tarefas para vários (o plano é da empresa)" 404
sql "update estagio set data_fim = current_date + 3 where id = $ESTB"
json POST /dias-especiais/lote "$SUP" "{\"estagioIds\":[$ESTA,$ESTB],\"data\":\"$(DIA +10)\",\"tipo\":\"FERIADO_DISPENSA\",\"nota\":\"Feriado municipal\"}"
passo "dia especial fora do período de um deles: nada é criado e diz quem" 422 "d['mensagem'] == 'Estudante INF702: A data está fora do período do estágio.'"
pedido GET "/estagios/$ESTA/dias-especiais" "$SUP"; passo "o outro estágio também ficou sem o dia" 200 "d == []"
json POST /dias-especiais/lote "$SUP" "{\"estagioIds\":[$ESTA],\"data\":\"$(DIA +10)\",\"tipo\":\"FERIADO_DISPENSA\"}"
passo "dia especial para um, dentro do período" 201 "len(d) == 1"

# ---------- 4. painel da empresa ----------
json POST "/vagas/$V/candidaturas" "$ED" '{}'; CD=$(campo "d['id']")
json PUT "/candidaturas/$CD/entrevista" "$EMP" "{\"dataHora\":\"$AMANHA_ISO\",\"formato\":\"PRESENCIAL\",\"local\":\"Sede\"}"
json POST "/candidaturas/$CD/aprovar" "$EMP" '{}'; pedido POST "/candidaturas/$CD/confirmar" "$ED"
pedido GET /estagios/meu "$ED"; ESTD=$(campo "d['id']")
pedido GET /estagios/acompanhamento "$EMP"
passo "a empresa vê os seus estágios, sem o externo, com o supervisor" 200 \
  "sorted(x['estagioId'] for x in d) == sorted([$ESTA, $ESTB, $ESTD]) and all(x['supervisor']['nome'] == 'Supervisor' for x in d if x['estagioId'] != $ESTD)"
passo "o estágio novo diz o que falta preparar" 200 \
  "'Falta o supervisor.' in [x for x in d if x['estagioId'] == $ESTD][0]['pendencias'] and all(x['pendencias'] == [] for x in d if x['estagioId'] != $ESTD)"
json POST "/estagios/$ESTA/pedidos-interrupcao" "$EMP" '{"motivo":"O estagiário deixou de comparecer."}'
passo "a empresa pede a interrupção" 201
pedido GET /estagios/acompanhamento "$EMP"
passo "o pedido aparece no painel da empresa" 200 \
  "[x for x in d if x['estagioId'] == $ESTA][0]['interrupcaoPedidaEm'] is not None and [x for x in d if x['estagioId'] == $ESTB][0]['interrupcaoPedidaEm'] is None"

# ---------- resultado ----------
echo
if [ $FALHAS = 0 ]; then echo "TODOS OS PASSOS OK"; exit 0
else echo "$FALHAS PASSO(S) FALHARAM"; grep -E "ERROR|Exception" "$LOG" | head -10; exit 1; fi

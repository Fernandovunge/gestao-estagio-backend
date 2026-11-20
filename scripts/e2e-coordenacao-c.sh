#!/usr/bin/env bash
# Percurso da coordenação (Fase 3, entrega C): estágios sem orientador, atribuir em lote,
# carga dos orientadores, fila dos pedidos de interrupção e o contador do painel.
# Base e porta próprias; tudo é apagado no fim.
set -uo pipefail
cd "$(dirname "$0")/.."

getv() { grep -E "^$1=" .env | head -1 | cut -d= -f2-; }
export PGPASSWORD="$(getv DB_PASSWORD)"
DB_H=$(getv DB_HOST); DB_P=$(getv DB_PORT); DB_U=$(getv DB_USER)
BASE=gestao_estagios_e2e_coordc
PORTA=8096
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
json POST /vagas "$EMP" "{\"titulo\":\"Backend Java\",\"descricao\":\"Estágio\",\"areaFormacao\":\"Informática\",\"modalidade\":\"HIBRIDO\",\"numeroVagas\":4,\"dataLimiteCandidatura\":\"$(DIA +20)\"}"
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
ESTA=$(estagio_normal "$EA"); ESTB=$(estagio_normal "$EB"); ESTC=$(estagio_normal "$EC"); ESTD=$(estagio_normal "$ED")
json POST /orientadores "$COORD" '{"nomeCompleto":"Segunda Orientadora","email":"ori2@insutec.ao","departamento":"Redes"}'; O2_ID=$(campo "d['id']")
# A, B e C ficam sem orientador; D fica com o primeiro orientador.
sql "update estagio set orientador_id = null where id in ($ESTA, $ESTB, $ESTC)"

# ---------- 1. sem orientador ----------
pedido GET "/estagios?semOrientador=true" "$COORD"
passo "três estágios sem orientador" 200 "sorted(x['id'] for x in d['content']) == sorted([$ESTA, $ESTB, $ESTC])"
pedido GET "/estagios?termo=inf702" "$COORD"; passo "pesquisa pelo número" 200 "[x['id'] for x in d['content']] == [$ESTB]"
pedido GET /painel/coordenacao "$COORD"; passo "o painel conta os sem orientador" 200 "d['pendentes']['estagiosSemOrientador'] == 3 and d['pendentes']['pedidosInterrupcao'] == 0"

# ---------- 2. atribuir em lote ----------
json PATCH /estagios/orientador-lote "$COORD" "{\"estagioIds\":[$ESTB,$ESTA],\"orientadorId\":$O2_ID}"
passo "o mesmo orientador para dois estágios" 200 "len(d) == 2 and all(x['orientador']['id'] == $O2_ID for x in d)"
sql "update estagio set estado = 'INTERROMPIDO' where id = $ESTD"
json PATCH /estagios/orientador-lote "$COORD" "{\"estagioIds\":[$ESTC,$ESTD],\"orientadorId\":$O2_ID}"
passo "lote com um interrompido: nada muda e diz quem" 422 "d['mensagem'].startswith('Estudante INF704:')"
pedido GET "/estagios?semOrientador=true" "$COORD"; passo "o outro continua sem orientador" 200 "[x['id'] for x in d['content']] == [$ESTC]"
json PATCH /estagios/orientador-lote "$COORD" "{\"estagioIds\":[$ESTA,$ESTC],\"orientadorId\":$O_ID}"
passo "o lote não substitui um orientador já atribuído" 422 "d['mensagem'] == 'Estudante INF701: Já tem orientador (Segunda Orientadora).'"
sql "update estagio set estado = 'EM_CURSO' where id = $ESTD"
pedido GET "/orientadores?termo=ori2" "$COORD"; passo "a carga do orientador" 200 "d['content'][0]['estagiosAtivos'] == 2"
pedido GET "/estagios?orientadorId=$O2_ID" "$COORD"; passo "os estágios de um orientador" 200 "sorted(x['id'] for x in d['content']) == sorted([$ESTA, $ESTB])"

# ---------- 3. pedidos de interrupção ----------
json POST "/estagios/$ESTD/pedidos-interrupcao" "$EMP" '{"motivo":"O estagiário deixou de comparecer sem justificação."}'; passo "a empresa pede a interrupção" 201
P=$(campo "d['id']")
pedido GET "/pedidos-interrupcao?estado=ABERTO" "$COORD"
passo "a fila da coordenação" 200 "[x['id'] for x in d] == [$P] and d[0]['origem'] == 'EMPRESA' and d[0]['numeroEstudante'] == 'INF704'"
pedido GET "/estagios?interrupcaoPedida=true" "$COORD"; passo "filtro com pedido aberto" 200 "[x['id'] for x in d['content']] == [$ESTD]"
pedido GET /painel/coordenacao "$COORD"; passo "o painel conta o pedido" 200 "d['pendentes']['pedidosInterrupcao'] == 1"
json POST "/pedidos-interrupcao/$P/recusar" "$COORD" '{"resposta":"Fale primeiro com o estudante."}'; passo "recusar" 200
pedido GET "/pedidos-interrupcao?estado=ABERTO" "$COORD"; passo "a fila fica vazia" 200 "d == []"
pedido GET "/pedidos-interrupcao" "$EA"; passo "o estudante não abre a fila" 403
json PATCH /estagios/orientador-lote "$EA" "{\"estagioIds\":[$ESTC],\"orientadorId\":$O2_ID}"; passo "o estudante não atribui" 403

# ---------- resultado ----------
echo
if [ $FALHAS = 0 ]; then echo "TODOS OS PASSOS OK"; exit 0
else echo "$FALHAS PASSO(S) FALHARAM"; grep -E "ERROR|Exception" "$LOG" | head -10; exit 1; fi

#!/usr/bin/env bash
# Percurso da Fase 5B (avaliação: ficha da empresa, relatório, classificação, fecho, reabertura).
# Cria a base gestao_estagios_e2e_f5b, arranca a aplicação na porta 8099,
# corre o percurso e apaga tudo no fim (também em caso de erro).
# Uso: bash scripts/e2e-fase5b.sh
set -uo pipefail
cd "$(dirname "$0")/.."

getv() { grep -E "^$1=" .env | head -1 | cut -d= -f2-; }
export PGPASSWORD="$(getv DB_PASSWORD)"
DB_H=$(getv DB_HOST); DB_P=$(getv DB_PORT); DB_U=$(getv DB_USER)
BASE=gestao_estagios_e2e_f5b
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

# ---------- 1. dois estágios preparados e iniciados ----------
HORARIO='"horaEntrada":"08:00","horaSaida":"17:00","pausaMinutos":60,"modalidade":"REMOTO"'
preparar() {  # preparar TOKEN_ESTUDANTE -> imprime id do estágio
  pedido GET /estagios/meu "$1"; local id; id=$(campo "d['id']")
  json PUT "/estagios/$id/preparacao" "$EX" "{\"supervisorId\":$S_ID,\"dataInicio\":\"$T\",\"dataFim\":\"$(DIA +60)\",\"diasTrabalho\":$TODOS_DIAS,$HORARIO}" >/dev/null
  json PATCH "/estagios/$id/orientador" "$COORD" "{\"orientadorId\":$O_ID}" >/dev/null
  json PUT "/estagios/$id/atividades" "$EX" "{\"atividades\":[{\"titulo\":\"Ecrã de login\",\"prazo\":\"$(DIA +5)\"}]}" >/dev/null
  echo "$id"
}
pedido POST "/candidaturas/$CA/confirmar" "$EA"; pedido POST "/candidaturas/$CB/confirmar" "$EB"
ESTA=$(preparar "$EA"); ESTB=$(preparar "$EB")
pedido GET "/documentos/pendentes?size=50" "$COORD"
LISTA=$(python3 -c "import json; d=json.load(open('$R')); print(json.dumps([{'id': x['id'], 'ficheiroId': x['ficheiroId']} for x in d['content']]))")
json POST /documentos/validar "$COORD" "{\"documentos\":$LISTA}"
sleep 7
pedido GET "/estagios/$ESTA/avaliacao" "$EA"; passo "a avaliação nasce com o início do estágio" 200 "d['estado'] == 'EM_CURSO'"
json PUT "/estagios/$ESTA/avaliacao/ficha" "$SUP" '{"criterios":{"DESEMPENHO":4}}'
passo "ficha antes do fim do estágio dá 422" 422 "d['mensagem'] == 'A avaliação só começa quando o estágio terminar.'"

# ---------- 2. 10 dias validados (80 h) e conclusão ----------
sql "update estagio set inicio_efetivo = current_date - 12, data_inicio = current_date - 12 where id = $ESTA"
sql "insert into registo_diario (estagio_id, data, atividades, horas, estado, no_prazo, submetido_em, validado_em)
     select $ESTA, d::date, 'Trabalho do dia no projeto.', 8, 'VALIDADO', true, now(), now()
     from generate_series(current_date - 12, current_date - 3, interval '1 day') d"
sql "update estagio set data_fim = current_date - 1 where id = $ESTA"
sql "update estagio set inicio_efetivo = current_date - 40, data_inicio = current_date - 40, data_fim = current_date - 20 where id = $ESTB"
sleep 7
pedido GET "/estagios/$ESTA" "$EA"; passo "a tarefa automática conclui o estágio" 200 "d['estado'] == 'CONCLUIDO'"

# ---------- 3. ficha oficial da empresa ----------
pedido GET "/estagios/$ESTA/avaliacao/ficha" "$SUP"
passo "ficha traz a sugestão de assiduidade e a prova" 200 \
  "d['sugestaoAssiduidade'] == 5 and d['prova']['diasPresentes'] == 10 and float(d['horasTotal']) == 80"
pedido GET "/estagios/$ESTA/avaliacao/ficha" "$EA"; passo "o estudante ainda não vê a ficha" 404
SETE='"DESEMPENHO":4,"RIGOR_INICIATIVA":4,"DOMINIO_TECNICO":4,"TRABALHO_EQUIPA":5,"ASSIDUIDADE":5,"PONTUALIDADE":4,"RELACOES_HUMANAS":3'
json PUT "/estagios/$ESTA/avaliacao/ficha" "$SUP" "{\"criterios\":{$SETE},\"comentario\":\"Bom estagiário.\",\"dadosEmpresa\":{\"tipo\":\"PRIVADA\",\"setorAtividade\":\"Tecnologia\",\"localidade\":\"Luanda\"}}"
passo "supervisor guarda 7 critérios" 200
pedido POST "/estagios/$ESTA/avaliacao/ficha/submeter" "$SUP"
passo "submeter sem os 8 critérios dá 422" 422 "d['mensagem'] == 'Faltam critérios na ficha: RESPONSABILIDADE.'"
json PUT "/estagios/$ESTA/avaliacao/ficha" "$SUP" '{"criterios":{"RESPONSABILIDADE":4}}'
pedido POST "/estagios/$ESTA/avaliacao/ficha/submeter" "$SUP"
passo "ficha submetida com o resultado" 200 "float(d['resultado']) == 4.1 and d['tipo'] == 'PRIVADA'"
pedido GET "/estagios/$ESTA/avaliacao/ficha" "$EA"; passo "o estudante passa a ver a ficha" 200

# ---------- 4. relatório final ----------
pedido POST "/estagios/$ESTA/avaliacao/relatorio-final" "$EA" -F "ficheiro=@$TMP/doc.pdf;type=application/pdf"
passo "estudante entrega o relatório" 201 "d['tipo'] == 'FINAL' and d['noPrazo']"
pedido GET "/estagios/$ESTA/avaliacao/relatorio-final/ficheiro" "$SUP"; passo "o supervisor não descarrega o relatório" 404
pedido GET "/estagios/$ESTA/avaliacao/relatorio-final/ficheiro" "$ORI"; passo "o orientador descarrega o relatório" 200

# ---------- 5. classificação e fecho ----------
PARECER='"parecer":"Estágio bem conduzido; relatório claro e bem fundamentado."'
json PUT "/estagios/$ESTA/avaliacao/classificacao" "$ORI" "{\"criterios\":{\"A\":14,\"B\":14,\"C\":14,\"D\":13.5,\"E\":15,\"F\":14},$PARECER}"
passo "orientador classifica A–F" 200
pedido POST "/estagios/$ESTA/avaliacao/fechar" "$ORI"; passo "fechar sem G dá 422" 422 "d['mensagem'] == 'Faltam critérios por classificar: G.'"
json PUT "/estagios/$ESTA/avaliacao/classificacao" "$ORI" '{"criterios":{"G":12}}'
pedido POST "/estagios/$ESTA/avaliacao/fechar" "$ORI"
passo "fecha com nota e APROVADO" 200 "d['estado'] == 'FECHADA' and d['resultado'] == 'APROVADO' and float(d['h']) == 16.4"
NOTA1=$(campo "d['notaFinal']")
pedido GET "/estagios/$ESTA/avaliacao" "$EA"; passo "o estudante vê a nota depois do fecho" 200 "d['notaFinal'] is not None and d['parecer'] is not None"
pedido GET "/estagios/$ESTA/avaliacao" "$SUP"; passo "o supervisor nunca vê a nota" 200 "d['notaFinal'] is None and d['relatorioFinal'] is None"
pedido POST "/estagios/$ESTA/avaliacao/relatorio-final" "$EA" -F "ficheiro=@$TMP/doc.pdf;type=application/pdf"
passo "relatório não se substitui depois do fecho" 422

# ---------- 6. reabertura ----------
json POST "/estagios/$ESTA/avaliacao/reabrir" "$COORD" '{"motivo":"Erro na nota do critério A."}'
passo "coordenação reabre" 200 "d['estado'] == 'REABERTA'"
json PUT "/estagios/$ESTA/avaliacao/classificacao" "$ORI" '{"criterios":{"A":18}}'
pedido POST "/estagios/$ESTA/avaliacao/fechar" "$ORI"
passo "fecha de novo com a nota recalculada" 200 "d['estado'] == 'FECHADA' and d['notaFinal'] != $NOTA1 and [h['evento'] for h in d['historico'] if h['evento'] in ('FECHADA','REABERTA')] == ['FECHADA','REABERTA','FECHADA']"

# ---------- 7. sem relatório ----------
pedido POST "/estagios/$ESTB/avaliacao/fechar" "$ORI"; passo "sem ficha nem opções dá 422" 422 "d['mensagem'] == 'A ficha da empresa ainda não foi submetida.'"
json POST "/estagios/$ESTB/avaliacao/fechar" "$ORI" '{"semFicha":true,"semRelatorio":true}'
passo "depois dos prazos, sem relatório: REPROVADO" 200 "d['resultado'] == 'REPROVADO' and d['motivoResultado'] == 'Relatório não entregue.' and d['semFicha']"

# ---------- 8. lista ----------
pedido GET /avaliacoes "$ORI"; passo "o orientador lista as suas 2 avaliações" 200 "d['totalElements'] == 2"
pedido GET /avaliacoes "$EA"; passo "o estudante não usa a lista" 403

# ---------- resultado ----------
echo
if [ $FALHAS = 0 ]; then echo "TODOS OS PASSOS OK"; exit 0
else echo "$FALHAS PASSO(S) FALHARAM"; tail -40 "$LOG" | grep -E "ERROR|Exception" | head -10; exit 1; fi

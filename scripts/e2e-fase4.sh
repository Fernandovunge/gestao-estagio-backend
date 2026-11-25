#!/usr/bin/env bash
# Percurso completo da Fase 4 (estágio e acompanhamento) contra uma base temporária.
# Cria a base gestao_estagios_e2e_f4, arranca a aplicação na porta 8099,
# corre o percurso e apaga tudo no fim (também em caso de erro).
# Uso: bash scripts/e2e-fase4.sh
set -uo pipefail
cd "$(dirname "$0")/.."

getv() { grep -E "^$1=" .env | head -1 | cut -d= -f2-; }
export PGPASSWORD="$(getv DB_PASSWORD)"
DB_H=$(getv DB_HOST); DB_P=$(getv DB_PORT); DB_U=$(getv DB_USER)
BASE=gestao_estagios_e2e_f4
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

# ---------- 1. a confirmação cria o estágio ----------
pedido GET /estagios/meu "$EA"; passo "antes de confirmar não há estágio" 404 "d['mensagem'] == 'Ainda não tem um estágio.'"
pedido POST "/candidaturas/$CA/confirmar" "$EA"; passo "estudante confirma a oferta" 200
pedido GET /estagios/meu "$EA"
passo "estágio em preparação com 7 pendências" 200 \
  "d['estado'] == 'EM_PREPARACAO' and len(d['pendencias']) == 7 and d['pendencias'][5] == 'Falta o plano de atividades.' and d['pendencias'][6].startswith('Documentos por validar')"
ESTA=$(campo "d['id']")
pedido GET "/estagios/$ESTA/historico" "$EA"; passo "histórico começa em CRIADO" 200 "d[0]['evento'] == 'CRIADO'"

# ---------- 2. preparação ----------
# Fase 5: o horário substitui as horas semanais; REMOTO dispensa o local.
HORARIO='"horaEntrada":"08:00","horaSaida":"17:00","pausaMinutos":60,"modalidade":"REMOTO"'
PREP="{\"supervisorId\":$S_ID,\"dataInicio\":\"$T\",\"dataFim\":\"$(DIA +60)\",\"diasTrabalho\":$TODOS_DIAS,$HORARIO}"
json PUT "/estagios/$ESTA/preparacao" "$EY" "$PREP"; passo "outra empresa não prepara (404)" 404
json PUT "/estagios/$ESTA/preparacao" "$EX" "{\"supervisorId\":$S_ID,\"dataInicio\":\"$T\",\"dataFim\":\"$(DIA +500)\",\"diasTrabalho\":$TODOS_DIAS,$HORARIO}"
passo "mais de 12 meses dá 422" 422 "d['mensagem'] == 'O estágio não pode durar mais de 12 meses.'"
json PUT "/estagios/$ESTA/preparacao" "$EX" "$PREP"; passo "empresa prepara" 200 "d['supervisor']['id'] == $S_ID and len(d['diasTrabalho']) == 7"
json PATCH "/estagios/$ESTA/orientador" "$COORD" "{\"orientadorId\":$O_ID}"; passo "coordenação atribui o orientador" 200 "d['orientador']['id'] == $O_ID"
json PUT "/estagios/$ESTA/atividades" "$EX" "{\"atividades\":[{\"titulo\":\"Ecrã de login\",\"descricao\":\"Formulário e validação.\",\"prazo\":\"$(DIA +5)\"}]}"
passo "empresa define o plano de atividades" 200 "len(d) == 1 and d[0]['estado'] == 'POR_SUBMETER'"; A1=$(campo "d[0]['id']")
sleep 7
pedido GET "/estagios/$ESTA" "$SUP"
passo "sem documentos validados continua em preparação" 200 \
  "d['estado'] == 'EM_PREPARACAO' and len(d['pendencias']) == 1 and d['pendencias'][0].startswith('Documentos por validar')"

# ---------- 3. início automático ----------
pedido GET "/documentos/pendentes?size=50" "$COORD"
LISTA=$(python3 -c "import json; d=json.load(open('$R')); print(json.dumps([{'id': x['id'], 'ficheiroId': x['ficheiroId']} for x in d['content']]))")
json POST /documentos/validar "$COORD" "{\"documentos\":$LISTA}"; passo "coordenação valida os documentos" 200
sleep 7
pedido GET /estagios/meu "$EA"; passo "a tarefa automática inicia o estágio" 200 "d['estado'] == 'EM_CURSO' and d['inicioEfetivo'] == '$T'"

# O estágio "começou" há 14 dias, para haver dias passados para registar.
sql "update estagio set inicio_efetivo = inicio_efetivo - 14, data_inicio = data_inicio - 14 where id = $ESTA"

# ---------- 4. registos ----------
pedido GET "/estagios/$ESTA/tarefas" "$SUP"; passo "as tarefas deram lugar ao plano de atividades" 404
registo "$ESTA" "$EA" "$(DIA -3)"; passo "regista dia -3" 201 "'tarefas' not in d"; R3=$(campo "d['id']")
registo "$ESTA" "$EA" "$(DIA -2)"; passo "regista dia -2" 201; R2=$(campo "d['id']")
registo "$ESTA" "$EA" "$(DIA -2)"; passo "a mesma data dá 409" 409 "d['mensagem'] == 'Já existe um registo para este dia.'"
registo "$ESTA" "$EA" "$(DIA -5)"; passo "fora do prazo dá 422" 422 "d['mensagem'] == 'O prazo para registar este dia terminou.'"
registo "$ESTA" "$EA" "$(DIA +1)"; passo "dia futuro dá 422" 422 "d['mensagem'] == 'Não é possível registar dias futuros.'"

pedido POST "/registos/$R2/validar" "$SUP2"; passo "outro supervisor recebe 404" 404
json POST "/registos/$R3/devolver" "$SUP" '{"comentario":"Descreva melhor o que fez."}'
passo "supervisor devolve" 200 "d['estado'] == 'DEVOLVIDO' and d['prazoCorrecao'] is not None"
json PUT "/registos/$R3" "$EA" "{\"data\":\"$(DIA -3)\",\"atividades\":\"Implementei o ecrã de login com validação.\",\"horas\":8}"
passo "estudante corrige e volta a submetido" 200 "d['estado'] == 'SUBMETIDO'"
json POST "/estagios/$ESTA/registos/validar-lote" "$SUP" "{\"ids\":[$R3,$R2,999999]}"
passo "lote com um id inválido não valida nenhum" 422 "d['mensagem'] == 'Alguns registos não podem ser validados: 999999.'"
json POST "/estagios/$ESTA/registos/validar-lote" "$SUP" "{\"ids\":[$R3,$R2]}"
passo "supervisor valida 2 em lote" 200 "len(d) == 2 and all(r['estado'] == 'VALIDADO' for r in d)"
json PUT "/registos/$R2" "$EA" "{\"data\":\"$(DIA -2)\",\"atividades\":\"Outra descrição qualquer.\",\"horas\":8}"
passo "validado não se edita" 422 "d['mensagem'] == 'Um registo validado não pode ser alterado.'"

# ---------- 5. dia especial ----------
json POST "/estagios/$ESTA/dias-especiais" "$SUP" "{\"data\":\"$T\",\"tipo\":\"FERIADO_DISPENSA\",\"nota\":\"Feriado\"}"
passo "supervisor marca hoje como feriado" 201
pedido POST "/estagios/$ESTA/presenca/entrada" "$EA"; passo "marcar entrada no feriado dá 422" 422 "d['mensagem'] == 'Hoje está marcado como dia especial.'"
json POST "/estagios/$ESTA/dias-especiais" "$SUP" "{\"data\":\"$(DIA -2)\",\"tipo\":\"FALTA_JUSTIFICADA\"}"
passo "dia com registo não se marca" 422 "d['mensagem'] == 'Este dia já tem um registo.'"

# ---------- 6. plano de atividades ----------
pedido POST "/atividades/$A1/submeter" "$EA" -F "descricao=Fiz o formulário de login com validação dos campos."
passo "estudante submete a atividade" 200 "d['atividade']['estado'] == 'SUBMETIDA'"
pedido POST "/atividades/$A1/submeter" "$EA" -F "descricao=Quero mudar a entrega que já submeti antes."
passo "a entrega não se altera" 422 "d['mensagem'] == 'Esta atividade não está à espera de entrega.'"
json POST "/atividades/$A1/validar" "$SUP" '{}'; passo "supervisor valida" 200 "d['atividade']['estado'] == 'VALIDADA'"

# ---------- 7. observações ----------
json POST "/estagios/$ESTA/observacoes" "$ORI" "{\"texto\":\"Bom registo, continue assim.\",\"registoId\":$R3}"
passo "orientador observa um registo" 201 "d['registoId'] == $R3"
pedido GET "/estagios/$ESTA/observacoes" "$EA"; passo "estudante lê a observação" 200 "len(d) == 1"
json POST "/estagios/$ESTA/observacoes" "$SUP" '{"texto":"Não sou orientador."}'; passo "supervisor não escreve observações" 403

# ---------- 8. resumo ----------
pedido GET "/estagios/$ESTA/resumo" "$COORD"
passo "resumo com as contas certas" 200 \
  "d['diasPrevistos'] == 14 and d['diasComRegisto'] == 2 and d['diasEmFalta'] == 11 and float(d['horasValidadas']) == 16 and d['atividades']['validadas'] == 1 and d['observacoes'] == 1"

# ---------- 9. pedido de interrupção ----------
json POST "/estagios/$ESTA/pedidos-interrupcao" "$EA" '{"motivo":"Problemas de transporte diário."}'
passo "estudante pede interrupção" 201 "d['estado'] == 'ABERTO'"; P1=$(campo "d['id']")
json POST "/estagios/$ESTA/pedidos-interrupcao" "$EX" '{"motivo":"Também queremos interromper."}'
passo "segundo pedido aberto dá 409" 409
json POST "/pedidos-interrupcao/$P1/recusar" "$COORD" '{"resposta":"Falta pouco para terminar."}'
passo "coordenação recusa" 200 "d['estado'] == 'RECUSADO'"
pedido GET "/estagios/$ESTA" "$EA"; passo "estágio continua em curso" 200 "d['estado'] == 'EM_CURSO' and not d['pedidoInterrupcaoAberto']"

# ---------- 10. conclusão automática ----------
sql "update estagio set data_fim = current_date - 1 where id = $ESTA"
sleep 7
pedido GET "/estagios/$ESTA" "$EA"; passo "a tarefa automática conclui o estágio" 200 "d['estado'] == 'CONCLUIDO'"
registo "$ESTA" "$EA" "$(DIA -1)"; passo "último dia ainda se regista depois de concluir" 201
registo "$ESTA" "$EA" "$T"; passo "depois do fim dá 422" 422 "d['mensagem'] == 'A data está fora do período do estágio.'"
json PUT "/estagios/$ESTA/atividades" "$EX" "{\"atividades\":[]}"; passo "estágio concluído não muda o plano" 422 "d['mensagem'] == 'O estágio já terminou.'"

# ---------- 11. interrupção liberta novas candidaturas ----------
pedido POST "/candidaturas/$CB/confirmar" "$EB"; passo "estudante B confirma o 2.º lugar" 200
pedido GET /estagios/meu "$EB"; ESTB=$(campo "d['id']")
json POST "/estagios/$ESTB/interromper" "$COORD" '{"motivo":"Desistência por motivos de saúde."}'
passo "coordenação interrompe o estágio de B" 200 "d['estado'] == 'INTERROMPIDO'"
json POST "/vagas/$V2/candidaturas" "$EB" '{}'; passo "B volta a poder candidatar-se" 201; CB2=$(campo "d['id']")
json POST "/vagas/$V2/candidaturas" "$EA" '{}'
passo "A, com estágio, não se candidata" 422 "d['mensagem'] == 'Já confirmou um estágio e não pode candidatar-se a outras vagas.'"

# ---------- 12. quem vê o quê ----------
pedido GET /estagios "$EA"; passo "estudante vê só o seu" 200 "d['totalElements'] == 1"
pedido GET /estagios "$EY"; passo "outra empresa não vê nenhum" 200 "d['totalElements'] == 0"
pedido GET /estagios "$EX"; passo "empresa vê os seus 2" 200 "d['totalElements'] == 2"
pedido GET /estagios "$ADMIN"; passo "admin vê todos" 200 "d['totalElements'] == 2"
pedido GET "/estagios/$ESTA" "$SUP2"; passo "supervisor que não é o do estágio recebe 404" 404
pedido GET "/estagios?estado=INTERROMPIDO" "$COORD"; passo "coordenação filtra por estado" 200 "d['totalElements'] == 1"

# ---------- 13. depois da interrupção, B aceita outra oferta (V28) ----------
pedido GET /candidaturas/minhas "$EB"
passo "a candidatura antiga diz que o estágio foi interrompido" 200 \
  "[(c['estado'], c['estagioInterrompido'], c['motivoInterrupcao']) for c in d['content'] if c['id'] == $CB] == [('CONFIRMADA', True, 'Desistência por motivos de saúde.')]"
json PUT "/candidaturas/$CB2/entrevista" "$EY" "{\"dataHora\":\"$AMANHA_ISO\",\"formato\":\"PRESENCIAL\",\"local\":\"Sede\"}"
json POST "/candidaturas/$CB2/aprovar" "$EY" '{}'
pedido POST "/candidaturas/$CB2/confirmar" "$EB"; passo "B confirma a nova oferta" 200 "d['estado'] == 'CONFIRMADA' and d['estagioInterrompido'] is False"
pedido GET /estagios/meu "$EB"; passo "B tem um estágio novo" 200 "d['id'] != $ESTB and d['estado'] != 'INTERROMPIDO'"

# ---------- resultado ----------
echo
if [ $FALHAS = 0 ]; then echo "TODOS OS PASSOS OK"; exit 0
else echo "$FALHAS PASSO(S) FALHARAM"; tail -40 "$LOG" | grep -E "ERROR|Exception" | head -10; exit 1; fi

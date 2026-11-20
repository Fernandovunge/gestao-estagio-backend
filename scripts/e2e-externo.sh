#!/usr/bin/env bash
# Percurso dos documentos de apoio e do estágio externo (spec 2026-11-01).
# Cria a base gestao_estagios_e2e_externo, arranca a aplicação na porta 8094,
# corre o percurso e apaga tudo no fim (também em caso de erro).
# Uso: bash scripts/e2e-externo.sh
set -uo pipefail
cd "$(dirname "$0")/.."

getv() { grep -E "^$1=" .env | head -1 | cut -d= -f2-; }
export PGPASSWORD="$(getv DB_PASSWORD)"
DB_H=$(getv DB_HOST); DB_P=$(getv DB_PORT); DB_U=$(getv DB_USER)
BASE=gestao_estagios_e2e_externo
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
  --app.seguranca.limite-ip-por-minuto=1000 \
  "--app.estagios.transicoes-cron=*/5 * * * * *" >"$LOG" 2>&1 &
PID=$!
for _ in $(seq 1 60); do
  grep -qE "Conta inicial de administrador criada|APPLICATION FAILED" "$LOG" && break; sleep 1
done
grep -q "Conta inicial de administrador criada" "$LOG" || { echo "A aplicação não arrancou"; tail -30 "$LOG"; exit 1; }

pdf "$TMP/doc.pdf"
python3 -c "
import zipfile
with zipfile.ZipFile('$TMP/modelo.docx', 'w') as z:
    z.writestr('[Content_Types].xml', '<x/>'); z.writestr('word/document.xml', '<w/>')"
SENHA="SenhaForte#2026"
sql() { psql -q -At -h "$DB_H" -p "$DB_P" -U "$DB_U" -d "$BASE" -c "$1"; }
DIA() { TZ=Africa/Luanda date -d "$1 days" +%F; }
T=$(DIA 0)
TODOS_DIAS='["MONDAY","TUESDAY","WEDNESDAY","THURSDAY","FRIDAY","SATURDAY","SUNDAY"]'
multipart_json() {  # multipart_json METODO CAMINHO TOKEN JSON PARTE_FICHEIRO FICHEIRO TIPO
  printf '%s' "$4" > "$TMP/dados.json"
  pedido "$1" "$2" "$3" -F "dados=@$TMP/dados.json;type=application/json" -F "$5=@$6;type=$7"
}

# ---------- contas ----------
login "$(getv BOOTSTRAP_ADMIN_EMAIL)" "$BOOT_SENHA"
ADMIN=$(trocar_senha "$(campo "d['token']")" "$BOOT_SENHA" "$SENHA")
json POST /usuarios/instituicao "$ADMIN" '{"nomeCompleto":"Coordenação","email":"coord@insutec.ao"}'; TMPC=$(campo "d['senhaTemporaria']")
login coord@insutec.ao "$TMPC"; COORD=$(trocar_senha "$(campo "d['token']")" "$TMPC" "$SENHA")
json POST /tipos-documento "$COORD" '{"nome":"Declaração de frequência","obrigatorio":true,"visivelParaEmpresa":true,"origem":"INSTITUICAO"}'; T_FREQ=$(campo "d['id']")
json POST /orientadores "$COORD" '{"nomeCompleto":"Docente Orientador","email":"ori@insutec.ao","departamento":"Informática"}'
O_ID=$(campo "d['id']"); TMPO=$(campo "d['senhaTemporaria']")
login ori@insutec.ao "$TMPO"; ORI=$(trocar_senha "$(campo "d['token']")" "$TMPO" "$SENHA")
criar_estudante() {
  json POST /estudantes "$COORD" "{\"nomeCompleto\":\"Estudante $1\",\"email\":\"$2\",\"numeroEstudante\":\"$1\"}"
  local id tmp tok; id=$(campo "d['id']"); tmp=$(campo "d['senhaTemporaria']")
  login "$1" "$tmp"; tok=$(trocar_senha "$(campo "d['token']")" "$tmp" "$SENHA")
  echo "$id $tok"
}
read EA_ID EA < <(criar_estudante INF501 a@insutec.ao)
read EB_ID EB < <(criar_estudante INF502 b@insutec.ao)
pedido POST "/estudantes/me/documentos/$T_FREQ" "$EA" -F "ficheiro=@$TMP/doc.pdf;type=application/pdf"
json POST /empresas "" '{"nome":"Tech Angola","nif":"5417000501","emailContacto":"rh@tech.ao"}'; EMP_ID=$(campo "d['id']")
pedido POST "/empresas/$EMP_ID/aprovar" "$ADMIN"; TOKC=$(campo "d['linkAtivacao'].split('token=')[1]")
json POST /empresas/ativar-conta "" "{\"token\":\"$TOKC\",\"definirSenha\":\"$SENHA\"}"
login rh@tech.ao "$SENHA"; EMP=$(campo "d['token']")
json POST /empresas/me/supervisores "$EMP" '{"nomeCompleto":"Supervisor","email":"sup@tech.ao","cargo":"Engenheiro"}'
TMPS=$(campo "d['senhaTemporaria']"); login sup@tech.ao "$TMPS"; SUP=$(trocar_senha "$(campo "d['token']")" "$TMPS" "$SENHA")

# ---------- 1. documentos de apoio ----------
multipart_json POST /documentos-apoio "$COORD" '{"titulo":"Regulamento","paraEstudantes":true,"paraOrientadores":true}' ficheiro "$TMP/doc.pdf" application/pdf
passo "publica o regulamento (PDF) para estudantes e orientadores" 201 "d['tipoConteudo'] == 'application/pdf'"; D_REG=$(campo "d['id']")
multipart_json POST /documentos-apoio "$COORD" '{"titulo":"Ficha oficial","paraSupervisores":true}' ficheiro "$TMP/modelo.docx" application/vnd.openxmlformats-officedocument.wordprocessingml.document
passo "publica a ficha (Word) para supervisores" 201; D_FICHA=$(campo "d['id']")
multipart_json POST /documentos-apoio "$COORD" '{"titulo":"Sem destino"}' ficheiro "$TMP/doc.pdf" application/pdf
passo "sem destinatário dá 400" 400 "d['mensagem'] == 'Escolha pelo menos um destinatário.'"
multipart_json POST /documentos-apoio "$COORD" '{"titulo":"Falso","paraEstudantes":true}' ficheiro "$TMP/doc.pdf" application/vnd.openxmlformats-officedocument.wordprocessingml.document
passo "PDF disfarçado de Word é recusado" 422
pedido GET /documentos-apoio/para-mim "$EA"; passo "o estudante vê só o regulamento" 200 "[x['titulo'] for x in d] == ['Regulamento']"
pedido GET /documentos-apoio/para-mim "$ORI"; passo "o orientador vê o regulamento" 200 "[x['titulo'] for x in d] == ['Regulamento']"
pedido GET /documentos-apoio/para-mim "$SUP"; passo "o supervisor vê a ficha" 200 "[x['titulo'] for x in d] == ['Ficha oficial']"
pedido GET "/documentos-apoio/$D_FICHA/ficheiro" "$EA"; passo "o estudante não abre a ficha dos supervisores" 404
pedido GET "/documentos-apoio/$D_FICHA/ficheiro" "$SUP"; passo "o supervisor descarrega o Word" 200
pedido PATCH "/documentos-apoio/$D_REG/retirar" "$COORD"; passo "a coordenação retira o regulamento" 200 "not d['ativo']"
pedido GET /documentos-apoio/para-mim "$EA"; passo "retirado, deixa de aparecer" 200 "d == []"
pedido GET /documentos-apoio "$COORD"; passo "a coordenação continua a vê-lo" 200 "len(d) == 2"

# ---------- 2. pedido de estágio externo ----------
HOR="{\"dataInicio\":\"$T\",\"dataFim\":\"$(DIA +60)\",\"diasTrabalho\":$TODOS_DIAS,\"horaEntrada\":\"08:00\",\"horaSaida\":\"17:00\",\"pausaMinutos\":60,\"modalidade\":\"REMOTO\"}"
PEDIDO_A="{\"empresaNome\":\"Família & Filhos, Lda\",\"empresaNif\":\"5000 123 456\",\"empresaContacto\":\"rh@familia.ao\",\"empresaLocalidade\":\"Luanda\",\"empresaSetor\":\"Comércio\",\"empresaTipo\":\"PRIVADA\",\"horario\":$HOR}"
multipart_json POST /estagios-externos/pedidos "$EA" "$PEDIDO_A" comprovativo "$TMP/doc.pdf" application/pdf
passo "o estudante faz o pedido" 201 "d['estado'] == 'PENDENTE' and d['empresaNif'] == '5000123456'"; P_A=$(campo "d['id']")
multipart_json POST /estagios-externos/pedidos "$EA" "$PEDIDO_A" comprovativo "$TMP/doc.pdf" application/pdf
passo "segundo pedido pendente dá 422" 422 "d['mensagem'] == 'Já tem um pedido por decidir.'"
pedido GET /vagas "$EA"; passo "com pedido não vê as vagas" 422 "d['mensagem'] == 'Tem um estágio externo em curso ou por aprovar.'"
pedido GET /me "$EA"; passo "/api/me indica o estágio externo" 200 "d['estagioExterno']['estado'] == 'PENDENTE'"
PEDIDO_B="{\"empresaNome\":\"Tech Angola\",\"empresaNif\":\"5417000501\",\"empresaContacto\":\"923000000\",\"horario\":$HOR}"
multipart_json POST /estagios-externos/pedidos "$EB" "$PEDIDO_B" comprovativo "$TMP/doc.pdf" application/pdf; P_B=$(campo "d['id']")
pedido GET "/estagios-externos/pedidos?estado=PENDENTE" "$COORD"
passo "fila da coordenação com o aviso do NIF" 200 "d['totalElements'] == 2 and [x['avisoNif'] for x in d['content']] == [None, 'Esta empresa já está registada no sistema (Tech Angola).']"
pedido GET "/estagios-externos/pedidos/$P_A/comprovativo" "$COORD"; passo "a coordenação abre o comprovativo" 200
pedido GET "/estagios-externos/pedidos/$P_A/comprovativo" "$EB"; passo "outro estudante não abre o comprovativo" 403
json POST "/estagios-externos/pedidos/$P_B/rejeitar" "$COORD" '{"motivo":"A empresa é parceira: candidate-se à vaga."}'
passo "rejeitar com motivo" 200 "d['pedido']['estado'] == 'REJEITADO'"
pedido GET /vagas "$EB"; passo "rejeitado, volta a ver as vagas" 200
json POST "/estagios-externos/pedidos/$P_A/aprovar" "$COORD" "{\"orientadorId\":$O_ID}"
passo "aprovar cria o estágio externo" 200 "d['pedido']['estado'] == 'APROVADO' and d['pedido']['estagioId'] is not None"
EST=$(campo "d['pedido']['estagioId']")
pedido GET "/estagios/$EST" "$ORI"
passo "estágio externo sem vaga, à espera do horário confirmado" 200 "d['externo'] and d['vaga'] is None and 'Falta o orientador confirmar o horário.' in d['pendencias']"

# ---------- 3. o orientador no lugar da empresa ----------
json PATCH "/estagios/$EST/acompanhamento" "$ORI" '{"dias":["MONDAY"],"inicio":"16:00","fim":"17:30"}'
passo "acompanhamento que coincide com o horário dá 422" 422 "d['mensagem'] == 'O acompanhamento não pode coincidir com o horário na empresa.'"
json PATCH "/estagios/$EST/acompanhamento" "$ORI" '{"dias":["MONDAY","WEDNESDAY"],"inicio":"17:00","fim":"18:00"}'
passo "acompanhamento depois do horário" 200 "d['acompanhamento'] == 'MONDAY,WEDNESDAY 17:00-18:00'"
pedido PATCH "/estagios/$EST/confirmar-horario" "$ORI"; passo "o orientador confirma o horário" 200 "d['horarioConfirmadoEm'] is not None"
json PUT "/estagios/$EST/atividades" "$ORI" "{\"atividades\":[{\"titulo\":\"Relatório semanal\",\"prazo\":\"$(DIA +5)\"}]}"
passo "no externo é o orientador que define o plano" 200 "len(d) == 1"
pedido GET /estagios/acompanhamento "$ORI"; passo "o painel do orientador mostra o estágio externo" 200 "[x['estagioId'] for x in d] == [$EST] and d[0]['externo'] and not d[0]['horarioPorConfirmar']"
pedido GET /estagios/acompanhamento "$EA"; passo "o estudante não abre o painel do orientador" 403
sleep 7
pedido GET "/estagios/$EST" "$EA"; passo "o estágio externo arranca sozinho" 200 "d['estado'] == 'EM_CURSO'"
# Hoje marca-se com "Cheguei"/"Saí"; regista-se o dia anterior (o início recua dois dias).
sql "update estagio set inicio_efetivo = current_date - 2, data_inicio = current_date - 2 where id = $EST"
json POST "/estagios/$EST/registos" "$EA" "{\"data\":\"$(DIA -1)\",\"atividades\":\"Atendimento ao cliente.\",\"horas\":8}"
passo "o estudante regista o dia" 201; R1=$(campo "d['id']")
pedido POST "/registos/$R1/validar" "$SUP"; passo "um supervisor de fora não valida" 404
pedido POST "/registos/$R1/validar" "$ORI"; passo "o orientador valida o registo" 200 "d['estado'] == 'VALIDADO'"

# ---------- 4. conclusão, ficha assinada e classificação ----------
sql "update estagio set inicio_efetivo = current_date - 12, data_inicio = current_date - 12 where id = $EST"
sql "insert into registo_diario (estagio_id, data, atividades, horas, estado, no_prazo, submetido_em, validado_em)
     select $EST, d::date, 'Trabalho do dia.', 8, 'VALIDADO', true, now(), now()
     from generate_series(current_date - 12, current_date - 3, interval '1 day') d
     on conflict (estagio_id, data) do nothing"
sql "update estagio set data_fim = current_date - 1 where id = $EST"
sleep 7
pedido GET "/estagios/$EST" "$EA"; passo "o estágio externo conclui" 200 "d['estado'] == 'CONCLUIDO'"
OITO='"DESEMPENHO":4,"RIGOR_INICIATIVA":4,"DOMINIO_TECNICO":4,"TRABALHO_EQUIPA":5,"ASSIDUIDADE":5,"PONTUALIDADE":4,"RELACOES_HUMANAS":3,"RESPONSABILIDADE":4'
json PUT "/estagios/$EST/avaliacao/ficha" "$ORI" "{\"criterios\":{$OITO}}"; passo "o orientador transcreve as notas" 200 "d['externo']"
pedido POST "/estagios/$EST/avaliacao/ficha/submeter" "$ORI"
passo "submeter sem o PDF assinado dá 422" 422 "d['mensagem'] == 'Envie primeiro a ficha assinada pela empresa.'"
pedido POST "/estagios/$EST/avaliacao/ficha/ficheiro" "$EA" -F "ficheiro=@$TMP/doc.pdf;type=application/pdf"
passo "o estudante envia a ficha assinada" 200 "d['ficheiro'] is not None"
pedido POST "/estagios/$EST/avaliacao/ficha/submeter" "$ORI"; passo "o orientador submete a ficha" 200 "float(d['resultado']) == 4.1"
pedido GET "/estagios/$EST/avaliacao/ficha/ficheiro" "$ORI"; passo "o orientador abre a ficha assinada" 200
pedido POST "/estagios/$EST/avaliacao/relatorio-final" "$EA" -F "ficheiro=@$TMP/doc.pdf;type=application/pdf"; passo "relatório final" 201
json PUT "/estagios/$EST/avaliacao/classificacao" "$ORI" '{"criterios":{"A":14,"B":14,"C":14,"D":13.5,"E":15,"F":14,"G":12},"parecer":"Estágio bem conduzido; relatório claro e bem fundamentado."}'
pedido POST "/estagios/$EST/avaliacao/fechar" "$ORI"; passo "fecha com nota" 200 "d['estado'] == 'FECHADA' and d['resultado'] == 'APROVADO'"

# ---------- resultado ----------
echo
if [ $FALHAS = 0 ]; then echo "TODOS OS PASSOS OK"; exit 0
else echo "$FALHAS PASSO(S) FALHARAM"; grep -E "ERROR|Exception" "$LOG" | head -10; exit 1; fi

#!/usr/bin/env bash
# Percurso completo da Fase 2 (candidaturas) contra uma base temporária.
# Cria a base gestao_estagios_e2e, arranca a aplicação na porta 8099,
# corre o percurso e apaga tudo no fim (também em caso de erro).
# Uso: bash scripts/e2e-fase2.sh
set -uo pipefail
cd "$(dirname "$0")/.."

getv() { grep -E "^$1=" .env | head -1 | cut -d= -f2-; }
export PGPASSWORD="$(getv DB_PASSWORD)"
DB_H=$(getv DB_HOST); DB_P=$(getv DB_PORT); DB_U=$(getv DB_USER)
BASE=gestao_estagios_e2e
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

# ADMIN inicial do teste com uma senha forte própria (não depende do .env; spec senhas fortes 2026-11-20).
BOOT_SENHA='ArranqueE2e#Kz27'
STORAGE_DIR="$TMP/storage" java -jar target/gestao-estagios-0.0.1-SNAPSHOT.jar --spring.mail.host= \
  --app.bootstrap-admin.senha="$BOOT_SENHA" \
  --server.port=$PORTA --app.candidaturas.max-ativas=2 --spring.datasource.url="jdbc:postgresql://$DB_H:$DB_P/$BASE" \
  --app.seguranca.limite-ip-por-minuto=1000 >"$LOG" 2>&1 &
PID=$!
for _ in $(seq 1 60); do
  grep -qE "Conta inicial de administrador criada|APPLICATION FAILED" "$LOG" && break; sleep 1
done
# O admin inicial é criado logo depois de "Started": esperar por ele evita um 401 no primeiro login.
grep -q "Conta inicial de administrador criada" "$LOG" || { echo "A aplicação não arrancou"; tail -30 "$LOG"; exit 1; }

pdf "$TMP/doc.pdf"
SENHA="SenhaForte#2026"
sql() { psql -q -At -h "$DB_H" -p "$DB_P" -U "$DB_U" -d "$BASE" -c "$1"; }
HOJE=$(TZ=Africa/Luanda date +%F)
DAQUI() { TZ=Africa/Luanda date -d "+$1 days" +%F; }
AMANHA_ISO=$(date -d "+1 day" +%Y-%m-%dT10:00:00%:z)
ONTEM_ISO=$(date -d "-1 day" +%Y-%m-%dT10:00:00%:z)

# ---------- preparação: admin, coordenação, tipos de documento ----------
login "$(getv BOOTSTRAP_ADMIN_EMAIL)" "$BOOT_SENHA"
ADMIN=$(trocar_senha "$(campo "d['token']")" "$BOOT_SENHA" "$SENHA")
json POST /usuarios/instituicao "$ADMIN" '{"nomeCompleto":"Coordenação","email":"coord@insutec.ao"}'; TMPC=$(campo "d['senhaTemporaria']")
login coord@insutec.ao "$TMPC"; COORD=$(trocar_senha "$(campo "d['token']")" "$TMPC" "$SENHA")

json POST /tipos-documento "$COORD" '{"nome":"Declaração de frequência","obrigatorio":true,"visivelParaEmpresa":true}'
passo "tipo visível para a empresa" 201 "d['visivelParaEmpresa'] == True"; T_FREQ=$(campo "d['id']")
json POST /tipos-documento "$COORD" '{"nome":"Declaração com notas","obrigatorio":true}'
passo "tipo sem a opção fica privado" 201 "d['visivelParaEmpresa'] == False"; T_NOTAS=$(campo "d['id']")
json PUT "/tipos-documento/$T_NOTAS" "$COORD" '{"nome":"Declaração com notas","obrigatorio":true,"visivelParaEmpresa":true}'
passo "coordenação torna a declaração com notas visível" 200 "d['visivelParaEmpresa'] == True"
json PUT "/tipos-documento/$T_NOTAS" "$COORD" '{"nome":"Declaração com notas","obrigatorio":true}'
passo "PUT sem a opção mantém-na" 200 "d['visivelParaEmpresa'] == True"
json POST /tipos-documento "$COORD" '{"nome":"Bilhete de identidade","obrigatorio":false}'; T_BI=$(campo "d['id']")

criar_estudante() {  # criar_estudante NUMERO EMAIL -> imprime "id token"
  json POST /estudantes "$COORD" "{\"nomeCompleto\":\"Estudante $1\",\"email\":\"$2\",\"numeroEstudante\":\"$1\"}"
  local id tmp tok; id=$(campo "d['id']"); tmp=$(campo "d['senhaTemporaria']")
  login "$1" "$tmp"; tok=$(trocar_senha "$(campo "d['token']")" "$tmp" "$SENHA")
  echo "$id $tok"
}
enviar() { pedido POST "/estudantes/me/documentos/$2" "$1" -F "ficheiro=@$TMP/doc.pdf;type=application/pdf"; }

read EB_ID EB < <(criar_estudante INF002 b@insutec.ao)
read EA_ID EA < <(criar_estudante INF001 a@insutec.ao)
read EC_ID EC < <(criar_estudante INF003 c@insutec.ao)

criar_empresa() {  # criar_empresa NIF EMAIL -> imprime token
  json POST /empresas "" "{\"nome\":\"Empresa $1\",\"nif\":\"$1\",\"emailContacto\":\"$2\"}"
  local id tok; id=$(campo "d['id']")
  pedido POST "/empresas/$id/aprovar" "$ADMIN"; tok=$(campo "d['linkAtivacao'].split('token=')[1]")
  json POST /empresas/ativar-conta "" "{\"token\":\"$tok\",\"definirSenha\":\"$SENHA\"}"
  login "$2" "$SENHA"; campo "d['token']"
}
criar_vaga() {  # criar_vaga TOKEN TITULO LUGARES -> imprime id
  json POST /vagas "$1" "{\"titulo\":\"$2\",\"descricao\":\"Estágio\",\"areaFormacao\":\"Informática\",\"modalidade\":\"HIBRIDO\",\"numeroVagas\":$3,\"dataLimiteCandidatura\":\"$(DAQUI 20)\"}"
  local id; id=$(campo "d['id']"); pedido PATCH "/vagas/$id/publicar" "$1"; echo "$id"
}
EX=$(criar_empresa 5417000101 rh@empresax.ao)
EY=$(criar_empresa 5417000102 rh@empresay.ao)
V1=$(criar_vaga "$EX" "Backend Java" 1)
V3=$(criar_vaga "$EX" "Dados" 1)
V2=$(criar_vaga "$EY" "Frontend" 1)

# ---------- candidatar-se ----------
json POST "/vagas/$V1/candidaturas" "$EA" '{"mensagem":"Tenho interesse."}'
passo "sem documentos obrigatórios não se candidata" 422 "d['mensagem'].startswith('A sua documentação não permite candidatar-se')"

enviar "$EB" "$T_FREQ"; enviar "$EB" "$T_NOTAS"
sleep 1
enviar "$EA" "$T_FREQ"; enviar "$EA" "$T_NOTAS"; enviar "$EA" "$T_BI"
enviar "$EC" "$T_FREQ"; enviar "$EC" "$T_NOTAS"

json POST "/vagas/$V1/candidaturas" "$EA" '{"mensagem":"Tenho interesse."}'
passo "candidata-se com documentos pendentes" 201 "d['estado'] == 'SUBMETIDA' and d['observacoesInternas'] is None"
CA1=$(campo "d['id']")
json POST "/vagas/$V1/candidaturas" "$EA" '{}'; passo "segunda candidatura à mesma vaga dá 409" 409
json POST "/vagas/$V2/candidaturas" "$EA" '{}'; passo "candidata-se a outra empresa" 201; CA2=$(campo "d['id']")
json POST "/vagas/$V3/candidaturas" "$EA" '{}'
passo "limite de candidaturas ativas (2 neste teste)" 422 "d['mensagem'] == 'Atingiu o limite de 2 candidaturas ativas.'"
json POST "/vagas/$V1/candidaturas" "$EB" '{}'; CB1=$(campo "d['id']")
pedido GET /candidaturas/minhas "$EA"; passo "estudante lista as suas" 200 "d['totalElements'] == 2"

# ---------- empresa: triagem e entrevista ----------
pedido GET "/candidaturas/empresa?vagaId=$V1" "$EX"; passo "empresa vê os candidatos da vaga" 200 "d['totalElements'] == 2"
pedido GET "/candidaturas/$CA1" "$EY"; passo "outra empresa não vê a candidatura" 404
json PUT "/candidaturas/$CA1/entrevista" "$EX" "{\"dataHora\":\"$ONTEM_ISO\",\"formato\":\"PRESENCIAL\",\"local\":\"Sede\"}"
passo "entrevista no passado dá 422" 422
json PUT "/candidaturas/$CA1/entrevista" "$EX" "{\"dataHora\":\"$AMANHA_ISO\",\"formato\":\"ONLINE\",\"link\":\"http://x\"}"
passo "entrevista online com http dá 422" 422
json PUT "/candidaturas/$CA1/entrevista" "$EX" "{\"dataHora\":\"$AMANHA_ISO\",\"formato\":\"PRESENCIAL\",\"local\":\"Sede, Luanda\",\"notas\":\"Traga o BI.\"}"
passo "empresa marca a entrevista" 200 "d['estado'] == 'EM_ENTREVISTA' and d['entrevista']['local'] == 'Sede, Luanda'"
json PUT "/candidaturas/$CA1/entrevista" "$EX" "{\"dataHora\":\"$AMANHA_ISO\",\"formato\":\"ONLINE\",\"link\":\"https://meet.x/abc\"}"
passo "empresa reagenda para online" 200 "d['entrevista']['formato'] == 'ONLINE'"

pedido GET "/candidaturas/$CA1/candidato" "$EX"; passo "empresa vê o perfil sem documentação" 200 "d['documentacao'] is None and d['numeroEstudante'] == 'INF001'"
pedido GET "/candidaturas/$CA1/candidato/documentos" "$EX"
passo "empresa vê só os documentos visíveis" 200 "sorted(x['tipoNome'] for x in d) == ['Declaração com notas', 'Declaração de frequência']"
BI_DOC=$(sql "select id from documento_estudante where tipo_documento_id=$T_BI")
pedido GET "/candidaturas/$CA1/candidato/documentos/$BI_DOC/ficheiro" "$EX"; passo "BI do candidato é privado (404)" 404
FREQ_DOC=$(sql "select id from documento_estudante where tipo_documento_id=$T_FREQ and estudante_id=$EA_ID")
pedido GET "/candidaturas/$CA1/candidato/documentos/$FREQ_DOC/ficheiro" "$EX"; passo "empresa descarrega a declaração de frequência" 200

json POST "/candidaturas/$CA1/aprovar" "$EX" "{\"prazoResposta\":\"$(DAQUI 31)\"}"; passo "prazo acima de 30 dias dá 422" 422
json POST "/candidaturas/$CA1/aprovar" "$EX" "{\"prazoResposta\":\"$(DAQUI 3)\",\"observacoes\":\"Muito bom.\"}"
passo "empresa aprova com prazo" 200 "d['estado'] == 'APROVADA' and d['prazoResposta'] is not None and d['observacoesInternas'] == 'Muito bom.'"
json PUT "/candidaturas/$CB1/entrevista" "$EX" "{\"dataHora\":\"$AMANHA_ISO\",\"formato\":\"PRESENCIAL\",\"local\":\"Sede\"}"
json POST "/candidaturas/$CB1/aprovar" "$EX" '{}'
passo "sem lugares (oferta pendente conta) dá 422" 422 "d['mensagem'] == 'Não há lugares disponíveis nesta vaga para mais ofertas.'"

pedido GET "/candidaturas/$CA1" "$EA"; passo "estudante não vê observações internas" 200 "d['observacoesInternas'] is None and d['estado'] == 'APROVADA'"
pedido GET "/candidaturas/$CA1/historico" "$EA"; passo "histórico do estudante sem notas da empresa" 200 "all(h['observacao'] is None for h in d if h['origem'] == 'EMPRESA')"

pedido GET /documentos/pendentes "$COORD"
passo "fila de documentos mostra primeiro quem tem oferta aprovada" 200 "d['content'][0]['numeroEstudante'] == 'INF001'"

# ---------- confirmação e efeitos automáticos ----------
json PUT "/candidaturas/$CA2/entrevista" "$EY" "{\"dataHora\":\"$AMANHA_ISO\",\"formato\":\"PRESENCIAL\",\"local\":\"Escritório\"}"
json POST "/candidaturas/$CA2/aprovar" "$EY" '{}'; passo "segunda empresa também aprova" 200

pedido POST "/candidaturas/$CA1/confirmar" "$EA"; passo "estudante confirma a oferta" 200 "d['estado'] == 'CONFIRMADA'"
pedido GET "/candidaturas/$CA2" "$EA"; passo "a outra oferta fica retirada" 200 "d['estado'] == 'RETIRADA'"
pedido GET "/candidaturas/$CB1" "$EB"; passo "candidato restante da vaga preenchida fica encerrado" 200 "d['estado'] == 'ENCERRADA'"
pedido GET "/vagas/minhas" "$EX"; passo "vaga preenchida fica encerrada" 200 "[v['estado'] for v in d['content'] if v['id'] == $V1] == ['ENCERRADA']"
json POST "/vagas/$V3/candidaturas" "$EA" '{}'; passo "quem confirmou não se candidata" 422
pedido POST "/candidaturas/$CA2/desistir" "$EA"; passo "não desiste de uma candidatura retirada" 422

# ---------- expiração ----------
json POST "/vagas/$V3/candidaturas" "$EB" '{}'; CB3=$(campo "d['id']")
json PUT "/candidaturas/$CB3/entrevista" "$EX" "{\"dataHora\":\"$AMANHA_ISO\",\"formato\":\"PRESENCIAL\",\"local\":\"Sede\"}"
json POST "/candidaturas/$CB3/aprovar" "$EX" "{\"prazoResposta\":\"$HOJE\"}"; passo "aprovação com prazo hoje" 200
sql "update candidatura set prazo_resposta = now() - interval '1 hour' where id = $CB3"
pedido POST "/candidaturas/$CB3/confirmar" "$EB"; passo "confirmar depois do prazo dá 422" 422 "d['mensagem'] == 'O prazo para responder a esta oferta terminou.'"
pedido GET "/candidaturas/$CB3" "$EB"; passo "a oferta fica expirada" 200 "d['estado'] == 'EXPIRADA'"

# ---------- vaga encerrada pela empresa ----------
json POST "/vagas/$V2/candidaturas" "$EC" '{}'; CC2=$(campo "d['id']")
pedido PATCH "/vagas/$V2/encerrar" "$EY"; passo "empresa encerra a vaga" 200
pedido GET "/candidaturas/$CC2" "$EC"; passo "candidaturas da vaga encerrada ficam encerradas" 200 "d['estado'] == 'ENCERRADA'"
pedido POST "/candidaturas/$CC2/desistir" "$EC"; passo "não desiste de candidatura encerrada" 422

# ---------- oferta vencida liberta o lugar sem esperar pela tarefa agendada ----------
V6=$(criar_vaga "$EX" "Suporte" 1)
json POST "/vagas/$V6/candidaturas" "$EB" '{}'; CB6=$(campo "d['id']")
json POST "/vagas/$V6/candidaturas" "$EC" '{}'; CC6=$(campo "d['id']")
for c in $CB6 $CC6; do json PUT "/candidaturas/$c/entrevista" "$EX" "{\"dataHora\":\"$AMANHA_ISO\",\"formato\":\"PRESENCIAL\",\"local\":\"Sede\"}"; done
json POST "/candidaturas/$CB6/aprovar" "$EX" '{}'
sql "update candidatura set prazo_resposta = now() - interval '1 minute' where id = $CB6"
json POST "/candidaturas/$CC6/aprovar" "$EX" '{}'
passo "oferta vencida liberta o lugar na aprovação seguinte" 200 "d['estado'] == 'APROVADA'"
pedido GET "/candidaturas/$CB6" "$EB"; passo "a oferta vencida ficou expirada" 200 "d['estado'] == 'EXPIRADA'"

# ---------- duas confirmações ao mesmo tempo para o último lugar ----------
V5=$(criar_vaga "$EX" "Redes" 1)
json POST "/vagas/$V5/candidaturas" "$EB" '{}'; CB5=$(campo "d['id']")
json POST "/vagas/$V5/candidaturas" "$EC" '{}'; CC5=$(campo "d['id']")
for c in $CB5 $CC5; do json PUT "/candidaturas/$c/entrevista" "$EX" "{\"dataHora\":\"$AMANHA_ISO\",\"formato\":\"PRESENCIAL\",\"local\":\"Sede\"}"; done
json POST "/candidaturas/$CB5/aprovar" "$EX" '{}'
# A API não deixa fazer duas ofertas para 1 lugar; força-se a segunda na base.
sql "update candidatura set estado = 'APROVADA', prazo_resposta = now() + interval '1 day' where id = $CC5"
curl -s -o "$TMP/r1" -w "%{http_code}\n" -X POST -H "Authorization: Bearer $EB" "$API/candidaturas/$CB5/confirmar" > "$TMP/c1" & P1=$!
curl -s -o "$TMP/r2" -w "%{http_code}\n" -X POST -H "Authorization: Bearer $EC" "$API/candidaturas/$CC5/confirmar" > "$TMP/c2" & P2=$!
wait $P1 $P2
CODIGOS=$(sort "$TMP/c1" "$TMP/c2" | tr '\n' ' ')
CONFIRMADAS=$(sql "select count(*) from candidatura where vaga_id = $V5 and estado = 'CONFIRMADA'")
if [ "$CODIGOS" = "200 422 " ] && [ "$CONFIRMADAS" = "1" ]; then echo "OK      confirmações simultâneas: só uma fica com o lugar"
else echo "FALHOU  confirmações simultâneas: códigos [$CODIGOS], confirmadas=$CONFIRMADAS $(cat "$TMP/r1" "$TMP/r2")"; FALHAS=$((FALHAS+1)); fi
grep -h "mensagem" "$TMP/r1" "$TMP/r2" | grep -q "A vaga já foi preenchida." && echo "OK      quem perdeu recebe 'A vaga já foi preenchida.'" || { echo "FALHOU  mensagem de quem perdeu"; FALHAS=$((FALHAS+1)); }

# ---------- coordenação ----------
pedido GET /candidaturas "$COORD"; passo "coordenação vê todas as candidaturas" 200 "d['totalElements'] == 9"
pedido GET "/candidaturas?estado=CONFIRMADA" "$COORD"; passo "coordenação filtra por estado" 200 "d['totalElements'] == 2"
pedido GET "/candidaturas/$CA1" "$COORD"; passo "coordenação vê as observações" 200 "d['observacoesInternas'] == 'Muito bom.'"
pedido GET "/candidaturas/$CA1/historico" "$COORD"; passo "histórico completo" 200 "[h['estadoNovo'] for h in d] == ['SUBMETIDA','EM_ENTREVISTA','EM_ENTREVISTA','APROVADA','CONFIRMADA']"

# ---------- resultado ----------
echo
if [ $FALHAS = 0 ]; then echo "TODOS OS PASSOS OK"; exit 0
else echo "$FALHAS PASSO(S) FALHARAM"; grep -E "ERROR|Exception" "$LOG" | head -10; exit 1; fi

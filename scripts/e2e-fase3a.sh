#!/usr/bin/env bash
# Percurso da Fase 3 (declarações do INSUTEC, ano letivo, painel da coordenação) numa base temporária.
# Cria a base gestao_estagios_e2e_fase3a, arranca a aplicação na porta 8096,
# corre o percurso e apaga tudo no fim (também em caso de erro).
# Uso: bash scripts/e2e-fase3a.sh
set -uo pipefail
cd "$(dirname "$0")/.."

getv() { grep -E "^$1=" .env | head -1 | cut -d= -f2-; }
export PGPASSWORD="$(getv DB_PASSWORD)"
DB_H=$(getv DB_HOST); DB_P=$(getv DB_PORT); DB_U=$(getv DB_USER)
BASE=gestao_estagios_e2e_fase3a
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
pdf() { printf '%%PDF-1.4\n1 0 obj\n<<>>\nendobj\ntrailer\n<<>>\n%%%%EOF\n' > "$1"; }

# ---------- arranque ----------
psql -q -h "$DB_H" -p "$DB_P" -U "$DB_U" -d postgres \
  -c "drop database if exists $BASE" -c "create database $BASE" >/dev/null 2>&1
./mvnw -o -q package -DskipTests || { echo "A compilação falhou"; exit 1; }

STORAGE_DIR="$TMP/storage" java -jar target/gestao-estagios-0.0.1-SNAPSHOT.jar \
  --server.port=$PORTA --spring.datasource.url="jdbc:postgresql://$DB_H:$DB_P/$BASE" \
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
DAQUI() { TZ=Africa/Luanda date -d "$1 days" +%F; }
AMANHA_ISO=$(date -d "+1 day" +%Y-%m-%dT10:00:00%:z)
ONTEM_ISO=$(date -d "-1 day" +%Y-%m-%dT10:00:00%:z)

# ---------- preparação ----------
login "$(getv BOOTSTRAP_ADMIN_EMAIL)" "$(getv BOOTSTRAP_ADMIN_SENHA)"
ADMIN=$(trocar_senha "$(campo "d['token']")" "$(getv BOOTSTRAP_ADMIN_SENHA)" "$SENHA")
json POST /usuarios/instituicao "$ADMIN" '{"nomeCompleto":"Coordenação","email":"coord@insutec.ao"}'; TMPC=$(campo "d['senhaTemporaria']")
login coord@insutec.ao "$TMPC"; COORD=$(trocar_senha "$(campo "d['token']")" "$TMPC" "$SENHA")
json POST /cursos "$COORD" '{"nome":"Engenharia Informática","sigla":"EI"}'; CURSO=$(campo "d['id']")

# ---------- tipos de documento com origem ----------
json POST /tipos-documento "$COORD" '{"nome":"Declaração de frequência","obrigatorio":true,"visivelParaEmpresa":true,"origem":"INSTITUICAO"}'
passo "tipo do INSUTEC não exige validação" 201 "d['origem'] == 'INSTITUICAO' and d['exigeValidacao'] == False"; T_FREQ=$(campo "d['id']")
json POST /tipos-documento "$COORD" '{"nome":"Declaração com notas","obrigatorio":true,"visivelParaEmpresa":true,"origem":"INSTITUICAO"}'; T_NOTAS=$(campo "d['id']")
json POST /tipos-documento "$COORD" '{"nome":"Bilhete de identidade","obrigatorio":true,"exigeValidacao":false}'
passo "BI do estudante sem validação" 201 "d['origem'] == 'ESTUDANTE' and d['exigeValidacao'] == False"; T_BI=$(campo "d['id']")
json POST /tipos-documento "$COORD" '{"nome":"Carta de recomendação","obrigatorio":false}'
passo "carta exige validação por omissão" 201 "d['exigeValidacao'] == True"; T_CARTA=$(campo "d['id']")

criar_estudante() {  # criar_estudante NUMERO EMAIL -> imprime "id token"
  json POST /estudantes "$COORD" "{\"nomeCompleto\":\"Estudante $1\",\"email\":\"$2\",\"numeroEstudante\":\"$1\",\"cursoId\":$CURSO,\"anoCurricular\":4}"
  local id tmp tok; id=$(campo "d['id']"); tmp=$(campo "d['senhaTemporaria']")
  login "$1" "$tmp"; tok=$(trocar_senha "$(campo "d['token']")" "$tmp" "$SENHA")
  echo "$id $tok"
}
read EA_ID EA < <(criar_estudante INF3A01 a@insutec.ao)
read EB_ID EB < <(criar_estudante INF3A14 b@insutec.ao)

# ---------- ano letivo ----------
ANO_JSON="{\"designacao\":\"2026/2027\",\"inicio\":\"$(DAQUI -45)\",\"fim\":\"$(DAQUI 270)\",\"etapas\":[
 {\"tipo\":\"REGISTO_DOCUMENTACAO\",\"inicio\":\"$(DAQUI -45)\",\"fim\":\"$(DAQUI 1)\"},
 {\"tipo\":\"CANDIDATURAS\",\"inicio\":\"$(DAQUI -29)\",\"fim\":\"$(DAQUI 31)\"},
 {\"tipo\":\"PREPARACAO\",\"inicio\":\"$(DAQUI 32)\",\"fim\":\"$(DAQUI 77)\"},
 {\"tipo\":\"ESTAGIOS\",\"inicio\":\"$(DAQUI 80)\",\"fim\":\"$(DAQUI 210)\"},
 {\"tipo\":\"RELATORIOS_AVALIACAO\",\"inicio\":\"$(DAQUI 213)\",\"fim\":\"$(DAQUI 270)\"}]}"
json POST /anos-letivos "$COORD" "$ANO_JSON"
passo "primeiro ano letivo fica ativo, etapa atual candidaturas" 201 "d['ativo'] and d['etapaAtual'] == 'CANDIDATURAS' and d['diasAteFimEtapa'] == 31"
json POST /anos-letivos "$COORD" "$ANO_JSON"; passo "ano letivo repetido dá 409" 409

pedido GET /painel/coordenacao "$COORD"
passo "painel antes de carregar: 4 declarações em falta" 200 "d['pendentes']['declaracoesPorCarregar'] == 4 and d['anoLetivo']['etapaAtual'] == 'CANDIDATURAS' and d['totais']['cursosAtivos'] == 1"

# ---------- carregamento em lote ----------
json POST "/tipos-documento/$T_FREQ/carregamento/simular" "$COORD" '{"nomes":["INF3A01.pdf","inf3a14.PDF","X1.pdf","INF3A01 .pdf","notas.docx"]}'
passo "simulação: associa, repetidos, sem estudante, inválidos" 200 "[a['numero'] for a in d['associados']] == ['INF3A14'] and d['repetidos'] == ['INF3A01.pdf','INF3A01 .pdf'] and d['semEstudante'] == ['X1.pdf'] and [i['ficheiro'] for i in d['invalidos']] == ['notas.docx']"
json POST "/tipos-documento/$T_BI/carregamento/simular" "$COORD" '{"nomes":["INF3A01.pdf"]}'; passo "tipo do estudante não se carrega" 422
cp "$TMP/doc.pdf" "$TMP/INF3A01.pdf"; cp "$TMP/doc.pdf" "$TMP/INF3A14.pdf"; cp "$TMP/doc.pdf" "$TMP/X1.pdf"
pedido POST "/tipos-documento/$T_FREQ/carregamento" "$COORD" -F "ficheiros=@$TMP/INF3A01.pdf;type=application/pdf" -F "ficheiros=@$TMP/INF3A14.pdf;type=application/pdf" -F "ficheiros=@$TMP/X1.pdf;type=application/pdf"
passo "lote grava as duas declarações de frequência" 200 "len(d['associados']) == 2 and d['semEstudante'] == ['X1.pdf']"
pedido GET "/tipos-documento/$T_NOTAS/em-falta" "$COORD"; passo "dois estudantes sem declaração com notas" 200 "d['totalElements'] == 2"
pedido POST "/estudantes/$EA_ID/documentos/$T_NOTAS" "$COORD" -F "ficheiro=@$TMP/doc.pdf;type=application/pdf"; passo "carregar uma declaração com notas" 201 "d['estado'] == 'POR_CONFIRMAR'"
pedido POST "/estudantes/$EB_ID/documentos/$T_NOTAS" "$COORD" -F "ficheiro=@$TMP/doc.pdf;type=application/pdf"
pedido GET "/tipos-documento/$T_NOTAS/em-falta" "$COORD"; passo "já ninguém sem declaração com notas" 200 "d['totalElements'] == 0"

# ---------- estudante confirma e contesta ----------
enviar() { pedido POST "/estudantes/me/documentos/$2" "$1" -F "ficheiro=@$TMP/doc.pdf;type=application/pdf"; }
enviar "$EA" "$T_BI"; passo "BI sem validação fica validado" 201 "d['estado'] == 'VALIDADO' and d['origemValidacao'] == 'DISPENSADA'"
enviar "$EA" "$T_FREQ"; passo "estudante não envia declaração do INSUTEC" 422 "d['mensagem'] == 'Este documento é emitido pelo INSUTEC e só a coordenação o pode alterar.'"
pedido DELETE "/estudantes/me/documentos/$T_NOTAS" "$EA"; passo "estudante não apaga declaração do INSUTEC" 422

json POST /empresas "" '{"nome":"Tech Angola","nif":"5417000301","emailContacto":"rh@tech.ao"}'; EMP_ID=$(campo "d['id']")
pedido POST "/empresas/$EMP_ID/aprovar" "$ADMIN"; TOKC=$(campo "d['linkAtivacao'].split('token=')[1]")
json POST /empresas/ativar-conta "" "{\"token\":\"$TOKC\",\"definirSenha\":\"$SENHA\"}"
login rh@tech.ao "$SENHA"; EMP=$(campo "d['token']")
json POST /vagas "$EMP" "{\"titulo\":\"Backend\",\"descricao\":\"Estágio\",\"areaFormacao\":\"Informática\",\"modalidade\":\"HIBRIDO\",\"numeroVagas\":1,\"dataLimiteCandidatura\":\"$(DAQUI 20)\"}"
VAGA=$(campo "d['id']"); pedido PATCH "/vagas/$VAGA/publicar" "$EMP"

json POST "/vagas/$VAGA/candidaturas" "$EA" '{}'
passo "por confirmar impede a candidatura" 422 "'por confirmar: Declaração com notas, Declaração de frequência' in d['mensagem']"
ficheiro_de() {  # ficheiro_de TOKEN TIPO -> id do PDF atual (o que o estudante abre)
  pedido GET /estudantes/me/documentos "$1"; campo "[t['documento']['ficheiro']['id'] for t in d if t['tipoDocumentoId'] == $2][0]"
}
json POST "/estudantes/me/documentos/$T_FREQ/confirmar" "$EA" '{"ficheiroId":999999}'; passo "confirmar um PDF que não é o atual dá 422" 422
json POST "/estudantes/me/documentos/$T_FREQ/confirmar" "$EA" "{\"ficheiroId\":$(ficheiro_de "$EA" "$T_FREQ")}"; passo "estudante confirma a frequência" 200 "d['estado'] == 'VALIDADO' and d['origemValidacao'] == 'ESTUDANTE'"
json POST "/estudantes/me/documentos/$T_NOTAS/relatar" "$EA" "{\"ficheiroId\":$(ficheiro_de "$EA" "$T_NOTAS"),\"mensagem\":\"A média está errada.\"}"
passo "estudante relata inconsistência" 200 "d['estado'] == 'CONTESTADO' and d['mensagemEstudante'] == 'A média está errada.'"
json POST "/estudantes/me/documentos/$T_NOTAS/relatar" "$EA" "{\"ficheiroId\":$(ficheiro_de "$EA" "$T_NOTAS"),\"mensagem\":\"Outra vez\"}"; passo "relatar fora de por confirmar dá 422" 422
pedido GET /documentos/contestados "$COORD"; passo "coordenação vê a inconsistência" 200 "d['totalElements'] == 1 and d['content'][0]['mensagem'] == 'A média está errada.'"
DOC_NOTAS=$(campo "d['content'][0]['id']")
pedido GET /painel/coordenacao "$COORD"; passo "painel conta a inconsistência" 200 "d['pendentes']['inconsistencias'] == 1 and d['pendentes']['declaracoesPorCarregar'] == 0"
pedido POST "/estudantes/$EA_ID/documentos/$T_NOTAS" "$COORD" -F "ficheiro=@$TMP/doc.pdf;type=application/pdf"; passo "coordenação substitui a declaração" 201 "d['estado'] == 'POR_CONFIRMAR' and d['mensagemEstudante'] is None"
json POST "/documentos/$DOC_NOTAS/rejeitar" "$COORD" "{\"ficheiroId\":$(ficheiro_de "$EA" "$T_NOTAS"),\"motivo\":\"A média não está certa.\"}"; passo "declaração do INSUTEC não se rejeita" 422
pedido GET "/documentos/$DOC_NOTAS/ocorrencias" "$COORD"
passo "histórico: carregado, contestado, substituído" 200 "[o['tipo'] for o in d] == ['CARREGADO','CONTESTADO','SUBSTITUIDO'] and d[2]['mensagem'] == 'A média está errada.'"
json POST "/estudantes/me/documentos/$T_NOTAS/confirmar" "$EA" "{\"ficheiroId\":$(ficheiro_de "$EA" "$T_NOTAS")}"; passo "estudante confirma a corrigida" 200

json POST "/vagas/$VAGA/candidaturas" "$EA" '{}'; passo "com tudo confirmado candidata-se" 201; CAND=$(campo "d['id']")
pedido GET "/candidaturas/$CAND/candidato/documentos" "$EMP"
passo "empresa vê as declarações com a origem" 200 "sorted(x['tipoNome'] for x in d) == ['Declaração com notas','Declaração de frequência'] and all(x['origem'] == 'INSTITUICAO' for x in d)"

# ---------- carta: fila de validação ----------
enviar "$EA" "$T_CARTA"; passo "carta fica pendente" 201 "d['estado'] == 'PENDENTE'"
pedido GET /documentos/pendentes "$COORD"; passo "fila só com a carta" 200 "d['totalElements'] == 1 and d['content'][0]['tipoNome'] == 'Carta de recomendação'"

# ---------- painel e regra "apto" ----------
pedido GET /estudantes/me/perfil "$EA"; A_APTO=$(campo "d['documentacao']['podeCandidatar']")
pedido GET /estudantes/me/perfil "$EB"; B_APTO=$(campo "d['documentacao']['podeCandidatar']")
pedido GET /painel/coordenacao "$COORD"
passo "painel: aptos por curso iguais à situação documental (A=$A_APTO, B=$B_APTO)" 200 "d['porCurso'][0]['aptos'] == [$A_APTO, $B_APTO].count(True) == 1 and d['porCurso'][0]['estudantes'] == 2"
passo "painel: candidaturas, carta e totais" 200 "d['candidaturas']['porAnalisar'] == 1 and d['porCurso'][0]['candidaturas'] == 1 and d['pendentes']['cartasPorValidar'] == 1 and d['totais']['empresas'] == 1 and d['totais']['empresasAprovadas'] == 1"
pedido GET /painel/coordenacao "$EA"; passo "estudante não vê o painel" 403

# ---------- resultado ----------
echo
if [ $FALHAS = 0 ]; then echo "TODOS OS PASSOS OK"; exit 0
else echo "$FALHAS PASSO(S) FALHARAM"; grep -E "ERROR|Exception" "$LOG" | head -10; exit 1; fi

#!/usr/bin/env bash
# Estágio externo já concluído (spec 2026-11-21) contra uma base temporária.
# Cria a base gestao_estagios_e2e_concluido, arranca a aplicação na porta 8089,
# corre o percurso e apaga tudo no fim (também em caso de erro).
# Uso: bash scripts/e2e-externo-concluido.sh
set -uo pipefail
cd "$(dirname "$0")/.."

getv() { grep -E "^$1=" .env | head -1 | cut -d= -f2-; }
export PGPASSWORD="$(getv DB_PASSWORD)"
DB_H=$(getv DB_HOST); DB_P=$(getv DB_PORT); DB_U=$(getv DB_USER)
BASE=gestao_estagios_e2e_concluido
PORTA=8089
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
  --app.seguranca.limite-ip-por-minuto=1000 >"$LOG" 2>&1 &
PID=$!
for _ in $(seq 1 60); do
  grep -qE "Conta inicial de administrador criada|APPLICATION FAILED" "$LOG" && break; sleep 1
done
# O admin inicial é criado logo depois de "Started": esperar por ele evita um 401 no primeiro login.
grep -q "Conta inicial de administrador criada" "$LOG" || { echo "A aplicação não arrancou"; tail -30 "$LOG"; exit 1; }

SENHA="SenhaForte#2026"

# ---------- contas ----------
login "$(getv BOOTSTRAP_ADMIN_EMAIL)" "$BOOT_SENHA"
ADMIN=$(trocar_senha "$(campo "d['token']")" "$BOOT_SENHA" "$SENHA")
json POST /usuarios/instituicao "$ADMIN" '{"nomeCompleto":"Coordenação","email":"coord@insutec.ao"}'; TMPC=$(campo "d['senhaTemporaria']")
login coord@insutec.ao "$TMPC"; COORD=$(trocar_senha "$(campo "d['token']")" "$TMPC" "$SENHA")
json POST /orientadores "$COORD" '{"nomeCompleto":"Docente Orientador","email":"ori@insutec.ao","departamento":"Informática"}'
O_ID=$(campo "d['id']"); TMPO=$(campo "d['senhaTemporaria']")
login ori@insutec.ao "$TMPO"; ORI=$(trocar_senha "$(campo "d['token']")" "$TMPO" "$SENHA")
json POST /estudantes "$COORD" '{"nomeCompleto":"Ana Estudante","email":"ana@insutec.ao","numeroEstudante":"INF501"}'
E_ID=$(campo "d['id']"); TMPE=$(campo "d['senhaTemporaria']")
login INF501 "$TMPE"; EST=$(trocar_senha "$(campo "d['token']")" "$TMPE" "$SENHA")

# ---------- ano letivo ----------
json POST /anos-letivos "$COORD" '{"designacao":"2026/2027","inicio":"2026-09-15","fim":"2027-07-31","etapas":[
 {"tipo":"REGISTO_DOCUMENTACAO","inicio":"2026-09-15","fim":"2026-10-31"},{"tipo":"CANDIDATURAS","inicio":"2026-10-01","fim":"2026-11-30"},
 {"tipo":"PREPARACAO","inicio":"2026-12-01","fim":"2027-01-15"},{"tipo":"ESTAGIOS","inicio":"2027-01-18","fim":"2027-05-28"},
 {"tipo":"RELATORIOS_AVALIACAO","inicio":"2027-06-01","fim":"2027-07-31"}]}'
passo "a coordenação cria o ano letivo" 201

# ---------- pedido do estudante ----------
pdf "$TMP/declaracao.pdf"; pdf "$TMP/relatorio.pdf"; pdf "$TMP/relatorio2.pdf"
dados() {  # dados FICHEIRO FIM HORAS
  printf '{"empresaNome":"Família & Filhos, Lda","empresaNif":"5417000777","empresaContacto":"rh@familia.ao","empresaLocalidade":"Luanda","empresaSetor":"Comércio","empresaTipo":"PRIVADA","concluido":true,"dataInicio":"2026-07-01","dataFim":"%s","horasTotais":%s}' "$2" "$3" > "$1"
}
HOJE=$(TZ=Africa/Luanda date +%F)
dados "$TMP/d1.json" "$HOJE" 120
pedido POST /estagios-externos/pedidos "$EST" -F "dados=@$TMP/d1.json;type=application/json" \
  -F "comprovativo=@$TMP/declaracao.pdf;type=application/pdf" -F "relatorio=@$TMP/relatorio.pdf;type=application/pdf"
passo "fim hoje dá 422" 422 "d['mensagem'] == 'A data de fim tem de ser anterior a hoje.'"
dados "$TMP/d2.json" "2026-10-31" 72.5
pedido POST /estagios-externos/pedidos "$EST" -F "dados=@$TMP/d2.json;type=application/json" \
  -F "comprovativo=@$TMP/declaracao.pdf;type=application/pdf" -F "relatorio=@$TMP/relatorio.pdf;type=application/pdf"
passo "menos de 80 h dá 422" 422 "d['mensagem'] == 'O estágio tem 72,5 horas; o mínimo é 80.'"
dados "$TMP/d3.json" "2026-10-31" 120
pedido POST /estagios-externos/pedidos "$EST" -F "dados=@$TMP/d3.json;type=application/json" \
  -F "comprovativo=@$TMP/declaracao.pdf;type=application/pdf"
passo "sem relatório dá 422" 422 "d['mensagem'] == 'Envie o relatório final.'"
pedido POST /estagios-externos/pedidos "$EST" -F "dados=@$TMP/d3.json;type=application/json" \
  -F "comprovativo=@$TMP/declaracao.pdf;type=application/pdf" -F "relatorio=@$TMP/relatorio.pdf;type=application/pdf"
passo "o estudante envia o pedido concluído" 201 "d['concluido'] and d['horaEntrada'] is None and d['relatorio'] is not None"
P_ID=$(campo "d['id']")
pedido GET "/estagios-externos/pedidos/meus/$P_ID/relatorio" "$EST"; passo "o estudante abre o seu relatório" 200

# ---------- coordenação ----------
pedido GET "/estagios-externos/pedidos/$P_ID/relatorio" "$COORD"; passo "a coordenação abre o relatório" 200
json POST "/estagios-externos/pedidos/$P_ID/aprovar" "$COORD" "{\"orientadorId\":$O_ID}"
passo "a coordenação aprova com o orientador" 200 "d['pedido']['estado'] == 'APROVADO'"
ES_ID=$(campo "d['pedido']['estagioId']")
pedido GET "/estagios/$ES_ID" "$ORI"
passo "o estágio nasce concluído e sem acompanhamento" 200 "d['estado'] == 'CONCLUIDO' and d['semAcompanhamento'] and float(d['horasDeclaradas']) == 120"
pedido GET "/estagios/$ES_ID/avaliacao" "$ORI"
passo "a avaliação não tem prazos e já tem o relatório" 200 "d['semAcompanhamento'] and d['prazoRelatorio'] is None and d['relatorioFinal'] is not None"
pedido GET "/avaliacoes?pendentes=true" "$ORI"; passo "aparece nas pendentes do orientador" 200 "d['totalElements'] == 1"
pedido GET "/notificacoes" "$ORI"; passo "o orientador foi avisado" 200 "any(n['tipo'] == 'EXTERNO_PARA_AVALIAR' for n in d['content'])"

# ---------- devolução e reenvio ----------
pedido POST "/estagios/$ES_ID/avaliacao/relatorio-final" "$EST" -F "ficheiro=@$TMP/relatorio2.pdf;type=application/pdf"
passo "o estudante não troca o relatório sem devolução" 422 "'devolver' in d['mensagem']"
json POST "/estagios/$ES_ID/avaliacao/relatorio-final/devolver" "$ORI" '{"motivo":"Falta a ficha da empresa assinada."}'
passo "o orientador devolve o relatório" 200 "d['motivoDevolucao'] == 'Falta a ficha da empresa assinada.'"
json PUT "/estagios/$ES_ID/avaliacao/classificacao" "$ORI" '{"criterios":{"A":14}}'
passo "com o relatório devolvido não se classifica" 422 "d['mensagem'] == 'O relatório foi devolvido; aguarde a nova versão.'"
pedido POST "/estagios/$ES_ID/avaliacao/relatorio-final" "$EST" -F "ficheiro=@$TMP/relatorio2.pdf;type=application/pdf"
passo "o estudante envia o relatório corrigido" 201 "d['devolvidoEm'] is None"
pedido GET "/estagios-externos/pedidos/$P_ID/relatorio" "$COORD"; passo "o relatório original continua no pedido" 200

# ---------- avaliação ----------
json PUT "/estagios/$ES_ID/avaliacao/ficha" "$ORI" '{"criterios":{"DESEMPENHO":4,"RIGOR_INICIATIVA":4,"DOMINIO_TECNICO":4,"TRABALHO_EQUIPA":4,"ASSIDUIDADE":4,"PONTUALIDADE":4,"RELACOES_HUMANAS":4,"RESPONSABILIDADE":4}}'
passo "o orientador transcreve a ficha" 200
pedido POST "/estagios/$ES_ID/avaliacao/ficha/submeter" "$ORI"
passo "submete a ficha sem PDF à parte (horas declaradas)" 200 "float(d['horasTotal']) == 120 and not d['foraDoPrazo']"
json PUT "/estagios/$ES_ID/avaliacao/classificacao" "$ORI" '{"criterios":{"A":14,"B":14,"C":14,"D":14,"E":14,"F":14,"G":14},"parecer":"Relatório claro, com a ficha da empresa e as horas declaradas."}'
passo "o orientador classifica a)–g)" 200
pedido POST "/estagios/$ES_ID/avaliacao/fechar" "$ORI"
passo "fecha com a nota (h = 16)" 200 "d['resultado'] == 'APROVADO' and float(d['notaFinal']) == 14.3"
pedido GET "/estagios/$ES_ID/avaliacao" "$EST"; passo "o estudante vê a nota" 200 "float(d['notaFinal']) == 14.3"
json POST "/estagios/$ES_ID/registos" "$EST" '{"data":"2026-10-20","atividades":"Atividades do dia no escritório.","horas":8}'
passo "o diário está fechado" 422 "'não tem acompanhamento' in d['mensagem']"

# ---------- resultado ----------
echo
if [ $FALHAS = 0 ]; then echo "TODOS OS PASSOS OK"; exit 0
else echo "$FALHAS PASSO(S) FALHARAM"; tail -40 "$LOG" | grep -E "ERROR|Exception" | head -10; exit 1; fi

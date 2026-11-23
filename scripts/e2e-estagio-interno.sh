#!/usr/bin/env bash
# Estágio interno com o plano do curso (spec 2026-11-23) contra uma base temporária.
# Cria a base gestao_estagios_e2e_interno, arranca a aplicação na porta 8090,
# corre o percurso e apaga tudo no fim (também em caso de erro).
# Uso: bash scripts/e2e-estagio-interno.sh
set -uo pipefail
cd "$(dirname "$0")/.."

getv() { grep -E "^$1=" .env | head -1 | cut -d= -f2-; }
export PGPASSWORD="$(getv DB_PASSWORD)"
DB_H=$(getv DB_HOST); DB_P=$(getv DB_PORT); DB_U=$(getv DB_USER)
BASE=gestao_estagios_e2e_interno
PORTA=8090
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
json POST /cursos "$COORD" '{"nome":"Engenharia Informática e Sistemas de Informação","sigla":"EISI"}'
passo "a coordenação cria o curso EISI" 201
CURSO=$(campo "d['id']")
json POST /estudantes "$COORD" "{\"nomeCompleto\":\"Ana Estudante\",\"email\":\"ana@insutec.ao\",\"numeroEstudante\":\"INF501\",\"cursoId\":$CURSO}"
E_ID=$(campo "d['id']"); TMPE=$(campo "d['senhaTemporaria']")
login INF501 "$TMPE"; EST=$(trocar_senha "$(campo "d['token']")" "$TMPE" "$SENHA")

# ---------- plano do curso ----------
PLANO='{"modulos":[
 {"nome":"Introdução e ambientação","horas":4,"atividades":[{"titulo":"Conhecer a equipa e as regras"}]},
 {"nome":"Suporte técnico e infraestrutura","horas":16,"atividades":[{"titulo":"Inventário"},{"titulo":"Help desk"}]},
 {"nome":"Desenvolvimento de software","horas":20,"atividades":[]},
 {"nome":"Análise de sistemas e BD","horas":16,"atividades":[]},
 {"nome":"Gestão de projetos e TI","horas":12,"atividades":[]},
 {"nome":"Segurança da informação","horas":8,"atividades":[]},
 {"nome":"Avaliação final e relatório","horas":4,"atividades":[]}]}'
json PUT "/cursos/$CURSO/plano" "$EST" "$PLANO"; passo "o estudante não grava o plano do curso" 403
json PUT "/cursos/$CURSO/plano" "$COORD" "$PLANO"
passo "a coordenação grava o plano EISI (80 h)" 200 "float(d['totalHoras']) == 80 and len(d['modulos']) == 7"

# ---------- previsão e criação ----------
json POST /estagios/internos/previsao "$COORD" "{\"estudanteId\":$E_ID,\"dataInicio\":\"2027-02-01\",\"diasTrabalho\":[\"MONDAY\",\"TUESDAY\",\"WEDNESDAY\",\"THURSDAY\",\"FRIDAY\"],\"horaEntrada\":\"08:00\",\"horaSaida\":\"15:00\",\"pausaMinutos\":60}"
passo "a previsão propõe 18/02 (80 h a 6 h por dia)" 200 "d['dataFimProposta'] == '2027-02-18' and float(d['horasPlano']) == 80"
interno() {  # interno FIM
  json POST /estagios/internos "$COORD" "{\"estudanteId\":$E_ID,\"orientadorId\":$O_ID,\"setor\":\"Departamento de Informática\",\"horario\":{\"dataInicio\":\"2027-02-01\",\"dataFim\":\"$1\",\"diasTrabalho\":[\"MONDAY\",\"TUESDAY\",\"WEDNESDAY\",\"THURSDAY\",\"FRIDAY\"],\"horaEntrada\":\"08:00\",\"horaSaida\":\"15:00\",\"pausaMinutos\":60,\"modalidade\":\"PRESENCIAL\",\"local\":{\"latitude\":-8.8383,\"longitude\":13.2344,\"raioMetros\":200}}}"
}
interno 2027-02-17; passo "antes do fim do plano dá 422" 422 "'só terminam a 18/02' in d['mensagem']"
interno 2027-02-18; passo "a coordenação cria o estágio interno" 201 "d['interno'] and not d['externo'] and d['setor'] == 'Departamento de Informática' and d['pendencias'] == []"
ES_ID=$(campo "d['id']")
pedido GET "/estagios/$ES_ID" "$EST"
passo "o estudante vê o estágio no INSUTEC" 200 "d['interno'] and d['empresa']['nome'] == 'INSUTEC' and d['fimDoPlano'] == '2027-02-18'"
pedido GET "/estagios/$ES_ID/plano" "$ORI"
passo "o plano tem os 7 módulos com as horas" 200 "[float(f['horas']) for f in d['fases']] == [4, 16, 20, 16, 12, 8, 4]"
pedido GET "/estagios/$ES_ID/atividades" "$ORI"
passo "os prazos saem das horas (help desk a 04/02)" 200 "[a['prazo'] for a in d if a['titulo'] == 'Help desk'] == ['2027-02-04']"
pedido GET /empresas "$COORD"; passo "o INSUTEC não aparece nas empresas" 200 "all(e['nome'] != 'INSUTEC' for e in d['content'])"
pedido GET /notificacoes "$EST"; passo "o estudante foi avisado" 200 "any(n['tipo'] == 'ESTAGIO_INTERNO' for n in d['content'])"
pedido GET /notificacoes "$ORI"; passo "o professor foi avisado" 200 "any(n['tipo'] == 'ORIENTADOR_ATRIBUIDO' for n in d['content'])"

# ---------- o professor acompanha ----------
json PATCH "/estagios/$ES_ID/horario" "$ORI" '{"horaEntrada":"08:00","horaSaida":"12:00","pausaMinutos":60}'
passo "o professor muda o horário em preparação (4 h por dia)" 200 "d['horaSaida'] == '12:00:00'"
pedido GET "/estagios/$ES_ID/atividades" "$ORI"
passo "os prazos acompanham (help desk a 05/02)" 200 "[a['prazo'] for a in d if a['titulo'] == 'Help desk'] == ['2027-02-05']"
json PATCH "/estagios/$ES_ID/acompanhamento" "$ORI" '{"dias":["MONDAY"],"inicio":"17:00","fim":"18:00"}'
passo "no interno não há sessões de acompanhamento" 404

# ---------- ficha (estágio terminado à mão: o relógio não anda no e2e) ----------
psql -q -h "$DB_H" -p "$DB_P" -U "$DB_U" -d "$BASE" -c "update estagio set estado = 'CONCLUIDO', inicio_efetivo = data_inicio where id = $ES_ID" \
  -c "insert into avaliacao (estagio_id, estado, criada_em) values ($ES_ID, 'EM_CURSO', now())" >/dev/null
json PUT "/estagios/$ES_ID/avaliacao/ficha" "$ORI" '{"criterios":{"DESEMPENHO":4,"RIGOR_INICIATIVA":4,"DOMINIO_TECNICO":4,"TRABALHO_EQUIPA":5,"ASSIDUIDADE":5,"PONTUALIDADE":4,"RELACOES_HUMANAS":4,"RESPONSABILIDADE":4},"dadosEmpresa":{"tipo":"PUBLICA","setorAtividade":"Outro","localidade":"Benguela"}}'
passo "o professor preenche a ficha" 200 "d['setorAtividade'] == 'Departamento de Informática' and d['interno'] and d['localidade'] == 'Luanda'"
pedido POST "/estagios/$ES_ID/avaliacao/ficha/submeter" "$ORI"
passo "submete sem PDF" 200 "d['submetidaEm'] is not None"

# ---------- resultado ----------
echo
if [ $FALHAS = 0 ]; then echo "TODOS OS PASSOS OK"; exit 0
else echo "$FALHAS PASSO(S) FALHARAM"; tail -40 "$LOG" | grep -E "ERROR|Exception" | head -10; exit 1; fi

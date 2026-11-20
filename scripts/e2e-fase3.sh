#!/usr/bin/env bash
# Percurso completo da Fase 3 (compatibilidade e recomendações) contra uma base temporária.
# Arranca o serviço Python (../gestao-estagios-ia) na porta 8098 e a aplicação na 8099,
# corre o percurso, depois desliga o Python e confirma que nada falha. Limpa tudo no fim.
# Uso: bash scripts/e2e-fase3.sh
set -uo pipefail
cd "$(dirname "$0")/.."

getv() { grep -E "^$1=" .env | head -1 | cut -d= -f2-; }
export PGPASSWORD="$(getv DB_PASSWORD)"
DB_H=$(getv DB_HOST); DB_P=$(getv DB_PORT); DB_U=$(getv DB_USER)
BASE=gestao_estagios_e2e
PORTA=8099
PORTA_IA=8098
CHAVE_IA=e2e-chave
VENV="${VENV:-$HOME/Projetos/Python_projects/.venv}"
API="http://localhost:$PORTA/api"
TMP=$(mktemp -d)
LOG="$TMP/app.log"
LOG_IA="$TMP/ia.log"
R="$TMP/resposta"
FALHAS=0
PID=""
PID_IA=""

limpar() {
  [ -n "$PID" ] && kill "$PID" 2>/dev/null && wait "$PID" 2>/dev/null
  [ -n "$PID_IA" ] && kill "$PID_IA" 2>/dev/null && wait "$PID_IA" 2>/dev/null
  psql -q -h "$DB_H" -p "$DB_P" -U "$DB_U" -d postgres -c "drop database if exists $BASE" >/dev/null 2>&1
  rm -rf "$TMP"
}
trap limpar EXIT

# ---------- utilitários ----------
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
  else echo "FALHOU  $nome: código $C (esperado $esperado) $(head -c 400 "$R")"; FALHAS=$((FALHAS+1)); fi
}
verifica() {  # verifica NOME CONDICAO_BASH
  if eval "$2"; then echo "OK      $1"; else echo "FALHOU  $1"; FALHAS=$((FALHAS+1)); fi
}

login() { json POST /auth/login "" "{\"identificador\":\"$1\",\"senha\":\"$2\"}"; }
trocar_senha() {
  json POST /auth/alterar-senha "$1" "{\"senhaAtual\":\"$2\",\"novaSenha\":\"$3\"}"
  campo "d['token']"
}
sql() { psql -q -At -h "$DB_H" -p "$DB_P" -U "$DB_U" -d "$BASE" -c "$1"; }
DAQUI() { TZ=Africa/Luanda date -d "+$1 days" +%F; }

esperar_vetores() {  # espera até não haver vetores pendentes (máx. 90 s)
  for _ in $(seq 1 90); do
    pedido GET /ia/estado "$ADMIN"
    [ "$(campo "d['vetores']['PENDENTE']")" = "0" ] && return 0
    sleep 1
  done
  return 1
}

# ---------- arranque ----------
psql -q -h "$DB_H" -p "$DB_P" -U "$DB_U" -d postgres \
  -c "drop database if exists $BASE" -c "create database $BASE" >/dev/null 2>&1
./mvnw -o -q package -DskipTests || { echo "A compilação falhou"; exit 1; }

( cd ../gestao-estagios-ia && IA_CHAVE_SERVICO=$CHAVE_IA exec "$VENV/bin/uvicorn" app.main:app \
    --host 127.0.0.1 --port $PORTA_IA ) >"$LOG_IA" 2>&1 &
PID_IA=$!

# ADMIN inicial do teste com uma senha forte própria (não depende do .env; spec senhas fortes 2026-11-20).
BOOT_SENHA='ArranqueE2e#Kz27'
STORAGE_DIR="$TMP/storage" java -jar target/gestao-estagios-0.0.1-SNAPSHOT.jar --spring.mail.host= \
  --app.bootstrap-admin.senha="$BOOT_SENHA" \
  --server.port=$PORTA --spring.datasource.url="jdbc:postgresql://$DB_H:$DB_P/$BASE" \
  --app.seguranca.limite-ip-por-minuto=1000 \
  --app.ia.url=http://127.0.0.1:$PORTA_IA --app.ia.chave=$CHAVE_IA --app.ia.intervalo-ms=1000 >"$LOG" 2>&1 &
PID=$!
for _ in $(seq 1 60); do
  grep -qE "Conta inicial de administrador criada|APPLICATION FAILED" "$LOG" && break; sleep 1
done
# O admin inicial é criado logo depois de "Started": esperar por ele evita um 401 no primeiro login.
grep -q "Conta inicial de administrador criada" "$LOG" || { echo "A aplicação não arrancou"; tail -30 "$LOG"; exit 1; }
for _ in $(seq 1 120); do
  curl -s "http://127.0.0.1:$PORTA_IA/v1/saude" >/dev/null && break; sleep 1
done
curl -s "http://127.0.0.1:$PORTA_IA/v1/saude" >/dev/null || { echo "O serviço de IA não arrancou"; tail -20 "$LOG_IA"; exit 1; }

SENHA="SenhaForte#2026"

# ---------- preparação ----------
login "$(getv BOOTSTRAP_ADMIN_EMAIL)" "$BOOT_SENHA"
ADMIN=$(trocar_senha "$(campo "d['token']")" "$BOOT_SENHA" "$SENHA")
json POST /usuarios/instituicao "$ADMIN" '{"nomeCompleto":"Coordenação","email":"coord@insutec.ao"}'; TMPC=$(campo "d['senhaTemporaria']")
login coord@insutec.ao "$TMPC"; COORD=$(trocar_senha "$(campo "d['token']")" "$TMPC" "$SENHA")

json POST /cursos "$COORD" '{"nome":"Engenharia Informática","sigla":"EI"}'; CURSO_EI=$(campo "d['id']")
json POST /cursos "$COORD" '{"nome":"Enfermagem","sigla":"ENF"}'; CURSO_ENF=$(campo "d['id']")

criar_estudante() {  # criar_estudante NUMERO EMAIL CURSO -> imprime "id token"
  json POST /estudantes "$COORD" "{\"nomeCompleto\":\"Estudante $1\",\"email\":\"$2\",\"numeroEstudante\":\"$1\",\"cursoId\":$3,\"anoCurricular\":4}"
  local id tmp tok; id=$(campo "d['id']"); tmp=$(campo "d['senhaTemporaria']")
  login "$1" "$tmp"; tok=$(trocar_senha "$(campo "d['token']")" "$tmp" "$SENHA")
  echo "$id $tok"
}
read EA_ID EA < <(criar_estudante INF001 a@insutec.ao "$CURSO_EI")
read EB_ID EB < <(criar_estudante ENF001 b@insutec.ao "$CURSO_ENF")

json PUT /estudantes/me/perfil "$EA" '{"resumo":"Programador backend em Java e Spring Boot, com APIs REST e PostgreSQL.","localizacao":"Luanda","disponibilidade":"PRESENCIAL","idiomas":[{"idioma":"Inglês","nivel":"AVANCADO"}]}'
passo "estudante Java grava o perfil" 200 "d['aceitaDeslocar'] == False"
json PUT /estudantes/me/competencias "$EA" '{"competencias":[{"nome":"Java","nivel":4},{"nome":"SQL","nivel":3},{"nome":"Spring Boot","nivel":3}]}'
python3 scripts/gerar-cv-pdf.py "$TMP/cv.pdf" "Joao Programador - Estagiario de desenvolvimento de software" \
  "Projetos: sistema de gestao de estagios em Java 21, Spring Boot e PostgreSQL" \
  "Experiencia com APIs REST, testes automatizados com JUnit e controlo de versoes com Git"
pedido POST /estudantes/me/cv "$EA" -F "ficheiro=@$TMP/cv.pdf;type=application/pdf"
passo "estudante Java envia CV com texto" 201

json PUT /estudantes/me/perfil "$EB" '{"resumo":"Estudante de enfermagem com estágio em cuidados intensivos e saúde pública.","localizacao":"Benguela","disponibilidade":"PRESENCIAL"}'
json PUT /estudantes/me/competencias "$EB" '{"competencias":[{"nome":"Cuidados de enfermagem","nivel":4},{"nome":"Primeiros socorros","nivel":4}]}'

id_competencia() { pedido GET "/competencias?termo=$1" "$EA"; campo "[c['id'] for c in d if c['nome'] == '$2'][0]"; }
C_JAVA=$(id_competencia java Java); C_SQL=$(id_competencia sql SQL); C_SPRING=$(id_competencia spring "Spring Boot")
C_ENF=$(id_competencia cuidados "Cuidados de enfermagem")

criar_empresa() {  # criar_empresa NIF EMAIL -> imprime token
  json POST /empresas "" "{\"nome\":\"Empresa $1\",\"nif\":\"$1\",\"emailContacto\":\"$2\"}"
  local id tok; id=$(campo "d['id']")
  pedido POST "/empresas/$id/aprovar" "$ADMIN"; tok=$(campo "d['linkAtivacao'].split('token=')[1]")
  json POST /empresas/ativar-conta "" "{\"token\":\"$tok\",\"definirSenha\":\"$SENHA\"}"
  login "$2" "$SENHA"; campo "d['token']"
}
EX=$(criar_empresa 5417000101 rh@empresax.ao)
EY=$(criar_empresa 5417000102 rh@empresay.ao)

json POST /vagas "$EX" "{\"titulo\":\"Estágio de desenvolvimento backend Java\",\"descricao\":\"Desenvolvimento de APIs REST com Java e Spring Boot sobre PostgreSQL.\",\"requisitos\":\"Finalista de Engenharia Informática.\",\"areaFormacao\":\"Informática\",\"modalidade\":\"PRESENCIAL\",\"localizacao\":\"Talatona, Luanda, Angola\",\"numeroVagas\":1,\"dataLimiteCandidatura\":\"$(DAQUI 20)\"}"
VJ=$(campo "d['id']")
json PUT "/vagas/$VJ/competencias" "$EX" "{\"competencias\":[{\"competenciaId\":$C_JAVA,\"obrigatoria\":true,\"nivelMinimo\":3},{\"competenciaId\":$C_SQL,\"obrigatoria\":true,\"nivelMinimo\":3},{\"competenciaId\":$C_SPRING,\"obrigatoria\":false,\"nivelMinimo\":2}]}"
passo "empresa define competências da vaga" 200 "len(d) == 3 and d[0]['nome'] == 'Java'"
json PUT "/vagas/$VJ/competencias" "$EX" "{\"competencias\":[{\"competenciaId\":$C_JAVA,\"obrigatoria\":true,\"nivelMinimo\":3},{\"competenciaId\":$C_JAVA,\"obrigatoria\":false,\"nivelMinimo\":2}]}"
passo "competência repetida dá 422" 422 "d['mensagem'] == 'Competência repetida: Java.'"
json PUT "/vagas/$VJ/competencias" "$EY" '{"competencias":[]}'
passo "outra empresa não altera a vaga (404)" 404
json PUT "/vagas/$VJ/cursos-alvo" "$EX" "{\"cursoIds\":[$CURSO_EI]}"
passo "empresa define cursos-alvo" 200 "d[0]['nome'] == 'Engenharia Informática'"
pedido PATCH "/vagas/$VJ/publicar" "$EX"
pedido GET "/vagas/$VJ" "$EA"
passo "vaga mostra competências e cursos-alvo" 200 "len(d['competencias']) == 3 and d['cursosAlvo'][0]['id'] == $CURSO_EI"

json POST /vagas "$EX" "{\"titulo\":\"Estágio de enfermagem hospitalar\",\"descricao\":\"Apoio à equipa de enfermagem nos cuidados aos doentes internados.\",\"areaFormacao\":\"Saúde\",\"modalidade\":\"PRESENCIAL\",\"localizacao\":\"Benguela\",\"numeroVagas\":1,\"dataLimiteCandidatura\":\"$(DAQUI 20)\"}"
VE=$(campo "d['id']")
json PUT "/vagas/$VE/competencias" "$EX" "{\"competencias\":[{\"competenciaId\":$C_ENF,\"obrigatoria\":true,\"nivelMinimo\":3}]}"
pedido PATCH "/vagas/$VE/publicar" "$EX"

# ---------- vetores em segundo plano ----------
esperar_vetores; verifica "vetores calculados em segundo plano" "[ $? = 0 ]"
pedido GET /ia/estado "$ADMIN"
passo "estado da IA: disponível e sem erros" 200 "d['servico'] == 'DISPONIVEL' and d['ligada'] and d['vetores']['ERRO'] == 0 and d['vetores']['ATUALIZADO'] >= 8"
verifica "texto do CV extraído pelo Python" "[ \"$(sql "select cv_texto_legivel from estudante where usuario_id=$EA_ID")\" = t ]"

# ---------- recomendações e compatibilidade ----------
pedido GET /vagas/recomendadas "$EA"
passo "recomendações do estudante Java: vaga Java primeiro" 200 "d['estado'] == 'PRONTO' and d['total'] == 2 and d['itens'][0]['vaga']['id'] == $VJ"
passo "vaga Java mais compatível do que a de enfermagem" 200 "d['itens'][0]['compatibilidade']['compatibilidade'] > d['itens'][1]['compatibilidade']['compatibilidade']"
pedido GET /vagas/recomendadas "$EB"
passo "recomendações do estudante de enfermagem: vaga de enfermagem primeiro" 200 "d['itens'][0]['vaga']['id'] == $VE"
pedido GET "/vagas/recomendadas?size=51" "$EA"; passo "tamanho de página acima de 50 dá 400" 400

pedido GET "/vagas/$VJ/compatibilidade" "$EA"
passo "detalhe com os 4 componentes" 200 "[c['chave'] for c in d['componentes']] == ['SEMANTICA','COMPETENCIAS','ACADEMICO','PREFERENCIAS'] and d['estado'] == 'CALCULADA'"
passo "competências: todas e acima do nível" 200 "d['componentes'][1]['percentagem'] == 100 and d['componentes'][1]['detalhe']['obrigatorias']['total'] == 2"
passo "académico: curso entre os cursos-alvo" 200 "d['componentes'][2]['percentagem'] == 100"
passo "preferências: presencial em Luanda" 200 "d['componentes'][3]['percentagem'] == 100"
passo "explicação para o estudante na 2.ª pessoa" 200 "d['componentes'][0]['explicacao'].startswith('O teu perfil')"
pedido GET "/vagas/$VJ/compatibilidade" "$EX"; passo "empresa não usa a rota do estudante (403)" 403

# ---------- candidaturas ordenadas ----------
json POST "/vagas/$VJ/candidaturas" "$EB" '{}'; passo "estudante de enfermagem candidata-se à vaga Java" 201 "d['compatibilidade'] is not None"; CB=$(campo "d['id']")
json POST "/vagas/$VJ/candidaturas" "$EA" '{}'; passo "candidatura grava a compatibilidade" 201 "d['compatibilidade'] is not None"; CA=$(campo "d['id']")
pedido GET "/candidaturas/empresa?vagaId=$VJ&ordenar=compatibilidade" "$EX"
passo "empresa vê os candidatos por compatibilidade" 200 "[c['id'] for c in d['content']] == [$CA, $CB]"
pedido GET "/candidaturas/empresa?ordenar=xpto" "$EX"
passo "ordenação inválida dá 400" 400 "d['mensagem'] == 'Ordenação inválida. Utilize compatibilidade.'"
pedido GET "/candidaturas/$CA/compatibilidade" "$EX"
passo "empresa vê o detalhe na 3.ª pessoa" 200 "d['componentes'][0]['explicacao'].startswith('O perfil do estudante')"
pedido GET "/candidaturas/$CA/compatibilidade" "$EY"; passo "outra empresa não vê (404)" 404
pedido GET "/candidaturas/$CB/compatibilidade" "$EA"; passo "outro estudante não vê (404)" 404
pedido GET /vagas/recomendadas "$EA"
passo "vaga a que já se candidatou sai das recomendações" 200 "d['total'] == 1 and d['itens'][0]['vaga']['id'] == $VE"

# ---------- recalcular ----------
pedido POST /ia/recalcular "$COORD"; passo "só o administrador recalcula (403)" 403
pedido POST /ia/recalcular "$ADMIN"; passo "administrador recalcula tudo" 202 "d['marcados'] >= 8"
esperar_vetores; verifica "recálculo concluído" "[ $? = 0 ]"
pedido GET "/candidaturas/empresa?vagaId=$VJ&ordenar=compatibilidade" "$EX"
passo "ordem mantém-se depois do recálculo" 200 "[c['id'] for c in d['content']] == [$CA, $CB]"

# ---------- trocar o CV depois de extraído ----------
python3 scripts/gerar-cv-pdf.py "$TMP/cv2.pdf" "Novo CV: desenvolvimento web com Java, Spring Boot, Angular e PostgreSQL" \
  "Projeto final: plataforma de gestao de estagios com recomendacoes por inteligencia artificial"
pedido POST /estudantes/me/cv "$EA" -F "ficheiro=@$TMP/cv2.pdf;type=application/pdf"
passo "trocar o CV depois de extraído" 201
esperar_vetores; verifica "texto do novo CV extraído" "[ \"$(sql "select position('Angular' in cv_texto) > 0 from estudante where usuario_id=$EA_ID")\" = t ]"
pedido DELETE /estudantes/me/cv "$EA"; passo "apagar o CV depois de extraído" 204
esperar_vetores; verifica "texto do CV apagado" "[ -z \"$(sql "select cv_texto from estudante where usuario_id=$EA_ID")\" ]"

# ---------- Python desligado ----------
kill "$PID_IA" 2>/dev/null; wait "$PID_IA" 2>/dev/null; PID_IA=""
json PUT /estudantes/me/perfil "$EA" '{"resumo":"Programador backend Java.","localizacao":"Luanda","disponibilidade":"REMOTO","aceitaDeslocar":true}'
passo "perfil grava com o Python desligado" 200 "d['aceitaDeslocar'] == True"
sleep 4
pedido GET /ia/estado "$ADMIN"
passo "estado da IA: indisponível, vetor pendente" 200 "d['servico'] == 'INDISPONIVEL' and d['vetores']['PENDENTE'] >= 1"
pedido GET /vagas/recomendadas "$EA"
passo "recomendações ficam a calcular" 200 "d['estado'] == 'A_CALCULAR' and d['itens'] == []"
pedido GET "/vagas/$VE/compatibilidade" "$EA"
passo "detalhe fica a calcular" 200 "d['estado'] == 'A_CALCULAR' and d['compatibilidade'] is None"
verifica "Python em baixo não conta tentativas" "[ \"$(sql "select count(*) from vetor_ia where tentativas > 0 or estado = 'ERRO'")\" = 0 ]"
pedido GET "/candidaturas/$CA" "$EX"; passo "candidatura continua a abrir" 200 "d['compatibilidade'] is not None"
sql "update vetor_ia set modelo = 'modelo-antigo' where tipo = 'VAGA' and entidade_id = $VE" >/dev/null
pedido GET "/vagas/recomendadas" "$EB"; passo "recomendações ignoram vetores de outro modelo" 200 "all(i['vaga']['id'] != $VE for i in d['itens'])"
sleep 2
verifica "vetor de outro modelo volta a pendente" "[ \"$(sql "select estado from vetor_ia where tipo = 'VAGA' and entidade_id = $VE")\" = PENDENTE ]"

echo "---"
if [ $FALHAS = 0 ]; then echo "TODOS OS PASSOS OK"; else echo "$FALHAS PASSO(S) FALHARAM"; fi
[ $FALHAS = 0 ]

#!/usr/bin/env bash
# Enche uma base de TESTE com dados de demonstração, através da aplicação que já está a correr.
#   - coordenação, orientador, 2 estudantes (Ana e Bruno), empresa ativa com supervisor e 2 vagas;
#   - Ana: candidatura confirmada → estágio em curso há 2 semanas, com dias registados, plano de atividades e observação;
#   - Bruno: documentos validados e uma candidatura submetida.
# As senhas ficam em ~/gestao-estagios-demo-credenciais.txt (fora do git).
#
# Uso (com a app a correr contra a base de teste):
#   bash scripts/demo-dados.sh                      # base gestao_estagios_fase5, API em localhost:8080
#   DEMO_ADMIN_SENHA='a sua senha' bash scripts/demo-dados.sh   # se já trocou a senha do admin
#   DEMO_BASE=outra_base DEMO_API=http://... bash scripts/demo-dados.sh
# A senha do admin nunca é escrita no ficheiro de credenciais.
# A aplicação tem de correr com o email desligado (--spring.mail.host=), para as senhas virem na resposta.
set -uo pipefail
cd "$(dirname "$0")/.."

getv() { grep -E "^$1=" .env | head -1 | cut -d= -f2-; }
export PGPASSWORD="$(getv DB_PASSWORD)"
DB_H=$(getv DB_HOST); DB_P=$(getv DB_PORT); DB_U=$(getv DB_USER)
BASE=${DEMO_BASE:-gestao_estagios_fase5}
API=${DEMO_API:-http://localhost:8080}/api
CRED=~/gestao-estagios-demo-credenciais.txt
TMP=$(mktemp -d); R="$TMP/resposta"; trap 'rm -rf "$TMP"' EXIT

if [ "$BASE" = "gestao_estagios" ]; then
  echo "Recuso encher a base de desenvolvimento (gestao_estagios). Use uma base de teste."; exit 1
fi

pedido() {
  local metodo=$1 caminho=$2 token=$3; shift 3
  local auth=(); [ -n "$token" ] && auth=(-H "Authorization: Bearer $token")
  C=$(curl -s -o "$R" -w "%{http_code}" -X "$metodo" "${auth[@]}" "$@" "$API$caminho")
}
json() { pedido "$1" "$2" "$3" -H "Content-Type: application/json" -d "$4"; }
campo() { python3 -c "import json,sys; d=json.load(open('$R')); print(eval(sys.argv[1], {'d': d}))" "$1"; }
exigir() {  # exigir CODIGO DESCRICAO — pára se a API não respondeu como esperado
  if [ "$C" != "$1" ]; then echo "ERRO em '$2': código $C — $(head -c 300 "$R")"; exit 1; fi
  echo "ok  $2"
}
login() { json POST /auth/login "" "{\"identificador\":\"$1\",\"senha\":\"$2\"}"; }
entrar_com_troca() {  # entrar_com_troca IDENTIFICADOR SENHA_TEMPORARIA NOVA -> imprime token
  login "$1" "$2"; local tok; tok=$(campo "d['token']")
  json POST /auth/alterar-senha "$tok" "{\"senhaAtual\":\"$2\",\"novaSenha\":\"$3\"}"
  campo "d['token']"
}
sql() { psql -q -At -h "$DB_H" -p "$DB_P" -U "$DB_U" -d "$BASE" -c "$1"; }
DIA() { TZ=Africa/Luanda date -d "$1 days" +%F; }
printf '%%PDF-1.4\n1 0 obj<</Type/Catalog/Pages 2 0 R>>endobj\n2 0 obj<</Type/Pages/Kids[3 0 R]/Count 1>>endobj\n3 0 obj<</Type/Page/Parent 2 0 R/MediaBox[0 0 612 792]>>endobj\ntrailer<</Root 1 0 R>>\n%%%%EOF\n' > "$TMP/doc.pdf"

curl -s -m5 "${API%/api}/actuator/health" | grep -q UP || { echo "A aplicação não está a responder em ${API%/api}."; exit 1; }
if [ "$(sql "select count(*) from usuario where email = 'coord.demo@insutec.ao'")" != 0 ]; then
  echo "Os dados de demonstração já existem nesta base (veja $CRED)."; exit 0
fi

S_ADMIN='Demo#Admin2026'; S_COORD='Demo#Coord2026'; S_ORI='Demo#Orientador26'
S_ANA='Demo#Ana2026'; S_BRUNO='Demo#Bruno2026'; S_EMP='Demo#Empresa2026'; S_SUP='Demo#Supervisor26'

# ---------- admin ----------
# Com DEMO_ADMIN_SENHA usa a senha atual do admin; sem ela, só funciona numa base nova
# (primeiro acesso com a senha do .env, que é trocada pela de demonstração).
ADMIN_EMAIL=$(getv BOOTSTRAP_ADMIN_EMAIL)
if [ -n "${DEMO_ADMIN_SENHA:-}" ]; then
  login "$ADMIN_EMAIL" "$DEMO_ADMIN_SENHA"; exigir 200 "admin entra"; ADMIN=$(campo "d['token']")
  NOTA_ADMIN="(a senha que definiu)"
else
  login "$ADMIN_EMAIL" "$(getv BOOTSTRAP_ADMIN_SENHA)"
  if [ "$C" != 200 ]; then
    echo "Não consegui entrar como admin com a senha inicial do .env (provavelmente já foi trocada)."
    echo "Corra de novo com: DEMO_ADMIN_SENHA='a senha atual do admin' bash scripts/demo-dados.sh"
    exit 1
  fi
  ADMIN=$(entrar_com_troca "$ADMIN_EMAIL" "$(getv BOOTSTRAP_ADMIN_SENHA)" "$S_ADMIN")
  NOTA_ADMIN="$S_ADMIN"
fi
echo "ok  admin"

# ---------- coordenação, tipos de documento, orientador ----------
json POST /usuarios/instituicao "$ADMIN" '{"nomeCompleto":"Coordenação de Estágios (demo)","email":"coord.demo@insutec.ao"}'
exigir 201 "conta da coordenação"; TMPC=$(campo "d['senhaTemporaria']")
if [ "$TMPC" = "None" ]; then
  echo "A senha foi enviada por email e não veio na resposta. Arranque a aplicação com o email desligado"
  echo "(--spring.mail.host= ou MAIL_HOST vazio) para usar este script."; exit 1
fi
COORD=$(entrar_com_troca coord.demo@insutec.ao "$TMPC" "$S_COORD")
json POST /tipos-documento "$COORD" '{"nome":"Declaração de frequência","obrigatorio":true,"visivelParaEmpresa":true}'; exigir 201 "tipo: declaração de frequência"; T_FREQ=$(campo "d['id']")
json POST /tipos-documento "$COORD" '{"nome":"Declaração com notas","obrigatorio":true}'; exigir 201 "tipo: declaração com notas"; T_NOTAS=$(campo "d['id']")
json POST /orientadores "$COORD" '{"nomeCompleto":"Prof. João Orientador","email":"orientador.demo@insutec.ao","departamento":"Informática"}'
exigir 201 "orientador"; O_ID=$(campo "d['id']"); TMPO=$(campo "d['senhaTemporaria']")
ORI=$(entrar_com_troca orientador.demo@insutec.ao "$TMPO" "$S_ORI")

# ---------- estudantes ----------
criar_estudante() {  # NUMERO EMAIL NOME SENHA -> imprime "id token"
  json POST /estudantes "$COORD" "{\"nomeCompleto\":\"$3\",\"email\":\"$2\",\"numeroEstudante\":\"$1\"}" >/dev/null
  local id tmp tok; id=$(campo "d['id']"); tmp=$(campo "d['senhaTemporaria']")
  tok=$(entrar_com_troca "$1" "$tmp" "$4"); echo "$id $tok"
}
read ANA_ID ANA < <(criar_estudante INF2026D01 ana.demo@insutec.ao "Ana Demonstração" "$S_ANA"); echo "ok  estudante Ana"
read BRUNO_ID BRUNO < <(criar_estudante INF2026D02 bruno.demo@insutec.ao "Bruno Demonstração" "$S_BRUNO"); echo "ok  estudante Bruno"
for tok in "$ANA" "$BRUNO"; do
  for t in "$T_FREQ" "$T_NOTAS"; do pedido POST "/estudantes/me/documentos/$t" "$tok" -F "ficheiro=@$TMP/doc.pdf;type=application/pdf"; done
done
pedido GET "/documentos/pendentes?size=50" "$COORD"
LISTA=$(python3 -c "import json; d=json.load(open('$R')); print(json.dumps([{'id': x['id'], 'ficheiroId': x['ficheiroId']} for x in d['content']]))")
json POST /documentos/validar "$COORD" "{\"documentos\":$LISTA}"; exigir 200 "documentos validados"

# ---------- empresa, supervisor, vagas ----------
json POST /empresas "" '{"nome":"Tech Angola (demo)","nif":"5417009901","emailContacto":"rh.demo@techangola.ao"}'; exigir 201 "registo da empresa"; EMP_ID=$(campo "d['id']")
pedido POST "/empresas/$EMP_ID/aprovar" "$ADMIN"; exigir 200 "empresa aprovada"; TOKEN_ATIV=$(campo "d['linkAtivacao'].split('token=')[1]")
json POST /empresas/ativar-conta "" "{\"token\":\"$TOKEN_ATIV\",\"definirSenha\":\"$S_EMP\"}"
login rh.demo@techangola.ao "$S_EMP"; exigir 200 "empresa entra"; EMP=$(campo "d['token']")
json POST /empresas/me/supervisores "$EMP" '{"nomeCompleto":"Carla Supervisora","email":"supervisor.demo@techangola.ao","cargo":"Engenheira de Software"}'
exigir 201 "supervisor"; S_ID=$(campo "d['id']"); TMPS=$(campo "d['senhaTemporaria']")
SUP=$(entrar_com_troca supervisor.demo@techangola.ao "$TMPS" "$S_SUP")
criar_vaga() {  # TITULO -> imprime id
  json POST /vagas "$EMP" "{\"titulo\":\"$1\",\"descricao\":\"Estágio na equipa de desenvolvimento.\",\"areaFormacao\":\"Informática\",\"modalidade\":\"HIBRIDO\",\"numeroVagas\":1,\"dataLimiteCandidatura\":\"$(DIA +30)\"}" >/dev/null
  local id; id=$(campo "d['id']"); pedido PATCH "/vagas/$id/publicar" "$EMP"; echo "$id"
}
V1=$(criar_vaga "Estágio em Desenvolvimento Backend (Java)"); echo "ok  vaga backend"
V2=$(criar_vaga "Estágio em Desenvolvimento Frontend (Angular)"); echo "ok  vaga frontend"

# ---------- Ana: candidatura confirmada → estágio ----------
json POST "/vagas/$V1/candidaturas" "$ANA" '{"mensagem":"Tenho muito interesse em backend."}'; exigir 201 "Ana candidata-se"; CA=$(campo "d['id']")
json PUT "/candidaturas/$CA/entrevista" "$EMP" "{\"dataHora\":\"$(date -d '+1 day' +%Y-%m-%dT10:00:00%:z)\",\"formato\":\"PRESENCIAL\",\"local\":\"Sede, Luanda\"}"; exigir 200 "entrevista"
json POST "/candidaturas/$CA/aprovar" "$EMP" '{}'; exigir 200 "oferta"
pedido POST "/candidaturas/$CA/confirmar" "$ANA"; exigir 200 "Ana confirma"
pedido GET /estagios/meu "$ANA"; EST=$(campo "d['id']")
json PUT "/estagios/$EST/preparacao" "$EMP" "{\"supervisorId\":$S_ID,\"dataInicio\":\"$(DIA 0)\",\"dataFim\":\"$(DIA +50)\",\"diasTrabalho\":[\"MONDAY\",\"TUESDAY\",\"WEDNESDAY\",\"THURSDAY\",\"FRIDAY\"],\"horaEntrada\":\"08:00\",\"horaSaida\":\"17:00\",\"pausaMinutos\":60,\"modalidade\":\"PRESENCIAL\",\"local\":{\"latitude\":-8.8147,\"longitude\":13.2302,\"raioMetros\":300}}"
exigir 200 "estágio preparado"
json PATCH "/estagios/$EST/orientador" "$COORD" "{\"orientadorId\":$O_ID}"; exigir 200 "orientador atribuído"
json POST /planos-modelo "$EMP" '{"nome":"Desenvolvimento web — 8 semanas","descricao":"Plano base dos estagiários de desenvolvimento.","atividades":[
  {"titulo":"Ambiente e repositório","descricao":"Configurar o ambiente, clonar o projeto e correr os testes.","diaPrazo":1},
  {"titulo":"Ecrã de login","descricao":"Formulário, validação e ligação à API.","diaPrazo":5},
  {"titulo":"Testes automáticos do módulo","descricao":"Cobrir o login com testes unitários.","diaPrazo":15},
  {"titulo":"Recuperar senha","descricao":"Fluxo completo de recuperação de senha.","diaPrazo":30}]}'
exigir 201 "modelo de plano da empresa"; MODELO=$(campo "d['id']")
json POST "/estagios/$EST/atividades/aplicar-modelo" "$EMP" "{\"modeloId\":$MODELO}"; exigir 200 "plano aplicado ao estágio"
A1=$(campo "d[0]['id']"); A2=$(campo "d[1]['id']")

# O estágio "começou" há 14 dias (a tarefa automática só corre de hora a hora; aqui faz-se por SQL).
sql "update estagio set estado = 'EM_CURSO', data_inicio = current_date - 14, inicio_efetivo = current_date - 14 where id = $EST"
sql "insert into estagio_historico (estagio_id, evento, origem, criado_em) values ($EST, 'INICIADO', 'SISTEMA', now())"
sql "insert into avaliacao (estagio_id, estado, criada_em) values ($EST, 'EM_CURSO', now()) on conflict do nothing"
# Dias úteis já validados, com entrada e saída marcadas (um com atraso).
sql "insert into registo_diario (estagio_id, data, atividades, horas, estado, no_prazo, submetido_em, validado_em,
       entrada_em, saida_em, hora_entrada_prevista, hora_saida_prevista, pausa_minutos, avisos)
     select $EST, d::date, 'Desenvolvimento e testes do módulo de autenticação.', 8, 'VALIDADO', true, now(), now(),
            (d::date + time '08:05') at time zone 'Africa/Luanda', (d::date + time '17:05') at time zone 'Africa/Luanda',
            time '08:00', time '17:00', 60, null
     from generate_series(current_date - 14, current_date - 4, interval '1 day') d
     where extract(isodow from d) < 6"
sql "update registo_diario set entrada_em = (data + time '08:40') at time zone 'Africa/Luanda', avisos = 'ATRASO'
     where estagio_id = $EST and data = (select min(data) from registo_diario where estagio_id = $EST)"
echo "ok  estágio em curso com dias validados"

pedido POST "/atividades/$A1/submeter" "$ANA" -F "descricao=Ambiente configurado; o projeto compila e os testes passam."
exigir 200 "Ana entrega a 1.ª atividade"
json POST "/atividades/$A1/validar" "$SUP" '{"comentario":"Tudo certo."}'; exigir 200 "supervisor valida a 1.ª atividade"
pedido POST "/atividades/$A2/submeter" "$ANA" -F "descricao=Formulário de login feito, com validação e ligação à API."
exigir 200 "Ana entrega a 2.ª atividade (aguarda validação)"
json POST "/estagios/$EST/observacoes" "$ORI" '{"texto":"Bom ritmo nas primeiras semanas; registos claros."}'; exigir 201 "observação do orientador"

# ---------- Bruno: candidatura submetida ----------
json POST "/vagas/$V2/candidaturas" "$BRUNO" '{"mensagem":"Gosto muito de frontend."}'; exigir 201 "Bruno candidata-se"

cat > "$CRED" <<CRED
Dados de demonstração — base $BASE (gerado em $(date '+%F %H:%M'))
Frontend: http://localhost:4200   API: ${API}

ADMIN        $ADMIN_EMAIL                  $NOTA_ADMIN
Coordenação  coord.demo@insutec.ao           $S_COORD
Orientador   orientador.demo@insutec.ao      $S_ORI
Estudante    INF2026D01 (Ana, estágio em curso)        $S_ANA
Estudante    INF2026D02 (Bruno, candidatura submetida) $S_BRUNO
Empresa      rh.demo@techangola.ao           $S_EMP
Supervisor   supervisor.demo@techangola.ao   $S_SUP
CRED
chmod 600 "$CRED"
echo; echo "Concluído. Credenciais em $CRED"

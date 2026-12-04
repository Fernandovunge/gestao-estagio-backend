#!/usr/bin/env bash
# Percurso completo da Fase 1 contra uma base temporária.
# Cria a base gestao_estagios_e2e, arranca a aplicação na porta 8099,
# corre o percurso e apaga tudo no fim (também em caso de erro).
# Uso: bash scripts/e2e-fase1.sh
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
  --server.port=$PORTA --spring.datasource.url="jdbc:postgresql://$DB_H:$DB_P/$BASE" \
  --app.seguranca.limite-ip-por-minuto=1000 >"$LOG" 2>&1 &
PID=$!
for _ in $(seq 1 60); do
  grep -qE "Conta inicial de administrador criada|APPLICATION FAILED" "$LOG" && break; sleep 1
done
# O admin inicial é criado logo depois de "Started": esperar por ele evita um 401 no primeiro login.
grep -q "Conta inicial de administrador criada" "$LOG" || { echo "A aplicação não arrancou"; tail -30 "$LOG"; exit 1; }

pdf "$TMP/doc.pdf"
printf '\x89PNG\r\n\x1a\n0000' > "$TMP/falso.pdf"
SENHA="SenhaForte#2026"

# ---------- administrador ----------
login "$(getv BOOTSTRAP_ADMIN_EMAIL)" "$BOOT_SENHA"; passo "admin entra" 200
ADMIN=$(trocar_senha "$(campo "d['token']")" "$BOOT_SENHA" "$SENHA"); passo "admin troca a senha" 200
ADMIN_ID=$(python3 -c "import base64,json,sys; p=sys.argv[1].split('.')[1]; p+='='*(-len(p)%4); print(json.loads(base64.urlsafe_b64decode(p))['sub'])" "$ADMIN")

json POST /usuarios/instituicao "$ADMIN" '{"nomeCompleto":"Coordenação de Estágios","email":"Coord@INSUTEC.ao"}'
passo "admin cria conta INSTITUICAO" 201 "len(d['senhaTemporaria']) == 12"
TMP_COORD=$(campo "d['senhaTemporaria']")

json POST /usuarios/instituicao "$ADMIN" '{"nomeCompleto":"Outra","email":"COORD@insutec.AO"}'
passo "email repetido com maiúsculas dá 409" 409
json POST /usuarios/instituicao "$ADMIN" '{"nomeCompleto":"Outra","email":" coord@insutec.ao "}'
passo "email com espaços à volta dá 400 (mensagem clara)" 400 "d['mensagem'] == 'O endereço de email não é válido.'"

# ---------- coordenação ----------
login coord@insutec.ao "$TMP_COORD"; passo "coordenação entra com a senha temporária" 200 "d['alteracaoSenhaObrigatoria'] == True"
COORD=$(trocar_senha "$(campo "d['token']")" "$TMP_COORD" "$SENHA")

pedido POST "/usuarios/$ADMIN_ID/repor-senha" "$COORD"; passo "INSTITUICAO não repõe a senha do ADMIN" 403

json POST /cursos "$COORD" '{"nome":"Engenharia Informática","sigla":"EI"}'; passo "cria curso" 201
CURSO=$(campo "d['id']")

json POST /orientadores "$COORD" '{"nomeCompleto":"Docente Orientador","email":"orientador@insutec.ao","departamento":"Informática"}'
passo "cria orientador" 201; TMP_ORI=$(campo "d['senhaTemporaria']")

json POST /estudantes "$COORD" "{\"nomeCompleto\":\"Ana Estudante\",\"email\":\"ana@insutec.ao\",\"numeroEstudante\":\"INF2026A01\",\"cursoId\":$CURSO,\"anoCurricular\":3}"
passo "cria estudante com curso e ano" 201 "d['cursoNome'] == 'Engenharia Informática' and d['senhaTemporaria'] != 'INF2026A01'"
EST_ID=$(campo "d['id']"); TMP_EST=$(campo "d['senhaTemporaria']")

login INF2026A01 INF2026A01; passo "o nº de estudante já não serve de senha" 401

for t in '{"nome":"Declaração de frequência","obrigatorio":true}' \
         '{"nome":"Declaração com notas","obrigatorio":true}' \
         '{"nome":"Carta de recomendação","obrigatorio":false}'; do
  json POST /tipos-documento "$COORD" "$t"; passo "cria tipo de documento" 201
done
pedido GET /tipos-documento "$COORD"
TIPO_FREQ=$(campo "[t['id'] for t in d if t['nome']=='Declaração de frequência'][0]")
TIPO_NOTAS=$(campo "[t['id'] for t in d if t['nome']=='Declaração com notas'][0]")

# ---------- estudante ----------
login inf2026a01 "$TMP_EST"; passo "estudante entra pelo nº (minúsculas)" 200
EST=$(trocar_senha "$(campo "d['token']")" "$TMP_EST" "$SENHA")

pedido GET /estudantes/me/perfil "$EST"
passo "perfil novo tem completude baixa" 200 "d['completude']['percentagem'] < 50 and d['documentacao']['podeCandidatar'] == False"

json PUT /estudantes/me/perfil "$EST" '{"resumo":"Gosto de backend com Java.","localizacao":"Luanda","disponibilidade":"HIBRIDO","linkedinUrl":"https://linkedin.com/in/ana","idiomas":[{"idioma":"Português","nivel":"NATIVO"},{"idioma":"Inglês","nivel":"INTERMEDIO"}]}'
passo "atualiza o perfil" 200 "len(d['idiomas']) == 2"

json PUT /estudantes/me/perfil "$EST" '{"linkedinUrl":"http://inseguro.ao"}'; passo "link sem https dá 422" 422

json PUT /estudantes/me/competencias "$EST" '{"competencias":[{"nome":"Java","nivel":4},{"nome":"Spring  Boot","nivel":3},{"nome":"SQL","nivel":3}]}'
passo "guarda 3 competências" 200 "len(d) == 3"
json PUT /estudantes/me/competencias "$EST" '{"competencias":[{"nome":"Comunicação","nivel":3},{"nome":"comunicacao","nivel":4}]}'
passo "competências repetidas (acentos) dão 422" 422

json PUT /estudantes/me/competencias "$EST" '{"competencias":[{"nome":"java","nivel":5},{"nome":"Spring Boot","nivel":3},{"nome":"Docker","nivel":2}]}'
passo "competências: mantém, muda nível, remove e acrescenta" 200 "sorted((c['nome'], c['nivel']) for c in d) == [('Docker', 2), ('Java', 5), ('Spring Boot', 3)]"
json PUT /estudantes/me/perfil "$EST" '{"resumo":"Gosto de backend com Java.","localizacao":"Luanda","disponibilidade":"HIBRIDO","linkedinUrl":"https://linkedin.com/in/ana","idiomas":[{"idioma":"Português","nivel":"NATIVO"},{"idioma":"Inglês","nivel":"AVANCADO"}]}'
passo "idiomas: reenviar os mesmos com outro nível" 200 "sorted((i['idioma'], i['nivel']) for i in d['idiomas']) == [('Inglês', 'AVANCADO'), ('Português', 'NATIVO')]"

pedido GET "/competencias?termo=spring" "$EST"; passo "autocompletar encontra Spring Boot" 200 "d[0]['nome'] == 'Spring Boot'"

pedido POST /estudantes/me/cv "$EST" -F "ficheiro=@$TMP/falso.pdf;type=application/pdf"
passo "PNG com nome .pdf dá 422" 422
{ printf '%%PDF-1.4\n'; head -c $((30*1024*1024)) /dev/zero; } > "$TMP/grande.pdf"
pedido POST /estudantes/me/cv "$EST" -F "ficheiro=@$TMP/grande.pdf;type=application/pdf"
passo "PDF de 30 MB dá 413 (limite do pedido)" 413 "d['mensagem'] == 'O ficheiro excede o limite de 10 MB.'"
{ printf '%%PDF-1.4\n'; head -c $((6*1024*1024)) /dev/zero; } > "$TMP/medio.pdf"
pedido POST /estudantes/me/cv "$EST" -F "ficheiro=@$TMP/medio.pdf;type=application/pdf"
passo "CV de 6 MB dá 413 (limite do CV)" 413 "d['mensagem'] == 'O ficheiro excede o limite de 5 MB.'"
printf '%%PDF-1.4\n1 0 obj<</Type/Catalog/Pa' > "$TMP/cortado.pdf"
pedido POST /estudantes/me/cv "$EST" -F "ficheiro=@$TMP/cortado.pdf;type=application/pdf"
passo "PDF danificado dá 422" 422 "d['mensagem'] == 'O PDF está danificado ou incompleto.'"
pedido POST /estudantes/me/cv "$EST" -F "ficheiro=@$TMP/doc.pdf;type=application/pdf"; passo "envia o CV (sem texto: aviso)" 201 "d['semTexto'] is True"
pedido POST /estudantes/me/cv "$EST" -F "ficheiro=@$TMP/doc.pdf;type=application/pdf"; passo "substitui o CV" 201
[ "$(find "$TMP/storage/cv" -name '*.pdf' | wc -l)" = "1" ] && echo "OK      só o CV novo fica no disco" || { echo "FALHOU  CV antigo continua no disco"; FALHAS=$((FALHAS+1)); }

pedido POST "/estudantes/me/documentos/$TIPO_FREQ" "$EST" -F "ficheiro=@$TMP/doc.pdf;type=application/pdf"; passo "envia declaração de frequência" 201
DOC_FREQ=$(campo "d['id']")
pedido POST "/estudantes/me/documentos/$TIPO_NOTAS" "$EST" -F "ficheiro=@$TMP/doc.pdf;type=application/pdf"; passo "envia declaração com notas" 201
DOC_NOTAS=$(campo "d['id']")

pedido GET /estudantes/me/perfil "$EST"
passo "com documentos pendentes pode candidatar-se" 200 "d['documentacao']['podeCandidatar'] and not d['documentacao']['documentosValidados']"

# ---------- validação ----------
pedido GET /documentos/pendentes "$COORD"; passo "fila sem filtro tem 2 pendentes" 200 "d['totalElements'] == 2"
FIC_FREQ=$(campo "[x['ficheiroId'] for x in d['content'] if x['id']==$DOC_FREQ][0]")
FIC_NOTAS=$(campo "[x['ficheiroId'] for x in d['content'] if x['id']==$DOC_NOTAS][0]")
pedido GET "/documentos/pendentes?tipoId=$TIPO_FREQ" "$COORD"; passo "fila filtrada por tipo tem 1" 200 "d['totalElements'] == 1"

json POST /documentos/validar "$COORD" "{\"documentos\":[{\"id\":$DOC_FREQ,\"ficheiroId\":$FIC_FREQ},{\"id\":$DOC_FREQ,\"ficheiroId\":$FIC_FREQ},{\"id\":999999,\"ficheiroId\":1}]}"
passo "validação em lote com IDs mistos" 200 "d['validados'] == 1 and [i['motivo'] for i in d['ignorados']] == ['Documento não encontrado.']"

json POST "/documentos/$DOC_NOTAS/rejeitar" "$COORD" "{\"motivo\":\"curto\",\"ficheiroId\":$FIC_NOTAS}"; passo "motivo curto dá 400" 400
json POST "/documentos/$DOC_NOTAS/rejeitar" "$COORD" "{\"motivo\":\"O documento está ilegível, envie outra vez.\",\"ficheiroId\":$FIC_NOTAS}"; passo "rejeita a declaração com notas" 200

pedido GET /estudantes/me/perfil "$EST"
passo "obrigatório rejeitado impede candidatura" 200 "d['documentacao']['podeCandidatar'] == False and d['documentacao']['rejeitados'] == ['Declaração com notas']"

pedido POST "/estudantes/me/documentos/$TIPO_FREQ" "$EST" -F "ficheiro=@$TMP/doc.pdf;type=application/pdf"
passo "não substitui documento validado" 422
pedido POST "/estudantes/me/documentos/$TIPO_NOTAS" "$EST" -F "ficheiro=@$TMP/doc.pdf;type=application/pdf"
passo "reenvia o rejeitado e volta a pendente" 201 "d['estado'] == 'PENDENTE' and d['motivoRejeicao'] is None"
FIC_NOTAS_1=$(campo "d['ficheiro']['id']")

# A coordenação abriu a versão 1; o estudante troca por outra antes da validação.
pedido POST "/estudantes/me/documentos/$TIPO_NOTAS" "$EST" -F "ficheiro=@$TMP/doc.pdf;type=application/pdf"
FIC_NOTAS_2=$(campo "d['ficheiro']['id']")
json POST /documentos/validar "$COORD" "{\"documentos\":[{\"id\":$DOC_NOTAS,\"ficheiroId\":$FIC_NOTAS_1}]}"
passo "não valida um ficheiro que a coordenação não viu" 200 "d['validados'] == 0 and d['ignorados'][0]['motivo'].startswith('O documento foi substituído')"

json POST /documentos/validar "$COORD" "{\"documentos\":[{\"id\":$DOC_NOTAS,\"ficheiroId\":$FIC_NOTAS_2}]}"; passo "valida o reenviado" 200 "d['validados'] == 1"

pedido GET /estudantes/me/perfil "$EST"
passo "perfil completo a 100% e documentos validados" 200 "d['completude']['percentagem'] == 100 and d['documentacao']['documentosValidados']"

pedido GET /me "$EST"; passo "/api/me do estudante traz o perfil" 200 "d['estudante']['numeroEstudante'] == 'INF2026A01' and d['empresa'] is None"

# ---------- orientador ----------
login orientador@insutec.ao "$TMP_ORI"
ORI=$(trocar_senha "$(campo "d['token']")" "$TMP_ORI" "$SENHA")
pedido GET "/estudantes/$EST_ID/cv" "$ORI"
passo "orientador descarrega o CV" 200
file -b --mime-type "$R" | grep -q pdf && echo "OK      o CV descarregado é PDF" || { echo "FALHOU  CV descarregado não é PDF"; FALHAS=$((FALHAS+1)); }
pedido GET /me "$ORI"; passo "/api/me do orientador" 200 "d['orientador']['departamento'] == 'Informática'"

# ---------- empresa e supervisor ----------
json POST /empresas "" "{\"nome\":\"Tech Angola\",\"nif\":\"5417000001\",\"emailContacto\":\"rh@techangola.ao\",\"senha\":\"$SENHA\"}"; passo "empresa regista-se" 201
EMP_ID=$(campo "d['id']")
login rh@techangola.ao "$SENHA"; passo "antes da aprovação a empresa não entra" 401
pedido POST "/empresas/$EMP_ID/aprovar" "$ADMIN"
passo "admin aprova a empresa: conta ativa, sem link" 200 "d['contaAtiva'] == True and d['linkAtivacao'] is None and d['expiraEm'] is None"
login rh@techangola.ao "$SENHA"
passo "empresa entra com a senha do registo, sem troca obrigatória" 200 "d['alteracaoSenhaObrigatoria'] == False"
EMP=$(campo "d['token']")
json POST /empresas "" "{\"nome\":\"Fraca\",\"nif\":\"5417000004\",\"emailContacto\":\"fraca@x.ao\",\"senha\":\"12345678\"}"
passo "registo com senha fraca dá 422" 422 "d['mensagem'] == 'A senha precisa de uma letra maiúscula e de uma minúscula.'"
json POST /empresas "" '{"nome":"Sem senha","nif":"5417000005","emailContacto":"sem@x.ao"}'
passo "registo sem senha dá 400" 400 "d['mensagem'] == 'A senha é obrigatória.'"

json POST /empresas "" "{\"nome\":\"Outra\",\"nif\":\"5417000002\",\"emailContacto\":\"RH@techangola.ao\",\"senha\":\"$SENHA\"}"
passo "empresa com email repetido dá 409 (como o NIF)" 409 "d['mensagem'] == 'Já existe uma empresa com este email.'"
json POST /empresas "" "{\"nome\":\"Outra\",\"nif\":\"5417000001\",\"emailContacto\":\"outra@x.ao\",\"senha\":\"$SENHA\"}"; passo "empresa com NIF repetido dá 409" 409
json POST /empresas "" "{\"nome\":\" \",\"nif\":\"5417000003\",\"emailContacto\":\"outra@x.ao\",\"senha\":\"$SENHA\"}"
passo "validação da empresa diz qual é o campo" 400 "d['mensagem'] == 'O nome da empresa é obrigatório.'"

pedido PATCH "/empresas/$EMP_ID/desativar" "$ADMIN"; passo "admin desativa a empresa" 200
login rh@techangola.ao "$SENHA"; passo "empresa desativada não entra" 401
pedido PATCH "/empresas/$EMP_ID/ativar" "$ADMIN"; passo "admin reativa a empresa" 200
login rh@techangola.ao "$SENHA"; passo "reativar a empresa reativa a conta do responsável" 200
EMP=$(campo "d['token']")

# O caso "aprovada à espera do convite" só existe nos registos anteriores a 2026-12-04 (testes unitários do EmpresaService).
json POST /empresas "" "{\"nome\":\"Rejeitada\",\"nif\":\"5417000004\",\"emailContacto\":\"rh@rejeitada.ao\",\"senha\":\"$SENHA\"}"; EMP2=$(campo "d['id']")
pedido PATCH "/empresas/$EMP2/rejeitar" "$ADMIN"; passo "admin rejeita a empresa" 200
login rh@rejeitada.ao "$SENHA"; passo "empresa rejeitada não entra, mesmo com a senha do registo" 401
pedido POST "/empresas/$EMP_ID/reenviar-convite" "$ADMIN"
passo "empresa que escolheu a senha não tem convite a reenviar" 422 "d['mensagem'] == 'A conta desta empresa já foi ativada.'"

json POST /empresas/me/supervisores "$EMP" '{"nomeCompleto":"Supervisor Tech","email":"sup@techangola.ao","cargo":"Engenheiro"}'
passo "empresa cria supervisor" 201; SUP_ID=$(campo "d['id']"); TMP_SUP=$(campo "d['senhaTemporaria']")
pedido GET /empresas/me/supervisores "$EMP"; passo "empresa lista os seus supervisores" 200 "d['totalElements'] == 1"
pedido POST "/empresas/me/supervisores/$SUP_ID/repor-senha" "$EMP"; passo "empresa repõe a senha do supervisor" 200
TMP_SUP=$(campo "d['senhaTemporaria']")

login sup@techangola.ao "$TMP_SUP"; passo "supervisor entra" 200
SUP=$(trocar_senha "$(campo "d['token']")" "$TMP_SUP" "$SENHA")
pedido GET /empresas/me/supervisores "$SUP"; passo "supervisor não gere supervisores" 403
pedido GET /me "$SUP"; passo "/api/me do supervisor traz a empresa" 200 "d['supervisor']['cargo'] == 'Engenheiro' and d['empresa']['nome'] == 'Tech Angola'"

# ---------- gestão central de contas (admin) ----------
pedido GET "/usuarios?papel=supervisor" "$ADMIN"; passo "admin filtra contas por papel" 200 "d['totalElements'] == 1 and d['content'][0]['email'] == 'sup@techangola.ao'"
pedido GET "/usuarios?termo=ANA" "$ADMIN"; passo "admin pesquisa por nome" 200 "[c['email'] for c in d['content']] == ['ana@insutec.ao']"
pedido GET "/usuarios" "$ADMIN"; passo "lista não expõe senhas" 200 "all('hashSenha' not in c and 'senha' not in c for c in d['content'])"
pedido GET "/usuarios" "$COORD"; passo "coordenação não vê a lista central" 403
pedido PATCH "/usuarios/$ADMIN_ID/desativar" "$ADMIN"; passo "admin não se desativa a si próprio" 422
pedido PATCH "/usuarios/$SUP_ID/desativar" "$ADMIN"; passo "admin desativa o supervisor" 200 "d['contaAtiva'] == False"
pedido GET /me "$SUP"; passo "supervisor desativado fica bloqueado de imediato" 403
pedido GET "/usuarios?papel=SUPERVISOR&ativa=false" "$ADMIN"; passo "filtro por contas inativas" 200 "d['totalElements'] == 1"
pedido PATCH "/usuarios/$SUP_ID/ativar" "$ADMIN"; passo "admin reativa o supervisor" 200
pedido GET /me "$SUP"; passo "supervisor reativado volta a entrar" 200

# ---------- rotas inexistentes, senha atual e PUT parcial ----------
pedido GET /nao-existe ""; passo "rota inexistente sem token dá 404" 404 "d['mensagem'] == 'Rota não encontrada.'"
pedido GET /me ""; passo "rota existente sem token continua a dar 401" 401
pedido DELETE /me ""; passo "rota existente com outro método sem token dá 401" 401
pedido GET "/estudantes/$EST_ID/nao-existe" "$COORD"; passo "rota inexistente com token dá 404" 404

json POST /auth/alterar-senha "$EST" '{"senhaAtual":"abc","novaSenha":"OutraSenha#2026"}'
passo "senha atual curta e errada dá 422 'incorreta' (não 'exceder 72')" 422 "d['mensagem'] == 'A senha atual está incorreta.'"

json PUT "/estudantes/$EST_ID" "$COORD" '{"nomeCompleto":"Ana Estudante Silva","email":"ana@insutec.ao"}'
passo "o email já não muda pela ficha do estudante (2026-11-21)" 400 "d['mensagem'] == 'O campo «email» não existe neste pedido.'"
json PUT "/estudantes/$EST_ID" "$COORD" '{"nomeCompleto":"Ana Estudante Silva"}'
passo "PUT do estudante sem curso nem ano mantém-nos" 200 "d['cursoNome'] == 'Engenharia Informática' and d['anoCurricular'] == 3 and d['nomeCompleto'] == 'Ana Estudante Silva'"
json PUT "/cursos/$CURSO" "$COORD" '{"nome":"Engenharia Informática"}'
passo "PUT do curso sem sigla mantém a sigla" 200 "d['sigla'] == 'EI'"
json PUT "/cursos/$CURSO" "$COORD" '{"nome":"Engenharia Informática","sigla":""}'
passo "PUT do curso com sigla vazia retira-a" 200 "d['sigla'] is None"

# ---------- resultado ----------
echo
if [ $FALHAS = 0 ]; then echo "TODOS OS PASSOS OK"; exit 0
else echo "$FALHAS PASSO(S) FALHARAM"; tail -40 "$LOG" | grep -E "ERROR|Exception" | head -10; exit 1; fi

#!/usr/bin/env bash
# Grava o plano do curso EISI (7 módulos, 80 h; spec 2026-11-23) através da aplicação que já está a correr.
# Uma atividade por módulo, com o nome do módulo: as atividades reais do «Plano de Estágio Curricular» de EISI
# acrescentam-se depois no editor da coordenação (Configuração › Cursos › Plano do curso).
#
# Uso:  DEMO_COORD_EMAIL=coord@... DEMO_COORD_SENHA='...' bash scripts/demo-plano-eisi.sh
#       (DEMO_API=http://localhost:8080 por omissão; o curso é o que tem a sigla EISI)
# A senha nunca é impressa.
set -uo pipefail
API=${DEMO_API:-http://localhost:8080}/api
: "${DEMO_COORD_EMAIL:?Indique DEMO_COORD_EMAIL}"; : "${DEMO_COORD_SENHA:?Indique DEMO_COORD_SENHA}"
TMP=$(mktemp -d); trap 'rm -rf "$TMP"' EXIT

python3 - "$DEMO_COORD_EMAIL" > "$TMP/login.json" <<'PY'
import json, os, sys
print(json.dumps({"identificador": sys.argv[1], "senha": os.environ["DEMO_COORD_SENHA"]}))
PY
TOKEN=$(curl -s -X POST -H "Content-Type: application/json" --data @"$TMP/login.json" "$API/auth/login" \
  | python3 -c "import json,sys; print(json.load(sys.stdin).get('token') or '')")
[ -n "$TOKEN" ] || { echo "Não foi possível entrar com a conta da coordenação."; exit 1; }

CURSO=$(curl -s -H "Authorization: Bearer $TOKEN" "$API/cursos?todos=true" \
  | python3 -c "import json,sys; print(next((c['id'] for c in json.load(sys.stdin) if (c.get('sigla') or '').upper() == 'EISI'), ''))")
[ -n "$CURSO" ] || { echo "Não há nenhum curso com a sigla EISI nesta instituição."; exit 1; }

cat > "$TMP/plano.json" <<'JSON'
{"modulos":[
 {"nome":"Introdução e ambientação","objetivo":"Conhecer a instituição, a equipa e as regras do estágio.","horas":4,"atividades":[]},
 {"nome":"Suporte técnico e infraestrutura","objetivo":"Apoiar o suporte técnico e a manutenção da infraestrutura.","horas":16,"atividades":[]},
 {"nome":"Desenvolvimento de software","objetivo":"Participar no desenvolvimento de software da instituição.","horas":20,"atividades":[]},
 {"nome":"Análise de sistemas e base de dados","objetivo":"Analisar sistemas e trabalhar com bases de dados.","horas":16,"atividades":[]},
 {"nome":"Gestão de projetos e TI","objetivo":"Acompanhar a gestão de projetos e serviços de TI.","horas":12,"atividades":[]},
 {"nome":"Segurança da informação","objetivo":"Aplicar boas práticas de segurança da informação.","horas":8,"atividades":[]},
 {"nome":"Avaliação final e relatório","objetivo":"Autoavaliação, feedback do mentor e relatório final.","horas":4,"atividades":[]}]}
JSON
C=$(curl -s -o "$TMP/r.json" -w "%{http_code}" -X PUT -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  --data @"$TMP/plano.json" "$API/cursos/$CURSO/plano")
if [ "$C" = "200" ]; then echo "Plano EISI gravado (curso $CURSO): $(python3 -c "import json; d=json.load(open('$TMP/r.json')); print(len(d['modulos']), 'módulos,', d['totalHoras'], 'h')")"
else echo "Falhou ($C): $(head -c 300 "$TMP/r.json")"; exit 1; fi

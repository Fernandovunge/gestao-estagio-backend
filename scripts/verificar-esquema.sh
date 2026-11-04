#!/usr/bin/env bash
# Arranca a aplicação contra uma base temporária vazia para confirmar que
# as migrations aplicam e que as entidades batem com o esquema
# (ddl-auto: validate). A base é apagada no fim.
set -uo pipefail
cd "$(dirname "$0")/.."

getv() { grep -E "^$1=" .env | head -1 | cut -d= -f2-; }
export PGPASSWORD="$(getv DB_PASSWORD)"
H=$(getv DB_HOST); PT=$(getv DB_PORT); U=$(getv DB_USER)
BASE=gestao_estagios_e2e
LOG=$(mktemp)

psql -q -h "$H" -p "$PT" -U "$U" -d postgres -c "drop database if exists $BASE" -c "create database $BASE" >/dev/null 2>&1
./mvnw -o -q package -DskipTests || exit 1

java -jar target/gestao-estagios-0.0.1-SNAPSHOT.jar --spring.mail.host= --server.port=8099 \
  --spring.datasource.url="jdbc:postgresql://$H:$PT/$BASE" >"$LOG" 2>&1 &
PID=$!
for _ in $(seq 1 60); do
  grep -qE "Started GestaoEstagios|APPLICATION FAILED|Unable to build" "$LOG" && break
  sleep 1
done

grep -E "Successfully applied" "$LOG"
if grep -q "Started GestaoEstagios" "$LOG"; then RES=0; echo "ESQUEMA OK"; else RES=1; grep -m3 "Caused by" "$LOG"; echo "ESQUEMA FALHOU"; fi

kill $PID 2>/dev/null; wait $PID 2>/dev/null
psql -q -h "$H" -p "$PT" -U "$U" -d postgres -c "drop database $BASE" >/dev/null 2>&1
rm -f "$LOG"
exit $RES

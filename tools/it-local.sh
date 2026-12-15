#!/usr/bin/env bash
# Run integration tests without Docker against local PostgreSQL (PostGIS) + Redis db 15.
# Recreates the scratch database "evrent_it" each run and clears only Redis db 15.
set -euo pipefail
DB=${EVRENT_IT_DB:-evrent_it}
dropdb --if-exists "$DB"
createdb "$DB"
redis-cli -n 15 FLUSHDB >/dev/null
EVRENT_IT_EXTERNAL=1 EVRENT_IT_DB_URL="jdbc:postgresql://localhost:5432/$DB" ./mvnw -B test "$@"

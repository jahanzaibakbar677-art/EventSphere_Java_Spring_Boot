#!/usr/bin/env bash
# Demonstrates the atomic inventory update used by EventSphere directly against PostgreSQL:
# 10 concurrent sessions each try to reserve 1 ticket from a category with 5 remaining.
# Expected: exactly 5 sessions report "UPDATE 1", 5 report "UPDATE 0", remaining ends at 0.
#
# Usage: DATABASE_URL=postgresql://eventsphere:<password>@localhost:5432/eventsphere ./scripts/concurrency-check.sh
set -euo pipefail
: "${DATABASE_URL:?Set DATABASE_URL}"
CATEGORY_ID="${CATEGORY_ID:-00000000-0000-0000-0050-000000000011}"   # dev seed: Spring Boot Workshop / Student
OUT=$(mktemp -d)

psql "$DATABASE_URL" -qAt -c "UPDATE ticket_categories SET remaining_quantity = LEAST(5, total_quantity) WHERE id = '$CATEGORY_ID'"
echo "Remaining before: $(psql "$DATABASE_URL" -qAt -c "SELECT remaining_quantity FROM ticket_categories WHERE id = '$CATEGORY_ID'")"

SQL="BEGIN;
UPDATE ticket_categories SET remaining_quantity = remaining_quantity - 1, version = version + 1
 WHERE id = '$CATEGORY_ID' AND active AND remaining_quantity >= 1;
SELECT pg_sleep(0.2);
COMMIT;"
for i in $(seq 1 10); do psql "$DATABASE_URL" -At -c "$SQL" > "$OUT/$i" 2>&1 & done
wait
echo "Results per session:"; grep -h '^UPDATE' "$OUT"/* | sort | uniq -c
echo "Remaining after: $(psql "$DATABASE_URL" -qAt -c "SELECT remaining_quantity FROM ticket_categories WHERE id = '$CATEGORY_ID'")"
rm -rf "$OUT"

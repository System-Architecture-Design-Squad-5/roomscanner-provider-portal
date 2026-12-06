#!/bin/sh
# Creates one database + one login user per service, and the shard schemas.
# Runs once, on the first start of an empty postgres volume
# (docker-entrypoint-initdb.d). Passwords come from the container env (.env).
#
#   account_db    account_svc    shard_0, shard_1, global   (hash(email) % 2)
#   catalogue_db  catalogue_svc  shard_vn, shard_sg, global (branch country)
#   booking_db    booking_svc    shard_vn, shard_sg, global (primary + redundant instance)
#   pricing_db    pricing_svc    public
#   event_db      event_svc      public (+ ShedLock table via Flyway)
#   pms_db        pms_svc        public (PmsSubscription; PMS phase A/B tables)
#
# Tables are NOT created here: each service owns its schema through Flyway.
set -eu

create_db() {
  db="$1"; user="$2"; password="$3"; shift 3

  if [ -z "$password" ]; then
    echo "init: missing password for $user" >&2
    exit 1
  fi

  psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres \
       -v db="$db" -v usr="$user" -v pwd="$password" <<'SQL'
CREATE ROLE :"usr" LOGIN PASSWORD :'pwd';
CREATE DATABASE :"db" OWNER :"usr";
REVOKE ALL ON DATABASE :"db" FROM PUBLIC;
GRANT CONNECT, TEMPORARY ON DATABASE :"db" TO :"usr";
SQL

  for schema in "$@"; do
    psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$db" \
         -v usr="$user" -v sch="$schema" <<'SQL'
CREATE SCHEMA IF NOT EXISTS :"sch" AUTHORIZATION :"usr";
SQL
  done

  echo "init: $db ($user) schemas: ${*:-public}"
}

create_db account_db   account_svc   "${ACCOUNT_DB_PASSWORD:-}"   shard_0 shard_1 global
create_db catalogue_db catalogue_svc "${CATALOGUE_DB_PASSWORD:-}" shard_vn shard_sg global
create_db booking_db   booking_svc   "${BOOKING_DB_PASSWORD:-}"   shard_vn shard_sg global
create_db pricing_db   pricing_svc   "${PRICING_DB_PASSWORD:-}"
create_db event_db     event_svc     "${EVENT_DB_PASSWORD:-}"
create_db pms_db       pms_svc       "${PMS_DB_PASSWORD:-}"

# Service users may connect only to their own database, not the maintenance DB.
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres \
     -c 'REVOKE CONNECT ON DATABASE postgres FROM PUBLIC;'

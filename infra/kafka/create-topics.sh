#!/bin/sh
# Creates Provider Portal Kafka topics and their .dlq topics.
# Topic auto-creation is disabled, so a topic exists only if it is created here.
#
# Settings (squad API contract, common/04-kafka.md section 2):
#   6 partitions, replication factor 1, cleanup.policy=delete,
#   retention 7 days, <topic>.dlq retention 14 days.
#
# Usage:
#   create-topics.sh --scope all        local: every squad topic, including CP-owned ones (default)
#   create-topics.sh --scope pp-owned   Machine 4: only topics PP creates (PP-owned rs.* + pp.*)
#   create-topics.sh --scope pms        PMS broker: pms.5.pp.* topics
#
# Environment:
#   BOOTSTRAP_SERVERS     default kafka:29092
#   KAFKA_BIN             default /opt/kafka/bin
#   KAFKA_COMMAND_CONFIG  optional client properties file (SASL_SSL / SCRAM in production)
set -eu

BOOTSTRAP_SERVERS="${BOOTSTRAP_SERVERS:-kafka:29092}"
KAFKA_BIN="${KAFKA_BIN:-/opt/kafka/bin}"
PARTITIONS=6
REPLICATION=1
RETENTION_MS=604800000       # 7 days
DLQ_RETENTION_MS=1209600000  # 14 days

scope="all"
while [ $# -gt 0 ]; do
  case "$1" in
    --scope) scope="$2"; shift 2 ;;
    *) echo "unknown argument: $1" >&2; exit 2 ;;
  esac
done

# --- Squad contract topics owned (created) by PP --------------------------------
RS_PP_OWNED="
rs.search.request.v1
rs.search.response.v1
rs.booking.request.v1
rs.booking.response.v1
rs.booking.events.v1
"

# --- Squad contract topics owned (created) by CP: local development only --------
RS_CP_OWNED="
rs.rating-stats.request.v1
rs.rating-stats.response.v1
rs.membership.request.v1
rs.membership.response.v1
rs.event.favorite.v1
rs.event.notification.v1
"

# --- Internal PP topics (BE container diagram, BE-U02) --------------------------
PP_INTERNAL="
pp.account.events.v1
pp.room.events.v1
pp.booking.events.v1
pp.availability.request.v1
pp.availability.reply.v1
pp.pricing.request.v1
pp.pricing.reply.v1
pp.suggestion.request.v1
pp.suggestion.reply.v1
pp.pms-booking.request.v1
pp.pms-booking.reply.v1
pp.pms-search.request.v1
pp.pms-search.reply.v1
"

# --- Shared PMS broker, Squad 5 PP topics (PMS contract draft section 7) -------
PMS_TOPICS="
pms.5.pp.to-pms.request.v1
pms.5.pp.to-pms.response.v1
pms.5.pp.from-pms.request.v1
pms.5.pp.from-pms.response.v1
pms.5.pp.room.events.v1
pms.5.pp.booking.events.v1
"

case "$scope" in
  all)      topics="$RS_PP_OWNED $RS_CP_OWNED $PP_INTERNAL" ;;
  pp-owned) topics="$RS_PP_OWNED $PP_INTERNAL" ;;
  pms)      topics="$PMS_TOPICS" ;;
  *) echo "unknown scope: $scope (all | pp-owned | pms)" >&2; exit 2 ;;
esac

if [ -n "${KAFKA_COMMAND_CONFIG:-}" ]; then
  set -- --command-config "$KAFKA_COMMAND_CONFIG"
else
  set --
fi

count=0
for topic in $topics; do
  "$KAFKA_BIN/kafka-topics.sh" --bootstrap-server "$BOOTSTRAP_SERVERS" "$@" \
    --create --if-not-exists --topic "$topic" \
    --partitions "$PARTITIONS" --replication-factor "$REPLICATION" \
    --config cleanup.policy=delete --config "retention.ms=$RETENTION_MS"
  "$KAFKA_BIN/kafka-topics.sh" --bootstrap-server "$BOOTSTRAP_SERVERS" "$@" \
    --create --if-not-exists --topic "$topic.dlq" \
    --partitions "$PARTITIONS" --replication-factor "$REPLICATION" \
    --config cleanup.policy=delete --config "retention.ms=$DLQ_RETENTION_MS"
  count=$((count + 2))
done

echo "create-topics: scope=$scope, $count topics ensured on $BOOTSTRAP_SERVERS"

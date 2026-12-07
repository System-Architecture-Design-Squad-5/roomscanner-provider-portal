#!/bin/sh
# Renders a Redis ACL template with passwords from the environment, then starts
# redis-server with it. Keeps passwords out of git.
#
#   render-acl.sh <template> [redis-server args...]
set -eu

template="$1"; shift
out=/tmp/users.acl
cp "$template" "$out"

for var in $(grep -o '\${[A-Z0-9_]*}' "$template" | tr -d '${}' | sort -u); do
  eval "value=\${$var:-}"
  if [ -z "$value" ]; then
    echo "render-acl: environment variable $var is empty" >&2
    exit 1
  fi
  escaped=$(printf '%s' "$value" | sed 's/[|&\\]/\\&/g')
  sed -i "s|\${$var}|$escaped|g" "$out"
done

exec redis-server --aclfile "$out" "$@"

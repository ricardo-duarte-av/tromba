#!/usr/bin/env bash
# Starts an empty GoToSocial for LiveServerTest, with the accounts ana and rui. Reachable from this machine only.
# Usage: scripts/gotosocial.sh DIRECTORY [PORT]. Everything goes into DIRECTORY, including server.pid to stop it.
set -euo pipefail

VERSION=0.22.6
SHA256=a5a587fe04a6b24fa41409c5630a8580103a2b01f4056167fa6465a8f329c88b

mkdir -p "$1/storage"
cd "$1"
port=${2:-8080}

file=gotosocial_${VERSION}_linux_amd64.tar.gz
if [ ! -f "$file" ]; then
  curl -sSfL --retry 3 -O "https://codeberg.org/superseriousbusiness/gotosocial/releases/download/v$VERSION/$file"
fi
echo "$SHA256  $file" | sha256sum --check --quiet
tar xzf "$file"

# The name is made up. The test sends what is meant for it to this port.
export GTS_HOST=gts.test GTS_PROTOCOL=http GTS_BIND_ADDRESS=127.0.0.1 GTS_PORT=$port
export GTS_DB_TYPE=sqlite GTS_DB_ADDRESS="$PWD/db.sqlite" GTS_STORAGE_LOCAL_BASE_PATH="$PWD/storage"
export GTS_LETSENCRYPT_ENABLED=false GTS_ADVANCED_RATE_LIMIT_REQUESTS=0 GTS_LOG_LEVEL=warn

nohup ./gotosocial server start > server.log 2>&1 &
echo $! > server.pid
for _ in $(seq 60); do
  if curl -sf "http://localhost:$port/api/v2/instance" > instance.json; then break; fi
  sleep 1
done
[ -s instance.json ] || { cat server.log; exit 1; }

# Only for this throwaway server. Works only after its first start.
for name in ana rui; do
  ./gotosocial admin account create --username "$name" --email "$name@gts.test" --password "Only for this test 1!"
done

#!/usr/bin/env bash
# Prints what CHANGELOG.md says about tag $1, for the GitHub release. With "play" as $2, prints it for Google Play, which
# takes 500 characters at most: whole lines as long as they fit. $3 is the changelog to read, if not the English one.
# Fails when the changelog has nothing on the version.
set -euo pipefail
tag="$1"
changelog="${3:-CHANGELOG.md}"
notes=$(awk -v version="${tag#v}" '/^## / { on = ($2 == version); next } on' "$(dirname "$0")/../$changelog" |
  sed -e '/./,$!d')
if [ -z "$notes" ]; then
  echo "$changelog has no changes for ${tag#v}." >&2
  exit 1
fi
if [ "${2:-}" != play ]; then
  echo "$notes"
  exit
fi
python3 -c '
import sys

LIMIT, MORE = 500, "• …"
lines = ["• " + line[2:] if line.startswith("- ") else line for line in sys.stdin.read().splitlines() if line.strip()]
kept = list(lines)
while len("\n".join(kept)) > LIMIT:
    kept = kept[: -2 if kept[-1] == MORE else -1] + [MORE]
print("\n".join(kept))
' <<<"$notes"

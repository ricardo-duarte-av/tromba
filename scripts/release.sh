#!/usr/bin/env bash
# Releases main as version $1, such as 0.2.0: dates the changelog, commits, tags and pushes. CI does the rest.
set -euo pipefail
cd "$(dirname "$0")/.."
version="$1"
[[ "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || { echo "Not a version: $version" >&2; exit 1; }
[ "$(git branch --show-current)" = main ] || { echo "Releases come from main." >&2; exit 1; }
git diff --quiet HEAD || { echo "Commit your changes first." >&2; exit 1; }
git fetch --quiet --tags origin main
git merge-base --is-ancestor origin/main HEAD || { echo "Pull first." >&2; exit 1; }
if git rev-parse --quiet --verify "refs/tags/v$version" >/dev/null; then
  echo "v$version exists already." >&2
  exit 1
fi
for changelog in CHANGELOG.md CHANGELOG.pt.md; do scripts/release-notes.sh vUnreleased play "$changelog" >/dev/null; done
sed -i "s/^## Unreleased$/## Unreleased\n\n## $version/" CHANGELOG.md CHANGELOG.pt.md
scripts/release-notes.sh "v$version"
git commit --quiet -m "Release $version" -m "${RELEASE_TRAILERS:-}" CHANGELOG.md CHANGELOG.pt.md
git tag -a "v$version" -m "Tromba $version"
git push --quiet --atomic origin main "v$version"

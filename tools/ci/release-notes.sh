#!/usr/bin/env bash
# Prints GitHub release notes for one version, taken from CHANGELOG.md.
#
# Usage: tools/ci/release-notes.sh <version> [previous-tag]
#
# The notes are the body of the "## <version>" section, followed by download
# links and, when a previous tag is given, a compare link. Exits non-zero if
# CHANGELOG.md has no section for the version, so a release is never
# published with empty notes.
set -euo pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
changelog="$repo_root/CHANGELOG.md"
version="${1:?usage: release-notes.sh <version> [previous-tag]}"
previous_tag="${2:-}"
repo="LinDevHard/sakuro"

body="$(
  awk -v heading="## $version" '
    $0 == heading { found = 1; next }
    found && /^## / { exit }
    found { print }
  ' "$changelog"
)"

# Trim leading and trailing blank lines.
body="$(printf '%s\n' "$body" | sed -e '/./,$!d' | sed -e ':a' -e '/^\n*$/{$d;N;ba' -e '}')"

if [ -z "$body" ]; then
  echo "CHANGELOG.md has no \"## $version\" section" >&2
  exit 1
fi

anchor="$(printf '%s' "$version" | tr -d '.')"

printf '%s\n\n' "$body"
cat <<EOF
## Download

<a href="https://f-droid.org/packages/com.rinwave.sakuro/"><img src="https://fdroid.gitlab.io/artwork/badge/get-it-on.png" alt="Get it on F-Droid" height="70"></a>

- On F-Droid, $version appears after F-Droid builds it.
- Or download **\`sakuro-$version-foss-release.apk\`** below. F-Droid ships the same signed APK, so you can switch between the two without reinstalling.

Full details: [CHANGELOG](https://github.com/$repo/blob/main/CHANGELOG.md#$anchor).
EOF

if [ -n "$previous_tag" ]; then
  printf '\n**Full diff**: https://github.com/%s/compare/%s...v%s\n' "$repo" "$previous_tag" "$version"
fi

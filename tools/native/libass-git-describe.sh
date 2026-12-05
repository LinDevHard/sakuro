#!/usr/bin/env bash
# Stand-in for git in libass's configure (`git -C <srcdir> describe --tags ...`), which bakes the
# result into libass.so as CONFIG_SOURCEVERSION. `git describe --tags` depends on whether the
# submodule clone has fetched tags, so two checkouts of the same commit built different
# binaries. Report the checked-out commit only; prepare-libass.sh passes this as git_bin.
set -euo pipefail
[[ "${1:-}" == "-C" && -n "${2:-}" ]] || { echo "usage: $0 -C <dir> describe ..." >&2; exit 2; }
exec git -C "$2" rev-parse HEAD

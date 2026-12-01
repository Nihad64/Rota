#!/bin/bash
# Compatibility entry point: signing requires a full provisioned build.
set -euo pipefail
exec bash "$(dirname "$0")/build-development.sh" "$@"

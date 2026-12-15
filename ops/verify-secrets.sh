#!/usr/bin/env bash
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"
scanner=gitleaks
if ! command -v gitleaks >/dev/null && [[ -x .tools/gitleaks.exe ]]; then
  echo "17157e2ee8b76fc8b1d8bee607a250e34b8a8023c8bc81822d4b5ee4d78fcb7c  .tools/gitleaks.exe" | sha256sum -c -
  scanner=.tools/gitleaks.exe
fi
"$scanner" git --no-banner --redact=100 --pre-commit --staged --config .gitleaks.toml

#!/usr/bin/env bash
# Source inside the scan step only. Never persist the normalized token in GITHUB_ENV.
set +x
SNYK_TOKEN="${SNYK_TOKEN:-}"
SNYK_TOKEN="${SNYK_TOKEN#"${SNYK_TOKEN%%[![:space:]]*}"}"
SNYK_TOKEN="${SNYK_TOKEN%"${SNYK_TOKEN##*[![:space:]]}"}"
if [[ -z "$SNYK_TOKEN" || "$SNYK_TOKEN" == *[[:space:]]* ]]; then
  echo '::error::SNYK_TOKEN is empty or contains internal whitespace. Save only the token in GitHub Secrets.' >&2
  exit 1
fi
if [[ "${GITHUB_ACTIONS:-}" == true ]]; then
  printf '::add-mask::%s\n' "${SNYK_TOKEN//%/%25}"
fi
export SNYK_TOKEN
org=()
if [[ -n "${SNYK_ORG:-}" ]]; then org+=("--org=$SNYK_ORG"); fi

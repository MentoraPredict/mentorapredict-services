#!/bin/sh
# Static checks of the Terraform code: format, validation and the tests of every module and
# composition. The tests use mocked providers, so no AWS account or credential is needed, and
# nothing is planned or applied.
#
# Run it from the root of the repository. TERRAFORM is the command to run (default: terraform).
# With TF_PLUGIN_CACHE_DIR set, the AWS provider is downloaded once for all the folders.
#
# Every check runs even if an earlier one failed, so one run lists all the problems.
set -u

terraform=${TERRAFORM:-terraform}
root=infra/terraform
failed=""

record() {
  failed="$failed
- $1"
}

# The lock files of the modules keep the hash of one platform (the machine of whoever created them)
# and the hashes of the zip of every platform. A provider downloaded here is checked against the zip,
# but one copied from the plugin cache is checked against the hash of the folder, which the lock does
# not have for this platform. This lets the cache be used without changing the lock files.
if [ -n "${TF_PLUGIN_CACHE_DIR:-}" ]; then
  mkdir -p "$TF_PLUGIN_CACHE_DIR"
  export TF_PLUGIN_CACHE_MAY_BREAK_DEPENDENCY_LOCK_FILE=true
fi

if [ ! -d "$root" ]; then
  echo "No $root: nothing to check."
  exit 0
fi

echo "== terraform fmt"
"$terraform" fmt -check -recursive -diff -no-color "$root" || record "format ($root): run terraform fmt"

# The providers and versions a lock file pins (the hashes may grow, the providers may not).
pins() {
  grep -E '^provider |^  version ' "$1"
}

# The lock file is only read when it exists, as the deployment does: a provider that is not in it
# must fail here and not change it. With the plugin cache, Terraform has to add the hash of the
# cached package to the lock file (the one in the lock file is of another platform), so it cannot
# be read-only; then the pinned providers and versions are compared before and after.
for folder in "$root"/modules/*/ "$root"/compositions/*/; do
  folder=${folder%/}
  ls "$folder"/*.tf >/dev/null 2>&1 || continue
  echo "== $folder"
  lock=""
  pinned=""
  if [ -f "$folder/.terraform.lock.hcl" ]; then
    if [ -n "${TF_PLUGIN_CACHE_DIR:-}" ]; then
      pinned=$(pins "$folder/.terraform.lock.hcl")
    else
      lock="-lockfile=readonly"
    fi
  fi
  # shellcheck disable=SC2086
  if ! "$terraform" -chdir="$folder" init -backend=false -input=false -no-color $lock >/dev/null; then
    record "$folder: init failed"
    continue
  fi
  if [ -n "$pinned" ] && [ "$pinned" != "$(pins "$folder/.terraform.lock.hcl")" ]; then
    record "$folder: init changed the providers of the lock file"
  fi
  # A module that receives a provider from its caller (configuration_aliases) cannot be validated
  # alone: its tests, which configure the providers, are the check.
  if grep -qs configuration_aliases "$folder"/*.tf && ls "$folder"/tests/*.tftest.hcl >/dev/null 2>&1; then
    echo "validate skipped: the module receives providers from its caller; its tests cover it."
  else
    "$terraform" -chdir="$folder" validate -no-color || record "$folder: validate failed"
  fi
  if ls "$folder"/tests/*.tftest.hcl >/dev/null 2>&1; then
    "$terraform" -chdir="$folder" test -no-color || record "$folder: tests failed"
  fi
done

if [ -n "$failed" ]; then
  echo
  echo "Terraform checks that failed:$failed"
  if [ -n "${GITHUB_STEP_SUMMARY:-}" ]; then
    printf '## Terraform\n\nChecks that failed:%s\n' "$failed" >> "$GITHUB_STEP_SUMMARY"
  fi
  exit 1
fi
echo "Terraform checks passed."

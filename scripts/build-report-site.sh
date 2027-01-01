#!/usr/bin/env bash
# Builds the static index for the test-report site published to GitHub Pages from main. Usage: build-report-site.sh <site-dir> <commit-sha>
set -euo pipefail

site_dir="${1:?site directory}"
commit="${2:?commit sha}"
reports_dir="${site_dir}/reports"

mkdir -p "${reports_dir}"
{
  echo "<!doctype html><html lang=\"en\"><head><meta charset=\"utf-8\"><title>Kalinka test reports</title></head><body>"
  echo "<h1>Kalinka test reports</h1>"
  echo "<p>Commit <code>${commit}</code>. Strategy and gates: see docs/testing in the repository.</p><ul>"
  for dir in "${reports_dir}"/*/; do
    [ -d "${dir}" ] || continue
    name="$(basename "${dir}")"
    echo "<li><a href=\"reports/${name}/\">${name}</a></li>"
  done
  echo "</ul></body></html>"
} > "${site_dir}/index.html"

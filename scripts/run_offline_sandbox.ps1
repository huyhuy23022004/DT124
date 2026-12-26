# Air-gapped Docker run: no network, raw corpora mounted read-only, artifacts writable.
$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$data = Join-Path $root "data\raw"
$artifacts = Join-Path $root "artifacts"
New-Item -ItemType Directory -Force -Path $artifacts | Out-Null

Write-Host "[sandbox] building dt124-cli image..."
docker build -t dt124-cli $root

Write-Host "[sandbox] running with --network=none (data/raw:ro, artifacts:rw)..."
docker run --rm --network=none `
  -v "${data}:/app/data/raw:ro" `
  -v "${artifacts}:/app/artifacts" `
  dt124-cli benchmark --mode real --max-benign 2000 --max-phishing 2000 `
  --out /app/artifacts/final_report/real

Write-Host "[sandbox] done. Results in $artifacts\final_report\real"

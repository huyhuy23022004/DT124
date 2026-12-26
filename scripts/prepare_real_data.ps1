# Validates local real corpora, records SHA-256 provenance, and prints the expected layout.
$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$raw = Join-Path $root "data\raw"
$manifestDir = Join-Path $root "data\manifests"
New-Item -ItemType Directory -Force -Path $manifestDir | Out-Null

$datasets = @(
    @{ name = "enron-email-dataset"; file = Join-Path $raw "enron_mail_20150507.tar.gz"; license = "CMU Enron research use"; note = "maildir/ entries are streamed, never extracted" },
    @{ name = "phishing-pot"; file = Join-Path $raw "phishing_pot.zip"; license = "CC BY-NC 4.0"; note = "phishing_pot-main/email/*.eml; all treated as phishing (label-noise caveat)" }
)

$entries = @()
foreach ($d in $datasets) {
    if (Test-Path -LiteralPath $d.file) {
        $hash = (Get-FileHash -LiteralPath $d.file -Algorithm SHA256).Hash.ToLower()
        $size = (Get-Item -LiteralPath $d.file).Length
        Write-Host ("[prepare] {0}: {1:N1} MB sha256={2}" -f $d.name, ($size / 1MB), $hash)
        $entries += [ordered]@{ name = $d.name; path = $d.file; license = $d.license; sha256 = $hash; bytes = $size; note = $d.note }
    } else {
        Write-Host ("[prepare] MISSING {0} -> {1}" -f $d.name, $d.file)
        $entries += [ordered]@{ name = $d.name; path = $d.file; license = $d.license; present = $false }
    }
}

$manifest = [ordered]@{
    generatedAt = (Get-Date).ToUniversalTime().ToString("o")
    algorithm = "SHA-256"
    datasets = $entries
}
$manifestPath = Join-Path $manifestDir "dataset_manifest.json"
$manifest | ConvertTo-Json -Depth 6 | Set-Content -LiteralPath $manifestPath -Encoding UTF8
Write-Host "[prepare] wrote $manifestPath"

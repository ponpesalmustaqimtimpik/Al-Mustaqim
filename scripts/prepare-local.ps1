# Prepare local config files for building/running outside CI.
# Copies example templates to their real locations ONLY if missing;
# existing files (e.g. a real google-services.json from Firebase Console)
# are never overwritten. Safe to run repeatedly.
$ErrorActionPreference = "Stop"

$repoRoot = Split-Path -Parent $PSScriptRoot
Set-Location $repoRoot

function Copy-IfMissing {
    param([string]$Src, [string]$Dst)
    if (Test-Path $Dst) {
        Write-Host "skip (already exists): $Dst"
    } elseif (Test-Path $Src) {
        Copy-Item $Src $Dst
        Write-Host "created: $Dst (from $Src)"
    } else {
        Write-Warning "missing template: $Src"
    }
}

Copy-IfMissing "app/google-services.example.json" "app/google-services.json"
Copy-IfMissing ".env.example" ".env"
Copy-IfMissing "functions/.env.example" "functions/.env"

Write-Host ""
Write-Host "Next steps:"
Write-Host "1. For real Firebase backends, replace app/google-services.json (currently"
Write-Host "   the dummy compile-only template) with the file from Firebase Console"
Write-Host "   (Project settings > Your apps > Android app"
Write-Host "   com.aistudio.simpalmustaqim.kmpzqt). Never commit the real file."
Write-Host "2. Fill real values in .env (Midtrans client key / backend URLs) as needed."
Write-Host "   The build falls back to .env.example when .env is absent."
Write-Host "3. Build with Android Studio / Firebase Studio, or run:"
Write-Host "   .\gradlew :app:testDebugUnitTest"

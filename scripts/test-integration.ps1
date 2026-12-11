$ErrorActionPreference = 'Stop'
Set-Location (Split-Path $PSScriptRoot -Parent)
$composeArgs = @('compose', '-p', 'paperless-it', '-f', 'integration/compose.yml')
if ($env:BUILD_CA_FILE) { $composeArgs += @('-f', 'compose.build-ca.yml', '-f', 'integration/build-ca.yml') }
$result = 1
try {
    & docker @composeArgs up -d --build --wait --wait-timeout 240
    if ($LASTEXITCODE -ne 0) { throw 'Integration environment failed to start' }
    & docker @composeArgs run --build --rm tests
    $result = $LASTEXITCODE
} finally {
    $ErrorActionPreference = 'Continue'
    New-Item -ItemType Directory -Force artifacts | Out-Null
    & docker @composeArgs logs --no-color 2>&1 | Out-File artifacts/integration.log -Encoding utf8
    & docker @composeArgs down -v --remove-orphans
}
exit $result

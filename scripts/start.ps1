$ErrorActionPreference = 'Stop'
Push-Location -LiteralPath (Join-Path $PSScriptRoot '..')
try {
    if (-not (Get-Command docker -ErrorAction SilentlyContinue)) {
        throw 'Install Docker Desktop (Linux containers) or Docker Engine with Compose v2, then retry.'
    }
    docker compose version
    if ($LASTEXITCODE -ne 0) { throw 'Docker Compose v2 is required.' }

    $envFile = Join-Path (Get-Location).Path '.env'
    if (-not [System.IO.File]::Exists($envFile)) {
        $passwordBytes = New-Object byte[] 32
        $random = [System.Security.Cryptography.RandomNumberGenerator]::Create()
        try { $random.GetBytes($passwordBytes) } finally { $random.Dispose() }
        $password = [BitConverter]::ToString($passwordBytes).Replace('-', '').ToLowerInvariant()
        $temporary = "$envFile.$([guid]::NewGuid().ToString('N'))"
        try {
            $lines = @("POSTGRES_PASSWORD=$password", 'WATTSCOPE_PORT=8080')
            [System.IO.File]::WriteAllLines($temporary, [string[]]$lines, [System.Text.Encoding]::ASCII)
            try { [System.IO.File]::Move($temporary, $envFile) }
            catch [System.IO.IOException] {
                if (-not [System.IO.File]::Exists($envFile)) { throw }
            }
        } finally {
            if ([System.IO.File]::Exists($temporary)) { [System.IO.File]::Delete($temporary) }
        }
    }

    docker compose up -d --build --wait --wait-timeout 180
    if ($LASTEXITCODE -ne 0) {
        throw 'Check docker compose ps -a and docker compose logs --tail 80. If the port is busy, change WATTSCOPE_PORT in .env.'
    }
    $address = docker compose port app 8080
    if ($LASTEXITCODE -ne 0) { throw 'Could not read the published web port.' }
    Write-Output "WattScope is ready at http://$address"
} finally {
    Pop-Location
}

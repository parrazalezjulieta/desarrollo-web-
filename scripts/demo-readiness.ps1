param([string]$ProjectName = 'reto12')

$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\api-demo-common.ps1"
$compose = @('compose', '-p', $ProjectName)
$postgresStopped = $false

function Get-Readiness {
    return Invoke-DemoApi -Method GET -Path '/actuator/health/readiness' `
        -Username 'admin' -Password 'admin123'
}

try {
    $baseline = Get-Readiness
    Assert-DemoStatus -Result $baseline -Expected 200 -Label 'Readiness before failure'
    if (($baseline.Body | ConvertFrom-Json).status -ne 'UP') {
        throw 'Readiness must be UP before stopping PostgreSQL.'
    }

    & docker @compose stop postgres
    if ($LASTEXITCODE -ne 0) {
        throw 'docker compose stop postgres failed.'
    }
    $postgresStopped = $true
    Write-Output 'PostgreSQL stopped; waiting for readiness to detect the outage.'

    $down = $null
    for ($attempt = 0; $attempt -lt 20; $attempt++) {
        Start-Sleep -Seconds 2
        $down = Get-Readiness
        if ($down.StatusCode -eq 503 -and ($down.Body | ConvertFrom-Json).status -eq 'DOWN') {
            break
        }
    }
    Assert-DemoStatus -Result $down -Expected 503 -Label 'Readiness during PostgreSQL outage'

    $liveness = Invoke-DemoApi -Method GET -Path '/actuator/health/liveness'
    Assert-DemoStatus -Result $liveness -Expected 200 -Label 'Liveness during PostgreSQL outage'
    if (($liveness.Body | ConvertFrom-Json).status -ne 'UP') {
        throw 'Liveness should remain UP while only PostgreSQL is unavailable.'
    }
}
finally {
    if ($postgresStopped) {
        & docker @compose start postgres
        if ($LASTEXITCODE -ne 0) {
            Close-DemoHttpClient
            throw 'docker compose start postgres failed; restore the database manually.'
        }

        $restored = $false
        for ($attempt = 0; $attempt -lt 30; $attempt++) {
            Start-Sleep -Seconds 2
            $recovery = Get-Readiness
            if ($recovery.StatusCode -eq 200 -and ($recovery.Body | ConvertFrom-Json).status -eq 'UP') {
                $restored = $true
                break
            }
        }
        Close-DemoHttpClient
        if (-not $restored) {
            throw 'PostgreSQL was started, but readiness did not recover within 60 seconds.'
        }
        Assert-DemoStatus -Result $recovery -Expected 200 -Label 'Readiness after PostgreSQL recovery'
    }
    else {
        Close-DemoHttpClient
    }
}

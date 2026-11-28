param([switch]$KeepData)

$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\api-demo-common.ps1"

try {
    $csrf = Get-DemoCsrfToken
    $matricula = 'R12' + [guid]::NewGuid().ToString('N').Substring(0, 12)
    $validBody = @{
        matricula = $matricula
        nombre = 'Estudiante Demo'
        correo = "$($matricula.ToLower())@example.com"
    } | ConvertTo-Json -Compress

    $create = Invoke-DemoApi -Method POST -Path '/api/v1/alumnos' `
        -Username 'docente' -Password 'docente123' -CsrfToken $csrf -Body $validBody
    Assert-DemoStatus -Result $create -Expected 201 -Label 'Create valid student'
    $id = ($create.Body | ConvertFrom-Json).id

    $read = Invoke-DemoApi -Method GET -Path "/api/v1/alumnos/$id" `
        -Username 'alumno' -Password 'alumno123'
    Assert-DemoStatus -Result $read -Expected 200 -Label 'Read created student'

    $invalidBody = @{
        matricula = ''
        nombre = 'X'
        correo = 'not-an-email'
    } | ConvertTo-Json -Compress
    $invalid = Invoke-DemoApi -Method POST -Path '/api/v1/alumnos' `
        -Username 'docente' -Password 'docente123' -CsrfToken $csrf -Body $invalidBody
    Assert-DemoStatus -Result $invalid -Expected 400 -Label 'Reject invalid fields'

    $missing = Invoke-DemoApi -Method GET -Path '/api/v1/alumnos/9223372036854775807' `
        -Username 'alumno' -Password 'alumno123'
    Assert-DemoStatus -Result $missing -Expected 404 -Label 'Reject missing student'

    $duplicate = Invoke-DemoApi -Method POST -Path '/api/v1/alumnos' `
        -Username 'docente' -Password 'docente123' -CsrfToken $csrf -Body $validBody
    Assert-DemoStatus -Result $duplicate -Expected 409 -Label 'Reject duplicate student registration'

    if (-not $KeepData) {
        $delete = Invoke-DemoApi -Method DELETE -Path "/api/v1/alumnos/$id" `
            -Username 'docente' -Password 'docente123' -CsrfToken $csrf
        Assert-DemoStatus -Result $delete -Expected 204 -Label 'Clean up demo student'
    }
}
finally {
    Close-DemoHttpClient
}

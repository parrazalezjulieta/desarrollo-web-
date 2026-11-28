$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\api-demo-common.ps1"

try {
    $unauthenticated = Invoke-DemoApi -Method GET -Path '/api/v1/alumnos'
    Assert-DemoStatus -Result $unauthenticated -Expected 401 -Label 'Reject unauthenticated request'

    $wrongRole = Invoke-DemoApi -Method GET -Path '/actuator/metrics' `
        -Username 'alumno' -Password 'alumno123'
    Assert-DemoStatus -Result $wrongRole -Expected 403 -Label 'Reject authenticated non-ADMIN request'
}
finally {
    Close-DemoHttpClient
}

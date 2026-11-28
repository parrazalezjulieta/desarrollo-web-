Add-Type -AssemblyName System.Net.Http

$script:DemoBaseUrl = if ($env:DEMO_BASE_URL) { $env:DEMO_BASE_URL.TrimEnd('/') } else { 'http://localhost:8080' }
$script:DemoHandler = [System.Net.Http.HttpClientHandler]::new()
$script:DemoHandler.CookieContainer = [System.Net.CookieContainer]::new()
$script:DemoClient = [System.Net.Http.HttpClient]::new($script:DemoHandler)

function Invoke-DemoApi {
    param(
        [Parameter(Mandatory = $true)]
        [ValidateSet('GET', 'POST', 'PUT', 'DELETE')]
        [string]$Method,
        [Parameter(Mandatory = $true)]
        [string]$Path,
        [string]$Username = '',
        [string]$Password = '',
        [AllowNull()]
        [string]$Body = $null,
        [string]$CsrfToken = ''
    )

    $request = [System.Net.Http.HttpRequestMessage]::new(
        [System.Net.Http.HttpMethod]::new($Method),
        "$script:DemoBaseUrl$Path")
    $response = $null

    if ($Username) {
        $credential = [Convert]::ToBase64String([Text.Encoding]::ASCII.GetBytes("$Username`:$Password"))
        $request.Headers.Authorization = [System.Net.Http.Headers.AuthenticationHeaderValue]::new('Basic', $credential)
    }
    if ($CsrfToken) {
        $request.Headers.Add('X-CSRF-TOKEN', $CsrfToken)
    }
    if ($PSBoundParameters.ContainsKey('Body')) {
        $request.Content = [System.Net.Http.StringContent]::new(
            $Body, [Text.Encoding]::UTF8, 'application/json')
    }

    try {
        $response = $script:DemoClient.SendAsync($request).GetAwaiter().GetResult()
        return [pscustomobject]@{
            StatusCode = [int]$response.StatusCode
            Body = $response.Content.ReadAsStringAsync().GetAwaiter().GetResult()
        }
    }
    finally {
        $request.Dispose()
        if ($null -ne $response) {
            $response.Dispose()
        }
    }
}

function Assert-DemoStatus {
    param(
        [Parameter(Mandatory = $true)]$Result,
        [Parameter(Mandatory = $true)][int]$Expected,
        [Parameter(Mandatory = $true)][string]$Label
    )

    if ($Result.StatusCode -ne $Expected) {
        throw "$Label expected HTTP $Expected, received HTTP $($Result.StatusCode): $($Result.Body)"
    }
    Write-Host "PASS $Label -> HTTP $Expected"
    if ($Result.Body) {
        Write-Host $Result.Body
    }
}

function Get-DemoCsrfToken {
    $result = Invoke-DemoApi -Method GET -Path '/api/v1/csrf' -Username 'docente' -Password 'docente123'
    if ($result.StatusCode -ne 200) {
        throw "GET CSRF token expected HTTP 200, received HTTP $($result.StatusCode): $($result.Body)"
    }
    Write-Host 'PASS GET CSRF token -> HTTP 200'
    return ($result.Body | ConvertFrom-Json).token
}

function Close-DemoHttpClient {
    $script:DemoClient.Dispose()
    $script:DemoHandler.Dispose()
}

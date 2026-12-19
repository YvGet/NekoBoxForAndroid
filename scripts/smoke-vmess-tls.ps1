<#
.SYNOPSIS
  Local runtime smoke test for the VMess + TLS + WebSocket + AES-128-GCM path.

.DESCRIPTION
  Starts an Xray VMess+TLS+WS server and a sing-box client on 127.0.0.1, sends one
  HTTP request through the mixed inbound to a tiny local origin server, and checks
  the response. This exercises TLS/VMess negotiation, not just config parsing.
#>
[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)][string]$SingBoxCli,
    [Parameter(Mandatory = $true)][string]$XrayCli,
    [int]$TimeoutSeconds = 20,
    [switch]$KeepTemp
)

$ErrorActionPreference = 'Stop'
$smokeDir = Join-Path $PSScriptRoot 'smoke\vmess-tls'

function Resolve-ExistingPath([string]$Path) {
    $resolved = Resolve-Path -LiteralPath $Path -ErrorAction SilentlyContinue
    if (-not $resolved) { throw "Path not found: $Path" }
    return $resolved.Path
}

function Get-FreeTcpPort {
    $listener = New-Object System.Net.Sockets.TcpListener([System.Net.IPAddress]::Loopback, 0)
    $listener.Start()
    try { return $listener.LocalEndpoint.Port } finally { $listener.Stop() }
}

function Test-TcpPort([int]$Port) {
    $client = New-Object System.Net.Sockets.TcpClient
    try {
        $async = $client.BeginConnect('127.0.0.1', $Port, $null, $null)
        if (-not $async.AsyncWaitHandle.WaitOne(300)) { return $false }
        $client.EndConnect($async)
        return $true
    } catch {
        return $false
    } finally {
        $client.Close()
    }
}

function Wait-TcpPort([int]$Port, [int]$Seconds, [string]$Name) {
    $deadline = (Get-Date).AddSeconds($Seconds)
    while ((Get-Date) -lt $deadline) {
        if (Test-TcpPort $Port) { return }
        Start-Sleep -Milliseconds 250
    }
    throw "Timed out waiting for $Name on 127.0.0.1:$Port"
}

function Write-LogTail([string]$Path) {
    if (Test-Path -LiteralPath $Path) {
        Write-Host "--- $Path ---"
        Get-Content -LiteralPath $Path -Tail 30 | ForEach-Object { Write-Host $_ }
    }
}

$SingBoxCli = Resolve-ExistingPath $SingBoxCli
$XrayCli = Resolve-ExistingPath $XrayCli
$curl = Get-Command curl.exe -ErrorAction SilentlyContinue
if (-not $curl) { throw 'curl.exe is required for the runtime smoke test' }

$workDir = Join-Path ([System.IO.Path]::GetTempPath()) ('nb4a-vmess-smoke-' + [guid]::NewGuid().ToString('N'))
$serverProc = $null
$clientProc = $null
$originJob = $null
$passed = $false

try {
    New-Item -ItemType Directory -Path $workDir | Out-Null

    $vmessPort = Get-FreeTcpPort
    $mixedPort = Get-FreeTcpPort
    $originPort = Get-FreeTcpPort
    $wsPath = '/' + [guid]::NewGuid().ToString('N')

    $certPath = (Join-Path $smokeDir 'cert.pem') -replace '\\', '/'
    $keyPath = (Join-Path $smokeDir 'key.pem') -replace '\\', '/'

    $serverJson = [System.IO.File]::ReadAllText((Join-Path $smokeDir 'server.template.json'))
    $serverJson = $serverJson.Replace('__VMESS_PORT__', [string]$vmessPort).Replace('__WS_PATH__', $wsPath)
    $serverJson = $serverJson.Replace('__ORIGIN_PORT__', [string]$originPort)
    $serverJson = $serverJson.Replace('__CERT_PATH__', $certPath).Replace('__KEY_PATH__', $keyPath)
    $clientJson = [System.IO.File]::ReadAllText((Join-Path $smokeDir 'client.template.json'))
    $clientJson = $clientJson.Replace('__VMESS_PORT__', [string]$vmessPort).Replace('__MIXED_PORT__', [string]$mixedPort)
    $clientJson = $clientJson.Replace('__WS_PATH__', $wsPath)

    $utf8 = New-Object System.Text.UTF8Encoding($false)
    $serverConfig = Join-Path $workDir 'xray-server.json'
    $clientConfig = Join-Path $workDir 'sing-box-client.json'
    [System.IO.File]::WriteAllText($serverConfig, $serverJson, $utf8)
    [System.IO.File]::WriteAllText($clientConfig, $clientJson, $utf8)

    $serverOut = Join-Path $workDir 'xray.out.log'
    $serverErr = Join-Path $workDir 'xray.err.log'
    $clientOut = Join-Path $workDir 'sing-box.out.log'
    $clientErr = Join-Path $workDir 'sing-box.err.log'

    $originJob = Start-Job -ScriptBlock {
        param($Port)
        $listener = New-Object System.Net.Sockets.TcpListener([System.Net.IPAddress]::Loopback, $Port)
        $listener.Start()
        try {
            while ($true) {
                $client = $listener.AcceptTcpClient()
                try {
                    $stream = $client.GetStream()
                    $reader = New-Object System.IO.StreamReader($stream)
                    while ($true) {
                        $line = $reader.ReadLine()
                        if ($null -eq $line -or $line.Length -eq 0) { break }
                    }
                    $body = 'nb4a-smoke-ok'
                    $head = "HTTP/1.1 200 OK`r`nContent-Type: text/plain`r`nContent-Length: $($body.Length)`r`nConnection: close`r`n`r`n"
                    $bytes = [System.Text.Encoding]::ASCII.GetBytes($head + $body)
                    $stream.Write($bytes, 0, $bytes.Length)
                    $stream.Flush()
                } finally {
                    $client.Close()
                }
            }
        } finally {
            $listener.Stop()
        }
    } -ArgumentList $originPort

    $serverProc = Start-Process -FilePath $XrayCli -NoNewWindow -PassThru `
        -ArgumentList "run -c `"$serverConfig`"" `
        -RedirectStandardOutput $serverOut -RedirectStandardError $serverErr
    Wait-TcpPort $vmessPort $TimeoutSeconds 'Xray VMess inbound'
    Wait-TcpPort $originPort $TimeoutSeconds 'local origin server'

    $clientProc = Start-Process -FilePath $SingBoxCli -NoNewWindow -PassThru `
        -ArgumentList "run -c `"$clientConfig`"" `
        -RedirectStandardOutput $clientOut -RedirectStandardError $clientErr
    Wait-TcpPort $mixedPort $TimeoutSeconds 'sing-box mixed inbound'

    $responseFile = Join-Path $workDir 'response.txt'
    $curlErr = Join-Path $workDir 'curl.err.log'
    $env:NO_PROXY = ''
    $env:no_proxy = ''
    $curlArgs = @(
        '--silent', '--show-error', '--max-time', '15',
        '--proxy', "http://127.0.0.1:$mixedPort",
        '--output', $responseFile, '--write-out', '%{http_code}',
        "http://127.0.0.1:$originPort/smoke"
    )
    $status = & $curl.Source @curlArgs 2> $curlErr
    $curlExit = $LASTEXITCODE
    $body = if (Test-Path -LiteralPath $responseFile) { (Get-Content -LiteralPath $responseFile -Raw).Trim() } else { '' }

    if ($curlExit -ne 0 -or ("$status").Trim() -ne '200' -or $body -ne 'nb4a-smoke-ok') {
        if (Test-Path -LiteralPath $curlErr) { Get-Content -LiteralPath $curlErr | ForEach-Object { Write-Host $_ } }
        throw "VMess smoke failed: curl exit=$curlExit status=$status body='$body'"
    }

    Write-Host "PASS: VMess + TLS + WS + aes-128-gcm returned HTTP $status and body '$body'"
    $passed = $true
} catch {
    Write-Host "FAIL: $($_.Exception.Message)"
    Write-LogTail $serverErr
    Write-LogTail $clientErr
    throw
} finally {
    if ($clientProc -and -not $clientProc.HasExited) { Stop-Process -Id $clientProc.Id -Force -ErrorAction SilentlyContinue }
    if ($serverProc -and -not $serverProc.HasExited) { Stop-Process -Id $serverProc.Id -Force -ErrorAction SilentlyContinue }
    if ($originJob) {
        Stop-Job -Job $originJob -ErrorAction SilentlyContinue
        Remove-Job -Job $originJob -Force -ErrorAction SilentlyContinue
    }
    if ($passed -and -not $KeepTemp) {
        Remove-Item -LiteralPath $workDir -Recurse -Force -ErrorAction SilentlyContinue
    } elseif (-not $passed) {
        Write-Host "Leaving logs in $workDir"
    } elseif ($KeepTemp) {
        Write-Host "Kept temp files in $workDir"
    }
}

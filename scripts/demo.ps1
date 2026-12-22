param(
    [Parameter(Mandatory=$true)]
    [ValidateSet('start','stop')]
    [string]$Action
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Set-Location -LiteralPath $root
$run = Join-Path $root '.run'
$mysqlData = Join-Path $run 'mysql'
$mysqlBin = 'D:\Mysql\mysql server\bin'
if ($env:LAB_MYSQL_BIN) { $mysqlBin = $env:LAB_MYSQL_BIN }
$mysqlClient = Join-Path $mysqlBin 'mysql.exe'
$stateFile = Join-Path $run 'demo-processes.json'
$state = @{}
$started = [Collections.Generic.List[string]]::new()

if (!(Test-Path -LiteralPath (Join-Path $mysqlData 'mysql') -PathType Container)) {
    throw "Existing demo database not found at $mysqlData."
}
$env:TEMP = Join-Path $run 'tmp'
$env:TMP = $env:TEMP
New-Item -ItemType Directory -Path $env:TEMP -Force | Out-Null
$lock = [IO.File]::Open((Join-Path $run 'demo.lock'), 'OpenOrCreate', 'ReadWrite', 'None')

function Save-State {
    $state | ConvertTo-Json -Depth 4 | Set-Content -LiteralPath $stateFile -Encoding UTF8
}

function Owned-Process($name) {
    $record = $state[$name]
    if (!$record) { return }
    $process = Get-Process -Id $record.Id -ErrorAction SilentlyContinue
    if ($process -and $process.StartTime.ToUniversalTime().Ticks.ToString() -eq $record.Started -and
        $process.Path -eq $record.Executable) {
        return $process
    }
}

function Port-Open($address, $port) {
    $client = [Net.Sockets.TcpClient]::new()
    try {
        $task = $client.ConnectAsync($address, $port)
        return ($task.Wait(500) -and $client.Connected)
    } catch { return $false }
    finally { $client.Dispose() }
}

function Wait-Ready($name, [scriptblock]$check) {
    for ($attempt = 0; $attempt -lt 45; $attempt++) {
        if (!(Owned-Process $name)) { throw "$name exited. See .run/$name-demo.log and .run/$name-demo-error.log." }
        if (& $check) { return }
        Start-Sleep -Seconds 1
    }
    throw "$name did not become ready. See .run/$name-demo.log and .run/$name-demo-error.log."
}

function Start-ServiceProcess($name, $program, $arguments, $directory, $address, $port) {
    if (Owned-Process $name) { return }
    if (Port-Open $address $port) { throw "Port $address`:$port is in use by an unmanaged process." }
    $process = Start-Process -FilePath $program -ArgumentList $arguments -WorkingDirectory $directory `
        -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $run "$name-demo.log") `
        -RedirectStandardError (Join-Path $run "$name-demo-error.log")
    $state[$name] = @{ Id=$process.Id; Started=$process.StartTime.ToUniversalTime().Ticks.ToString(); Executable=$program; Address=$address }
    $started.Add($name)
    Save-State
}

function Database-Command($sql) {
    $sql | & $mysqlClient --no-defaults --protocol=TCP -h 127.0.0.1 -P 33361 -u root
    if ($LASTEXITCODE -ne 0) { throw 'MySQL command failed.' }
}

function Stop-ServiceProcess($name) {
    $process = Owned-Process $name
    if ($process) {
        if ($name -eq 'mysql') {
            Database-Command 'SHUTDOWN'
        } elseif ($name -eq 'redis') {
            & $redisCli -h 127.0.0.1 -p 6379 SHUTDOWN NOSAVE
            if ($LASTEXITCODE -ne 0) { throw 'Redis shutdown failed.' }
        } else {
            Stop-Process -InputObject $process
        }
        if (!$process.WaitForExit(20000)) { throw "$name did not stop within 20 seconds." }
    }
    $state.Remove($name)
    Save-State
}

function Get-LanAddress {
    $interfaces = [Net.NetworkInformation.NetworkInterface]::GetAllNetworkInterfaces() |
        Where-Object { $_.OperationalStatus -eq 'Up' } |
        Sort-Object { $_.NetworkInterfaceType -ne 'Wireless80211' }
    foreach ($interface in $interfaces) {
        $properties = $interface.GetIPProperties()
        $gateway = $properties.GatewayAddresses | Where-Object {
            $_.Address.AddressFamily -eq 'InterNetwork' -and $_.Address.ToString() -ne '0.0.0.0'
        }
        if (!$gateway) { continue }
        foreach ($ip in $properties.UnicastAddresses) {
            if ($ip.Address.AddressFamily -ne 'InterNetwork' -or $ip.Address.ToString().StartsWith('169.254.')) { continue }
            $bytes = $ip.Address.GetAddressBytes()
            $mask = $ip.IPv4Mask.GetAddressBytes()
            $network = for ($i=0; $i -lt 4; $i++) { $bytes[$i] -band $mask[$i] }
            $prefix = (($mask | ForEach-Object { [Convert]::ToString($_,2) }) -join '').Replace('0','').Length
            return @{ Address=$ip.Address.ToString(); Network=($network -join '.'); Prefix=$prefix }
        }
    }
}

function Web-Ready($url) {
    try { return ((Invoke-WebRequest -Uri $url -UseBasicParsing -TimeoutSec 2).StatusCode -eq 200) }
    catch { return $false }
}

try {
    if (Test-Path -LiteralPath $stateFile) {
        $saved = Get-Content -LiteralPath $stateFile -Raw | ConvertFrom-Json
        foreach ($entry in $saved.PSObject.Properties) { $state[$entry.Name] = $entry.Value }
    }
    $redisServer = Get-ChildItem (Join-Path $run 'redis') -Recurse -Filter redis-server.exe | Select-Object -First 1
    $redisCli = if ($redisServer) { Join-Path $redisServer.DirectoryName 'redis-cli.exe' }
    if ($Action -eq 'stop') {
        foreach ($name in 'mobile','backend','redis','mysql') { Stop-ServiceProcess $name }
        Write-Host 'Demo stopped. MySQL data retained in .run/mysql.'
        return
    }

    $mysqld = Join-Path $mysqlBin 'mysqld.exe'
    $java = (Get-Command java.exe).Source
    $node = (Get-Command node.exe).Source
    $jar = Join-Path $root 'target\consumables-0.1.0.jar'
    $frontend = Join-Path $root 'frontend\dist'
    foreach ($path in @($mysqld,$mysqlClient,$redisCli,$jar,(Join-Path $frontend 'index.html'))) {
        if (!$path -or !(Test-Path -LiteralPath $path)) { throw "Missing demo dependency: $path" }
    }

    Start-ServiceProcess 'mysql' $mysqld @('--no-defaults',("--datadir=`"$mysqlData`""),
        ("--tmpdir=`"$env:TEMP`""),'--bind-address=127.0.0.1','--port=33361','--mysqlx=0',
        '--skip-log-bin',("--pid-file=`"$run\mysql.pid`""),("--log-error=`"$run\mysql.log`"")) $root '127.0.0.1' 33361
    Wait-Ready 'mysql' { Port-Open '127.0.0.1' 33361 }

    Start-ServiceProcess 'redis' $redisServer.FullName @('--bind','127.0.0.1','--port','6379','--save','""',
        '--appendonly','no') $redisServer.DirectoryName '127.0.0.1' 6379
    Wait-Ready 'redis' { (Port-Open '127.0.0.1' 6379) -and ((& $redisCli PING) -eq 'PONG') }

    if (!(Owned-Process 'backend')) {
        $password = [Guid]::NewGuid().ToString('N')
        Database-Command ("CREATE USER IF NOT EXISTS 'lab_demo_launcher'@'127.0.0.1' IDENTIFIED BY '$password'; " +
            "ALTER USER 'lab_demo_launcher'@'127.0.0.1' IDENTIFIED BY '$password'; " +
            "GRANT ALL ON lab_consumables.* TO 'lab_demo_launcher'@'127.0.0.1';")
        $env:LAB_DB_URL = 'jdbc:mysql://127.0.0.1:33361/lab_consumables'
        $env:LAB_DB_USER = 'lab_demo_launcher'
        $env:LAB_DB_PASSWORD = $password
        $env:LAB_REDIS_HOST = '127.0.0.1'
        $env:LAB_REDIS_PORT = '6379'
        $static = ([uri]($frontend + '\')).AbsoluteUri
        Start-ServiceProcess 'backend' $java @(("-Djava.io.tmpdir=`"$env:TEMP`""),'-XX:-UsePerfData','-jar',
            ("`"$jar`""),'--server.address=127.0.0.1','--server.port=38081',
            "--spring.web.resources.static-locations=$static") $root '127.0.0.1' 38081
    }
    Wait-Ready 'backend' { Web-Ready 'http://127.0.0.1:38081/' }
    Write-Host 'Computer: http://127.0.0.1:38081/'

    $lan = Get-LanAddress
    if (!$lan) {
        Stop-ServiceProcess 'mobile'
        Write-Warning 'No active LAN IPv4 address. Connect to Wi-Fi and run Start again for phone access.'
        return
    }
    if ($state['mobile'] -and $state['mobile'].Address -ne $lan.Address) { Stop-ServiceProcess 'mobile' }
    $proxy = Join-Path $PSScriptRoot 'mobile-preview.cjs'
    Start-ServiceProcess 'mobile' $node @(("`"$proxy`""),$lan.Address,$lan.Network,$lan.Prefix) $root $lan.Address 38182
    $mobile = "http://$($lan.Address):38182/"
    Wait-Ready 'mobile' { Web-Ready $mobile }
    Write-Host "Phone:    $mobile (same Wi-Fi)"
} catch {
    for ($i = $started.Count - 1; $i -ge 0; $i--) {
        try { Stop-ServiceProcess $started[$i] } catch { Write-Warning $_.Exception.Message }
    }
    throw
} finally {
    $lock.Dispose()
}

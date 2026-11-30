param(
    [string]$OutputPath = '../../.superpowers/sdd/browser-core-reconciliation.json',
    [string]$EnvPath = '../../.env',
    [string]$DatabaseName = 'agromall_test'
)

$ErrorActionPreference = 'Stop'
$resolvedOutput = [System.IO.Path]::GetFullPath($(if ([System.IO.Path]::IsPathRooted($OutputPath)) { $OutputPath } else { Join-Path $PSScriptRoot $OutputPath }))
$resolvedEnv = [System.IO.Path]::GetFullPath($(if ([System.IO.Path]::IsPathRooted($EnvPath)) { $EnvPath } else { Join-Path $PSScriptRoot $EnvPath }))

function Read-DotEnv([string]$Path) {
    $values = @{}
    foreach ($line in [System.IO.File]::ReadAllLines($Path)) {
        if ($line -match '^\s*([^#=][^=]*)=(.*)$') {
            $key = $matches[1].Trim()
            $value = $matches[2].Trim()
            if ($value.Length -ge 2 -and (($value.StartsWith('"') -and $value.EndsWith('"')) -or ($value.StartsWith("'") -and $value.EndsWith("'")))) {
                $value = $value.Substring(1, $value.Length - 2)
            }
            $values[$key] = $value
        }
    }
    return $values
}

function Invoke-RedisRead([string]$HostName, [int]$Port, [string]$Password, [string[]]$Command) {
    $client = [System.Net.Sockets.TcpClient]::new()
    try {
        $client.Connect($HostName, $Port)
        $stream = $client.GetStream()
        $reader = [System.IO.StreamReader]::new($stream, [System.Text.Encoding]::UTF8, $false, 1024, $true)

        function Send-Resp([string[]]$Parts) {
            $lines = @("*$($Parts.Count)`r`n")
            foreach ($part in $Parts) { $lines += "`$$([System.Text.Encoding]::UTF8.GetByteCount($part))`r`n$part`r`n" }
            $bytes = [System.Text.Encoding]::UTF8.GetBytes(($lines -join ''))
            $stream.Write($bytes, 0, $bytes.Length)
            $stream.Flush()
        }

        function Read-Resp {
            $prefix = $reader.Read()
            if ($prefix -lt 0) { throw 'Redis closed the connection before returning a response.' }
            $line = $reader.ReadLine()
            switch ([char]$prefix) {
                '+' { return $line }
                '-' { throw "Redis error: $line" }
                ':' { return [long]$line }
                '$' {
                    $length = [int]$line
                    if ($length -lt 0) { return $null }
                    $buffer = [char[]]::new($length)
                    $read = 0
                    while ($read -lt $length) { $n = $reader.Read($buffer, $read, $length - $read); if ($n -le 0) { throw 'Incomplete Redis bulk response.' }; $read += $n }
                    [void]$reader.ReadLine()
                    return (-join $buffer)
                }
                '*' {
                    $count = [int]$line
                    if ($count -lt 0) { return $null }
                    $items = [System.Collections.Generic.List[object]]::new()
                    for ($i = 0; $i -lt $count; $i++) { $items.Add((Read-Resp)) }
                    return ,$items.ToArray()
                }
                default { throw "Unexpected Redis response type: $([char]$prefix)" }
            }
        }

        if ($Password) { Send-Resp @('AUTH', $Password); [void](Read-Resp) }
        Send-Resp $Command
        return Read-Resp
    } finally {
        if ($reader) { $reader.Dispose() }
        $client.Dispose()
    }
}

if (-not (Test-Path -LiteralPath $resolvedEnv)) { throw 'Environment file was not found.' }
$config = Read-DotEnv $resolvedEnv
foreach ($required in @('AGROMALL_DB_URL','AGROMALL_DB_USERNAME','AGROMALL_DB_PASSWORD','AGROMALL_REDIS_HOST','AGROMALL_REDIS_PORT')) {
    if (-not $config.ContainsKey($required)) { throw "Missing required environment setting: $required" }
}

$dbUri = [Uri]($config['AGROMALL_DB_URL'] -replace '^jdbc:', '')
$dbHost = $dbUri.Host
$dbPort = if ($dbUri.Port -gt 0) { $dbUri.Port } else { 3306 }
$mysql = 'E:/mysql/mysql/mysql-8.0.25-winx64/bin/mysql.exe'
if (-not (Test-Path -LiteralPath $mysql)) { $mysql = (Get-Command mysql.exe -ErrorAction Stop).Source }

$query = @"
SELECT JSON_OBJECT(
  'fund', (SELECT JSON_OBJECT('platform_business_id',platform_business_id,'balance',balance,'frozen_amount',frozen_amount) FROM platform_fund_account WHERE platform_business_id=1),
  'inventory', (SELECT JSON_OBJECT('platform_product_id',platform_product_id,'available_stock',available_stock,'activity_reserved_stock',activity_reserved_stock,'order_locked_stock',order_locked_stock) FROM platform_inventory WHERE platform_product_id=357),
  'products', (SELECT JSON_ARRAYAGG(JSON_OBJECT('id',id,'owner_type',owner_type,'farmer_id',farmer_id,'platform_business_id',platform_business_id,'source_product_id',source_product_id,'name',name,'stock',stock)) FROM product WHERE id IN (357,187)),
  'procurement', (SELECT JSON_OBJECT('id',id,'farmer_id',farmer_id,'source_product_id',source_product_id,'platform_product_id',platform_product_id,'quantity',quantity,'status',status,'total_amount',total_amount) FROM platform_procurement WHERE id=91),
  'orders', (SELECT JSON_ARRAYAGG(JSON_OBJECT('id',id,'status',status,'seller_type',seller_type,'order_type',order_type,'platform_business_id',platform_business_id,'buyer_id',buyer_id,'total_amount',total_amount)) FROM orders WHERE id IN (195,196)),
  'order_items', (SELECT JSON_ARRAYAGG(JSON_OBJECT('order_id',order_id,'product_id',product_id,'product_name',product_name,'unit_price',unit_price,'quantity',quantity,'subtotal',subtotal)) FROM order_items WHERE order_id IN (195,196)),
  'seckill_activity', (SELECT JSON_OBJECT('id',id,'status',status,'product_id',product_id,'total_stock',total_stock,'remaining_stock',remaining_stock,'platform_business_id',platform_business_id) FROM seckill_activity WHERE id=149),
  'seckill_orders', (SELECT JSON_ARRAYAGG(JSON_OBJECT('activity_id',activity_id,'order_id',order_id,'buyer_id',buyer_id,'quantity',quantity)) FROM seckill_orders WHERE activity_id=149 OR order_id IN (195,196)),
  'stock_ledger', (SELECT JSON_ARRAYAGG(JSON_OBJECT('id',id,'platform_product_id',platform_product_id,'type',type,'quantity',quantity,'available_after',available_after,'activity_reserved_after',activity_reserved_after,'order_locked_after',order_locked_after,'reference_type',reference_type,'reference_id',reference_id)) FROM platform_stock_ledger WHERE platform_product_id=357 AND (reference_id IN (91,149,195,196) OR type LIKE '%PROCUREMENT%' OR type LIKE '%SECKILL%' OR type LIKE '%ORDER%'))
) AS reconciliation;
"@

$priorMysqlPwd = $env:MYSQL_PWD
try {
    $env:MYSQL_PWD = $config['AGROMALL_DB_PASSWORD']
    $dbJson = & $mysql --protocol=TCP --host=$dbHost --port=$dbPort "--user=$($config['AGROMALL_DB_USERNAME'])" "--database=$DatabaseName" --batch --raw --skip-column-names "--execute=$query" 2>&1
    if ($LASTEXITCODE -ne 0 -or -not $dbJson) { Write-Error ($dbJson -join "`n"); throw 'Read-only MySQL reconciliation query failed.' }
} finally {
    $env:MYSQL_PWD = $priorMysqlPwd
}

$db = $dbJson | ConvertFrom-Json
$redisHost = $config['AGROMALL_REDIS_HOST']
$redisPort = [int]$config['AGROMALL_REDIS_PORT']
$redisPassword = $config['AGROMALL_REDIS_PASSWORD']
$redisStock = Invoke-RedisRead $redisHost $redisPort $redisPassword @('GET','agromall:test:seckill:stock:149')
$redisBuyers = Invoke-RedisRead $redisHost $redisPort $redisPassword @('SMEMBERS','agromall:test:seckill:buyers:149')
$buyerIds = @($redisBuyers | ForEach-Object { [long]$_ } | Sort-Object -Unique)

$actual = [ordered]@{
    fund = $db.fund
    inventory = $db.inventory
    products = @($db.products | Sort-Object id)
    procurement = $db.procurement
    orders = @($db.orders | Sort-Object id)
    orderItems = @($db.order_items | Sort-Object order_id)
    seckillActivity = $db.seckill_activity
    seckillOrders = @($db.seckill_orders | Sort-Object buyer_id)
    stockLedger = @($db.stock_ledger)
    redis = [ordered]@{ activityStock = $redisStock; buyerIds = $buyerIds }
}

$expected = [ordered]@{
    activityId = 149; platformProductId = 357; sourceProductId = 187; procurementId = 91
    cancelledOrderId = 195; completedOrderId = 196; fundBalance = '700.00'; fundFrozenAmount = '0.00'
    availableStock = 99; activityReservedStock = 0; orderLockedStock = 0
    sourceProductStock = 1900; redisActivityStock = $null; redisBuyerIds = @(165,166)
}
$checks = [ordered]@{
    platformFund = ($actual.fund.balance -eq $expected.fundBalance -and $actual.fund.frozen_amount -eq $expected.fundFrozenAmount)
    inventory = ($actual.inventory.available_stock -eq $expected.availableStock -and $actual.inventory.activity_reserved_stock -eq $expected.activityReservedStock -and $actual.inventory.order_locked_stock -eq $expected.orderLockedStock)
    sourceProductStock = (@($actual.products | Where-Object id -eq 187 | Select-Object -ExpandProperty stock)[0] -eq $expected.sourceProductStock)
    procurementLinks = ($actual.procurement.id -eq 91 -and $actual.procurement.source_product_id -eq 187 -and $actual.procurement.platform_product_id -eq 357)
    orderStatuses = ((@($actual.orders | Where-Object id -eq 195)[0].status -eq 'CANCELLED') -and (@($actual.orders | Where-Object id -eq 196)[0].status -eq 'COMPLETED'))
    activityStock = ($actual.seckillActivity.id -eq 149 -and $actual.seckillActivity.product_id -eq 357 -and $actual.seckillActivity.status -eq 'ENDED' -and $actual.seckillActivity.remaining_stock -eq 0 -and $redisStock -eq $null -and $actual.inventory.activity_reserved_stock -eq 0)
    redisBuyers = (@(165,166 | Where-Object { $_ -notin $buyerIds }).Count -eq 0)
}

$evidence = [ordered]@{
    queriedAt = [DateTimeOffset]::Now.ToString('o')
    environment = [ordered]@{ database = $DatabaseName; databaseHost = $dbHost; redisHost = $redisHost; redisPort = $redisPort; redisPrefix = 'agromall:test:' }
    actual = $actual
    expected = $expected
    matches = $checks
    allExpectedChecksMatch = (@($checks.Values | Where-Object { -not $_ }).Count -eq 0)
    notes = @('仅执行 SELECT、Redis GET、Redis SMEMBERS。', 'MySQL 密码和 Redis 密码仅在当前进程内存中使用，不写入证据文件。')
}

$parent = Split-Path -Parent $resolvedOutput
New-Item -ItemType Directory -Force -Path $parent | Out-Null
$evidence | ConvertTo-Json -Depth 12 | Set-Content -LiteralPath $resolvedOutput -Encoding UTF8
Write-Output "Evidence written: $resolvedOutput"
Write-Output "All expected checks match: $($evidence.allExpectedChecksMatch)"

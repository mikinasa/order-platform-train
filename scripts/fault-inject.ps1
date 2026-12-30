param([string]$MysqlPwd = '', [string]$Mode = 'all')
. (Join-Path $PSScriptRoot 'common.ps1')
if (-not $MysqlPwd) { $MysqlPwd = Read-Host 'MySQL root password' }
$env:MYSQL_PWD = $MysqlPwd

function Invoke-Sql([string]$Sql) {
  ('USE orderplatform; ' + $Sql) | mysql -h 127.0.0.1 -P 3306 -u root --default-character-set=utf8mb4
  if ($LASTEXITCODE -ne 0) { throw 'mysql execution failed' }
}

if ($Mode -in @('pending', 'all')) {
  $token = Get-Token -Username 'ceshi' -Password 'admin123'
  $orders = Api-Call -Token $token -Path '/order/order/list?pageNo=1&pageSize=1'
  $orderNo = $orders.Json.result.records[0].orderNo
  $mid = 'fault-pending-' + [Guid]::NewGuid().ToString('N')
  $payload = @{ messageId=$mid; orderNo=$orderNo; userId='ceshi'; productId='100004'; quantity=1 } | ConvertTo-Json -Compress
  Invoke-Sql ("INSERT IGNORE INTO ord_message_log(id,message_id,topic,status,payload,retry_count,create_time) VALUES('" + $mid + "','" + $mid + "','order.created.queue','PENDING','" + $payload + "',0,NOW());")
  Write-Output "[INJECT] pending outbox: $mid (run retryPendingMessageJob)"
}

if ($Mode -in @('timeout', 'all')) {
  $token = Get-Token -Username 'ceshi' -Password 'admin123'
  $req = 'fault-to-' + [Guid]::NewGuid().ToString('N')
  $created = Api-Call -Token $token -Method Post -Path '/order/order/create' -Body @{ productId='100004'; quantity=1; requestId=$req }
  $orderNo = $created.Json.result
  Invoke-Sql ("UPDATE ord_order SET create_time = DATE_SUB(NOW(), INTERVAL 40 MINUTE) WHERE order_no = '" + $orderNo + "';")
  Write-Output "[INJECT] timeout order: $orderNo (run closeTimeoutOrderJob)"
}

if ($Mode -in @('lowstock', 'all')) {
  Invoke-Sql "UPDATE ord_product SET stock = 1 WHERE id = '100005';"
  Write-Output '[INJECT] low stock: SKU 100005 stock=1 (run stockAlertJob)'
}

if ($Mode -in @('dlq', 'all')) {
  $auth = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes('admin:admin123'))
  $evt = @{ messageId='fault-dlq'; orderNo='FAULT-1'; userId='ceshi'; productId='100004'; quantity=1 } | ConvertTo-Json -Compress
  $body = @{ properties=@{ content_type='application/json' }; payload=$evt } | ConvertTo-Json -Depth 4 -Compress
  $r = Invoke-WebRequest -UseBasicParsing -Method Post -Uri 'http://localhost:15672/api/queues/%2F/order.dlx.queue/publish' -Headers @{ Authorization = ('Basic ' + $auth) } -Body $body -ContentType 'application/json'
  Write-Output ("[INJECT] dlq message status=" + $r.StatusCode + " (run /order/order/dlq/retry)")
}
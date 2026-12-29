$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [Text.Encoding]::UTF8
. "$PSScriptRoot\common.ps1"

$pass = 0
$fail = 0
function Check([string]$name, [bool]$ok, [string]$detail = '') {
  if ($ok) {
    $script:pass++
    Write-Host "[PASS] $name $detail"
  } else {
    $script:fail++
    Write-Host "[FAIL] $name $detail"
  }
}

function Get-OrderRow([string]$Token, [string]$OrderNo) {
  $r = Api-Call -Token $Token -Path ('/order/order/list?orderNo=' + $OrderNo + '&pageNo=1&pageSize=10')
  return @($r.Json.result.records)[0]
}

$token = Get-Token
Write-Host '[INFO] token acquired'

# A1 
$r = Api-Call -Token $token -Path '/order/address/list?pageNo=1&pageSize=50'
$addresses = @($r.Json.result.records)
Check 'address list seeded' ($r.Json.success -and $addresses.Count -ge 1) "(count=$($addresses.Count))"

# A2  + 
foreach ($item in @(@('100001', 2), @('100002', 1))) {
  $null = Api-Call -Method Post -Token $token -Path "/order/cart/add?productId=$($item[0])&quantity=$($item[1])"
}
$r = Api-Call -Token $token -Path '/order/cart/list?pageNo=1&pageSize=50'
$cart = @($r.Json.result.records)
Check 'cart items added' ($cart.Count -ge 2) "(count=$($cart.Count))"

$requestId = 'EXT-' + [Guid]::NewGuid().ToString('N')
$batchBody = @{
  addressId = 'addr-default-admin'
  couponId = 'cu-admin-100-20'
  requestId = $requestId
  items = @(@{ productId = '100001'; quantity = 2 }, @{ productId = '100002'; quantity = 1 })
}
$r = Api-Call -Method Post -Token $token -Path '/order/order/createBatch' -Body $batchBody
Check 'batch order created' ($r.Json.success -and $r.Json.result) "(code=$($r.Json.code), traceId=$($r.TraceId))"
$orderNo = [string]$r.Json.result

$r = Api-Call -Method Post -Token $token -Path '/order/order/createBatch' -Body $batchBody
Check 'batch order idempotent' ($r.Json.code -eq 409) "(code=$($r.Json.code))"

$order = Get-OrderRow $token $orderNo
Check 'address snapshot written' ((-not [string]::IsNullOrWhiteSpace($order.receiver)) -and $order.phone -eq '13800138000')
Check 'amount split + coupon applied' ([double]$order.goodsAmount -eq 697 -and [double]$order.discountAmount -eq 20 -and [double]$order.totalAmount -eq 677 -and $order.couponCode -eq 'C100-20') "(goods=$($order.goodsAmount), discount=$($order.discountAmount), total=$($order.totalAmount))"

$r = Api-Call -Token $token -Path "/order/order/items/$orderNo"
Check 'batch order has 2 items' (@($r.Json.result).Count -eq 2)

$r = Api-Call -Token $token -Path ('/order/stock/log/list?bizType=ORDER_DEDUCT&bizNo=' + $orderNo)
Check 'stock log written per SKU' (@($r.Json.result.records).Count -eq 2)

$r = Api-Call -Token $token -Path '/order/coupon/my?status=USED'
Check 'coupon consumed on batch order' (@($r.Json.result | Where-Object { $_.coupon_id -eq 'coupon-100-20' }).Count -eq 1)

$r = Api-Call -Method Post -Token $token -Path "/order/order/cancel/$orderNo"
Check 'batch order cancelled' ($r.Json.success)
$r = Api-Call -Token $token -Path '/order/coupon/my?status=UNUSED'
Check 'coupon restored after cancel' (@($r.Json.result | Where-Object { $_.id -eq 'cu-admin-100-20' }).Count -eq 1)

# A4 
$req2 = 'EXT-' + [Guid]::NewGuid().ToString('N')
$r = Api-Call -Method Post -Token $token -Path '/order/order/create' -Body @{ productId = '100001'; quantity = 1; requestId = $req2 }
$refundOrder = [string]$r.Json.result
Check 'single order for refund created' ($r.Json.success -and $refundOrder)
$null = Api-Call -Method Post -Token $token -Path "/order/order/pay/$refundOrder"
$r = Api-Call -Method Post -Token $token -Path '/order/refund/apply' -Body @{ orderNo = $refundOrder; reason = 'quality issue' }
Check 'refund applied' ($r.Json.success) "(refundNo=$($r.Json.result))"
$refundNo = [string]$r.Json.result
$r = Api-Call -Token $token -Path ('/order/refund/list?orderNo=' + $refundOrder)
Check 'refund status APPLYING' (@($r.Json.result.records | Where-Object { $_.status -eq 'APPLYING' }).Count -eq 1)
$r = Api-Call -Token $token -Path '/order/refund/tasks'
$task = @($r.Json.result | Where-Object { $_.refundNo -eq $refundNo })[0]
Check 'flowable task created' ($null -ne $task)
$r = Api-Call -Method Post -Token $token -Path '/order/refund/tasks/complete' -Body @{ taskId = $task.taskId; approve = $true; comment = 'quality issue' }
Check 'flowable audit approved' ($r.Json.result -eq 'APPROVED')
$refundRow = Get-OrderRow $token $refundOrder
Check 'order status REFUNDED' ($refundRow.status -eq 'REFUNDED')

# A5 Redis Lua  + 
$limitHit = $false
for ($i = 0; $i -lt 22; $i++) {
  $r = Api-Call -Method Post -Token $token -Path '/order/coupon/claim/coupon-100-20'
  if ($r.Json.code -eq 429) { $limitHit = $true; break }
}
Check 'rate limit returns 429' $limitHit
$r = Api-Call -Token $token -Path '/order/audit/list?pageNo=1&pageSize=50&bizType=RATE_LIMIT_REJECT'
Check 'rate limit rejection audited' (@($r.Json.result.records).Count -ge 1)
$r = Api-Call -Token $token -Path '/order/audit/list?pageNo=1&pageSize=50'
$details = (@($r.Json.result.records) | ForEach-Object { [string]$_.detail }) -join ' | '
Check 'audit detail has no raw phone' (-not $details.Contains('13800138000'))

Write-Host "--- SUMMARY: PASS=$pass FAIL=$fail ---"
if ($fail -gt 0) { exit 1 }

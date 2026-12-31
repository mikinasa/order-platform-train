# 全链路接口回归：登录 -> 商品 -> 下单/幂等 -> 履约状态机 -> 轨迹 -> 流水 -> 消息 -> 导出 -> 抢购取消
. (Join-Path $PSScriptRoot 'common.ps1')

$pass = 0; $fail = 0; $traceIds = @()
function Assert-Ok([string]$Name, [object]$Resp, [int]$ExpectedCode = 200) {
  if ($Resp.TraceId) { $script:traceIds += $Resp.TraceId }
  $code = [int]$Resp.Json.code
  if ($code -eq $ExpectedCode) {
    Write-Output "[PASS] $Name (code=$code, traceId=$($Resp.TraceId))"
    $script:pass++
  } else {
    Write-Output "[FAIL] $Name expected=$ExpectedCode actual=$code body=$($Resp.Raw)"
    $script:fail++
  }
}

$T = Get-RoleTokens
$cus = $T.ceshi; $ful = $T.lisi; $ops = $T.wangwu; $pm = $T.zhangsan
Write-Output "[INFO] token acquired"

$products = Api-Call -Token $cus -Path '/order/product/list?pageNo=1&pageSize=20&status=1'
Assert-Ok 'product list' $products
$productId = '100004'

$requestId = 'reg-' + [Guid]::NewGuid().ToString('N')
$created = Api-Call -Token $cus -Method Post -Path '/order/order/create' -Body @{ productId=$productId; quantity=1; requestId=$requestId }
Assert-Ok 'create order' $created
$orderNo = $created.Json.result
if (-not $orderNo) { throw 'create order returned no orderNo' }

$dup = Api-Call -Token $cus -Method Post -Path '/order/order/create' -Body @{ productId=$productId; quantity=1; requestId=$requestId }
Assert-Ok 'duplicate requestId rejected' $dup 409

$items = Api-Call -Token $cus -Path "/order/order/items/$orderNo"
Assert-Ok 'order items' $items
$traces = Api-Call -Token $cus -Path "/order/order/traces/$orderNo"
Assert-Ok 'status traces before transition' $traces
$pay = Api-Call -Token $cus -Method Post -Path ('/order/order/pay/' + $orderNo)
Assert-Ok 'pay CREATED PAID' $pay
$ship = Api-Call -Token $ful -Method Post -Path ('/order/order/ship/' + $orderNo)
Assert-Ok 'ship PAID SHIPPED' $ship
$complete = Api-Call -Token $ful -Method Post -Path ('/order/order/complete/' + $orderNo)
Assert-Ok 'complete SHIPPED COMPLETED' $complete
$illegal = Api-Call -Token $cus -Method Post -Path ('/order/order/pay/' + $orderNo)
Assert-Ok 'illegal transition rejected' $illegal 409
$tracesAfter = Api-Call -Token $cus -Path ('/order/order/traces/' + $orderNo)
Assert-Ok 'status traces recorded' $tracesAfter
if (@($tracesAfter.Json.result).Count -lt 3) { Write-Output '[FAIL] expected at least 3 status transitions'; $fail++ } else { Write-Output '[PASS] status transition count >= 3'; $pass++ }

$stock = Api-Call -Token $ful -Path ('/order/stock/log/list?bizNo=' + $orderNo)
Assert-Ok 'stock log recorded' $stock
$filtered = Api-Call -Token $cus -Path '/order/order/list?status=COMPLETED&pageNo=1&pageSize=10'
Assert-Ok 'order filter by status' $filtered
$msgs = Api-Call -Token $ops -Path '/order/message/list?status=CONSUMED&pageNo=1&pageSize=5'
Assert-Ok 'consumed outbox messages' $msgs
$detail1 = Api-Call -Token $pm -Path ('/order/product/queryById/' + $productId)
$detail2 = Api-Call -Token $pm -Path ('/order/product/queryById/' + $productId)
Assert-Ok 'product detail cached' $detail2
$cacheKey = 'ord:product:detail:' + $productId
$cached = & $Global:REDIS_CLI -h 127.0.0.1 -p 6379 EXISTS $cacheKey
if ("$cached" -eq '1') { Write-Output '[PASS] product detail cached in Redis'; $pass++ } else { Write-Output '[FAIL] product detail cache key missing'; $fail++ }
$csv = Api-Call -Token $cus -Path '/order/order/export?limit=10'
if ($csv.Raw -match 'orderNo' -and $csv.Raw -match $orderNo) { Write-Output '[PASS] CSV export contains order'; $pass++ } else { Write-Output '[FAIL] CSV export missing order'; $fail++ }

$flashReq = 'flash-' + [Guid]::NewGuid().ToString('N')
$flash = Api-Call -Token $cus -Method Post -Path '/order/order/flash' -Body @{ productId=$productId; quantity=1; requestId=$flashReq }
Assert-Ok 'flash order Lua prededuct' $flash
$flashNo = $flash.Json.result
$cancel = Api-Call -Token $cus -Method Post -Path ('/order/order/cancel/' + $flashNo)
Assert-Ok 'cancel flash order and rollback stock' $cancel

Write-Output ('--- SUMMARY: PASS=' + $pass + ' FAIL=' + $fail + ' ---')
Write-Output ('--- TRACE IDS: ' + (($traceIds | Select-Object -Unique) -join ', ') + ' ---')
if ($fail -gt 0) { exit 1 }

$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [Text.Encoding]::UTF8
. "$PSScriptRoot\common.ps1"

$pass = 0
$fail = 0
function Check([string]$name, [bool]$ok, [string]$detail = '') {
  if ($ok) { $script:pass++; Write-Host "[PASS] $name $detail" }
  else { $script:fail++; Write-Host "[FAIL] $name $detail" }
}
function New-PaidOrder([string]$Token, [string]$ProductId, [int]$Qty) {
  $r = Api-Call -Method Post -Token $Token -Path '/order/order/create' -Body @{ productId = $ProductId; quantity = $Qty; requestId = 'FLW-' + [Guid]::NewGuid().ToString('N') }
  if (-not $r.Json.success) { throw "create order failed: $($r.Raw)" }
  $no = [string]$r.Json.result
  $null = Api-Call -Method Post -Token $Token -Path ('/order/order/pay/' + $no)
  return $no
}
function Apply-Refund([string]$Token, [string]$OrderNo) {
  $r = Api-Call -Method Post -Token $Token -Path '/order/refund/apply' -Body @{ orderNo = $OrderNo; reason = 'flowable regression' }
  if (-not $r.Json.success) { throw "apply refund failed: $($r.Raw)" }
  return [string]$r.Json.result
}
function Get-Task([string]$Token, [string]$RefundNo) {
  $r = Api-Call -Token $Token -Path '/order/refund/tasks'
  return @($r.Json.result | Where-Object { $_.refundNo -eq $RefundNo })[0]
}
function Get-OrderRow([string]$Token, [string]$OrderNo) {
  $r = Api-Call -Token $Token -Path ('/order/order/list?orderNo=' + $OrderNo + '&pageNo=1&pageSize=10')
  return @($r.Json.result.records)[0]
}

$T = Get-RoleTokens
$cus = $T.ceshi; $ful = $T.lisi; $ops = $T.wangwu
Write-Host '[INFO] token acquired'

$r = Api-Call -Token $cus -Path '/order/refund/process/definition'
Check 'process definition deployed' ($r.Json.result.deployed -eq $true -and $r.Json.result.key -eq 'refundApproval') "(version=$($r.Json.result.version))"

# Case 1: amount <= 200 -> service review only
$o1 = New-PaidOrder $cus '100001' 1
$rf1 = Apply-Refund $cus $o1
Check 'case1 refund started (199)' (-not [string]::IsNullOrWhiteSpace($rf1))
$t1 = Get-Task $ful $rf1
Check 'case1 service task created' ($t1.taskKey -eq 'service_review') "(task=$($t1.taskName), assignee=$($t1.assignee))"
$r = Api-Call -Method Post -Token $ful -Path '/order/refund/tasks/complete' -Body @{ taskId = $t1.taskId; approve = $true; comment = 'agree' }
Check 'case1 approved in one step' ($r.Json.result -eq 'APPROVED') "(result=$($r.Json.result))"
Check 'case1 order REFUNDED' ((Get-OrderRow $cus $o1).status -eq 'REFUNDED')
$r = Api-Call -Token $cus -Path ('/order/refund/process/status?refundNo=' + $rf1)
Check 'case1 flow finished' ($r.Json.result.flowStatus -eq 'APPROVED' -and @($r.Json.result.historyTasks).Count -eq 1)

# Case 2: 200 < amount <= 1000 -> service + manager
$o2 = New-PaidOrder $cus '100002' 2
$rf2 = Apply-Refund $cus $o2
$t2 = Get-Task $ful $rf2
$r = Api-Call -Method Post -Token $ful -Path '/order/refund/tasks/complete' -Body @{ taskId = $t2.taskId; approve = $true; comment = 'agree' }
Check 'case2 routed to manager' ($r.Json.result -eq 'NEXT:manager_review') "(result=$($r.Json.result))"
$t2b = Get-Task $ful $rf2
Check 'case2 manager task active' ($t2b.taskKey -eq 'manager_review')
$r = Api-Call -Method Post -Token $ful -Path '/order/refund/tasks/complete' -Body @{ taskId = $t2b.taskId; approve = $true; comment = 'agree' }
Check 'case2 approved in two steps' ($r.Json.result -eq 'APPROVED')
Check 'case2 order REFUNDED' ((Get-OrderRow $cus $o2).status -eq 'REFUNDED')
$r = Api-Call -Token $cus -Path ('/order/refund/process/status?refundNo=' + $rf2)
Check 'case2 history has 2 nodes' (@($r.Json.result.historyTasks).Count -eq 2)

# Case 3: amount > 1000 -> service + manager + finance, reject at finance
$o3 = New-PaidOrder $cus '100002' 5
$rf3 = Apply-Refund $cus $o3
$t3 = Get-Task $ful $rf3
$null = Api-Call -Method Post -Token $ful -Path '/order/refund/tasks/complete' -Body @{ taskId = $t3.taskId; approve = $true; comment = 'agree' }
$t3b = Get-Task $ful $rf3
$r = Api-Call -Method Post -Token $ful -Path '/order/refund/tasks/complete' -Body @{ taskId = $t3b.taskId; approve = $true; comment = 'agree' }
Check 'case3 routed to finance' ($r.Json.result -eq 'NEXT:finance_review') "(result=$($r.Json.result))"
$t3c = Get-Task $ops $rf3
Check 'case3 finance task active' ($t3c.taskKey -eq 'finance_review')
$r = Api-Call -Method Post -Token $ops -Path '/order/refund/tasks/complete' -Body @{ taskId = $t3c.taskId; approve = $false; comment = 'reject' }
Check 'case3 rejected at finance' ($r.Json.result -eq 'REJECTED')
Check 'case3 order restored to PAID' ((Get-OrderRow $cus $o3).status -eq 'PAID')
$r = Api-Call -Token $cus -Path ('/order/refund/process/status?refundNo=' + $rf3)
Check 'case3 flow status REJECTED' ($r.Json.result.flowStatus -eq 'REJECTED' -and @($r.Json.result.historyTasks).Count -eq 3)

Write-Host "--- SUMMARY: PASS=$pass FAIL=$fail ---"
if ($fail -gt 0) { exit 1 }

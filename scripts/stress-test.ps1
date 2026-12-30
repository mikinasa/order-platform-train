param([int[]]$Levels = @(10, 50, 100, 200), [int]$TotalPerLevel = 100, [string]$ProductId = '100004')
. (Join-Path $PSScriptRoot 'common.ps1')
Add-Type -Path (Join-Path $PSScriptRoot 'OrderStressRunner.cs') -ReferencedAssemblies 'System.Net.Http','System.Core'

$token = Get-Token -Username 'ceshi' -Password 'admin123'
$url = "$Global:BASE/order/order/flash"
$report = Join-Path $PSScriptRoot '..\_runtime\stress-report.csv'
New-Item -ItemType Directory -Force -Path (Split-Path $report) | Out-Null
Set-Content -Path $report -Value 'concurrency,ok,fail,avgMs,p95Ms,approxQps' -Encoding utf8
foreach ($level in $Levels) {
  $line = [OrderStressRunner]::Run($url, $token, $ProductId, $TotalPerLevel, $level)
  Write-Output "concurrency=$level ok,fail,avgMs,p95Ms,approxQps=$line"
  Add-Content -Path $report -Value ($level.ToString() + ',' + $line) -Encoding utf8
}
Write-Output "report=$report"
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [Text.Encoding]::UTF8
$Global:BASE = 'http://localhost:9999'
$Global:REDIS_CLI = 'C:\Program Files\Redis\redis-cli.exe'
$Global:SIGNATURE_SECRET = 'dd05f1c54d63749eda95f9fa6d49v442a'

function Get-Token {
  param([string]$Username = 'admin', [string]$Password = 'admin123')
  $checkKey = [Guid]::NewGuid().ToString('N')
  $null = Invoke-WebRequest -UseBasicParsing -Uri "$Global:BASE/sys/randomImage/$checkKey"
  $md5 = [Security.Cryptography.MD5]::Create()
  $prefix = -join ($md5.ComputeHash([Text.Encoding]::UTF8.GetBytes("$checkKey$Global:SIGNATURE_SECRET")) | ForEach-Object { $_.ToString('x2') })
  $keys = & $Global:REDIS_CLI -h 127.0.0.1 -p 6379 KEYS "${prefix}*"
  if (-not $keys) { throw 'cannot read captcha from Redis' }
  $captcha = ($keys | Select-Object -First 1).Substring($prefix.Length)
  $aes = [Security.Cryptography.Aes]::Create()
  $aes.Mode = 'CBC'; $aes.Padding = 'PKCS7'
  $aes.Key = [Text.Encoding]::UTF8.GetBytes('1234567890adbcde')
  $aes.IV = [Text.Encoding]::UTF8.GetBytes('1234567890hjlkew')
  $bytes = [Text.Encoding]::UTF8.GetBytes($Password)
  $encrypted = $aes.CreateEncryptor().TransformFinalBlock($bytes, 0, $bytes.Length)
  $body = @{ username=$Username; password=[Convert]::ToBase64String($encrypted); checkKey=$checkKey; captcha=$captcha; rememberMe=$false } | ConvertTo-Json -Compress
  $r = Invoke-WebRequest -UseBasicParsing -Uri "$Global:BASE/sys/login" -Method Post -Body $body -ContentType 'application/json'
  $json = $r.Content | ConvertFrom-Json
  if (-not $json.success) { throw "login failed: $($json.message)" }
  return $json.result.token
}

function Get-RoleTokens {
  $t = @{}
  foreach ($u in @('zhangsan','ceshi','lisi','wangwu')) { $t[$u] = Get-Token -Username $u -Password 'admin123' }
  return $t
}
function Api-Call {
  param([string]$Method = 'GET', [string]$Path = '', [object]$Body = $null, [string]$Token = '')
  $headers = @{}
  if ($Token) { $headers['X-Access-Token'] = $Token }
  $opt = @{ Method=$Method; Uri="$Global:BASE$Path"; Headers=$headers; UseBasicParsing=$true }
  if ($null -ne $Body) {
    $opt['Body'] = [Text.Encoding]::UTF8.GetBytes(($Body | ConvertTo-Json -Depth 6 -Compress))
    $opt['ContentType'] = 'application/json; charset=utf-8'
  }
  $r = Invoke-WebRequest @opt
  $raw = [Text.Encoding]::UTF8.GetString($r.RawContentStream.ToArray())
  $json = $null
  if ($raw -and ($r.Headers['Content-Type'] -match 'json')) { $json = $raw | ConvertFrom-Json }
  return [pscustomobject]@{ Status=$r.StatusCode; TraceId=$r.Headers['X-Trace-Id']; Json=$json; Raw=$raw }
}
param(
  [string]$BaseUrl = 'http://localhost:8080',
  [int]$Count = 1000,
  [string]$Output = 'tests/load/output/buyer-tokens.json'
)
$ErrorActionPreference = 'Stop'
$tokens = [System.Collections.Generic.List[string]]::new()
for ($i = 1; $i -le $Count; $i++) {
  $username = 'loadbuyer{0:D4}' -f $i
  $password = 'LoadPassw0rd!'
  $body = @{ username = $username; password = $password; phone = ('1399000{0:D4}' -f $i) } | ConvertTo-Json
  try { Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/auth/register" -ContentType 'application/json' -Body $body | Out-Null }
  catch { if ($_.Exception.Response.StatusCode.value__ -ne 409) { throw } }
  $login = Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/auth/login" -ContentType 'application/json' -Body (@{ username = $username; password = $password } | ConvertTo-Json)
  $tokens.Add([string]$login.data.accessToken)
}
$dir = Split-Path -Parent $Output
New-Item -ItemType Directory -Force -Path $dir | Out-Null
$tokens | ConvertTo-Json | Set-Content -Encoding UTF8 -Path $Output
Write-Host "Wrote $($tokens.Count) tokens to $Output"

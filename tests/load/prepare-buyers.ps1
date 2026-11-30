param(
  [string]$BaseUrl = 'http://localhost:8080',
  [int]$Count = 1000,
  [string]$Output = (Join-Path (Get-Location) 'tests/load/output/buyer-tokens.json')
)
$ErrorActionPreference = 'Stop'
$tokens = [System.Collections.Generic.List[string]]::new()
$usernames = [System.Collections.Generic.HashSet[string]]::new()
for ($i = 1; $i -le $Count; $i++) {
  $username = 'loadbuyer{0:D4}' -f $i
  if (-not $usernames.Add($username)) { throw "Duplicate buyer username: $username" }
  $password = 'LoadPassw0rd!'
  $body = @{ username = $username; password = $password; phone = ('1399000{0:D4}' -f $i) } | ConvertTo-Json
  try { Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/auth/register" -ContentType 'application/json' -Body $body | Out-Null }
  catch { if ($_.Exception.Response.StatusCode.value__ -ne 409) { throw } }
  $login = Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/auth/login" -ContentType 'application/json' -Body (@{ username = $username; password = $password } | ConvertTo-Json)
  $tokens.Add([string]$login.data.accessToken)
}
$dir = Split-Path -Parent $Output
New-Item -ItemType Directory -Force -Path $dir | Out-Null
$resolvedOutput = [System.IO.Path]::GetFullPath($Output)
$tokens | ConvertTo-Json | Set-Content -Encoding UTF8 -Path $resolvedOutput
Write-Host "Wrote $($tokens.Count) unique buyer tokens to $resolvedOutput"

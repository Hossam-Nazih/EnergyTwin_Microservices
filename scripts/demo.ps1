param(
  [string]$Gateway = "http://localhost:8080",
  [string]$AdminUser = "admin",
  [string]$AdminPassword = $env:ADMIN_BOOTSTRAP_PASSWORD
)

$ErrorActionPreference = "Stop"
if (-not $AdminPassword) {
  $AdminPassword = "admin-demo-password"
}

Write-Host "1. Logging in through API Gateway ($Gateway)..." -ForegroundColor Cyan
$loginBody = @{ username = $AdminUser; password = $AdminPassword } | ConvertTo-Json
$login = Invoke-RestMethod -Method Post -Uri "$Gateway/api/auth/login" -ContentType "application/json" -Body $loginBody
$headers = @{ Authorization = "Bearer $($login.accessToken)" }

Write-Host "2. Ensuring Building B exists..." -ForegroundColor Cyan
$buildings = Invoke-RestMethod -Method Get -Uri "$Gateway/api/buildings" -Headers $headers
$building = $buildings | Where-Object { $_.code -eq "B" } | Select-Object -First 1
if (-not $building) {
  $bBody = @{ code = "B"; name = "Household"; stepMinutes = 60; unit = "kW" } | ConvertTo-Json
  $building = Invoke-RestMethod -Method Post -Uri "$Gateway/api/buildings" -Headers $headers -ContentType "application/json" -Body $bBody
}
$buildingId = $building.id
Write-Host "   Using buildingId=$buildingId"

Write-Host "3. Importing sample-data/sample_B_14d.csv..." -ForegroundColor Cyan
$csvPath = Join-Path $PSScriptRoot "..\sample-data\sample_B_14d.csv"
$importRes = curl.exe -s -X POST -H "Authorization: Bearer $($login.accessToken)" -F "file=@$csvPath" "$Gateway/api/data/import?buildingId=$buildingId" | ConvertFrom-Json
$jobId = $importRes.jobId
do {
  Start-Sleep -Milliseconds 500
  $job = Invoke-RestMethod -Method Get -Uri "$Gateway/api/data/import/$jobId" -Headers $headers
} while ($job.status -in @("PENDING", "RUNNING"))
Write-Host "   Import status: $($job.status) (imported=$($job.rowsImported), imputed=$($job.rowsImputed))"

Write-Host "4. Creating low threshold (0.3 kW CRITICAL) so forecast triggers an alert..." -ForegroundColor Cyan
$tName = "Demo Peak $(Get-Date -Format 'HHmmss')"
$tBody = @{ buildingId = "$buildingId"; name = $tName; value = 0.3; unit = "kW"; level = "CRITICAL"; active = $true } | ConvertTo-Json
$threshold = Invoke-RestMethod -Method Post -Uri "$Gateway/api/thresholds" -Headers $headers -ContentType "application/json" -Body $tBody
Write-Host "   Created threshold #$($threshold.id)"

Write-Host "5. Running TFT forecast..." -ForegroundColor Cyan
$pBody = @{ buildingId = $buildingId; model = "tft" } | ConvertTo-Json
$pred = Invoke-RestMethod -Method Post -Uri "$Gateway/api/predictions" -Headers $headers -ContentType "application/json" -Body $pBody
Write-Host "   Predicted: $($pred.predictedValue) $($pred.unit) (90% CI: $($pred.intervalLow) - $($pred.intervalHigh))"

Start-Sleep -Seconds 2
Write-Host "6. Checking OPEN alerts and acknowledging..." -ForegroundColor Cyan
$alertsPage = Invoke-RestMethod -Method Get -Uri "$Gateway/api/alerts?buildingId=$buildingId&status=OPEN&size=5" -Headers $headers
if ($alertsPage.content.Count -gt 0) {
  $alert = $alertsPage.content | Where-Object { $_.thresholdId -eq $threshold.id } | Select-Object -First 1
  if (-not $alert) { $alert = $alertsPage.content[0] }
  Write-Host "   Alert #$($alert.id) raised ($($alert.level)): predicted $($alert.predictedValue) > $($alert.thresholdValue)"
  $acked = Invoke-RestMethod -Method Patch -Uri "$Gateway/api/alerts/$($alert.id)/ack" -Headers $headers
  Write-Host "   Acknowledged alert #$($acked.id): status=$($acked.status), ackBy=$($acked.ackBy)" -ForegroundColor Green
} else {
  Write-Host "   No OPEN alert found yet (verify RabbitMQ + threshold-service are running)." -ForegroundColor Yellow
}


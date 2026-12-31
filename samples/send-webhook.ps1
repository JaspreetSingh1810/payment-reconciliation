# Signs an Adyen-format webhook the way Adyen does, then sends it to webhook-service.
#   .\samples\send-webhook.ps1                      # sends samples\refund-1001.json
#   .\samples\send-webhook.ps1 -Tamper              # changes the amount after signing: expect 401
param(
    [string]$File = "$PSScriptRoot\refund-1001.json",
    [string]$HexKey = $(if ($env:ADYEN_HMAC_KEY) { $env:ADYEN_HMAC_KEY } else { "7741F5CB712DC3C81A2AF4D7348D011FCECDC0440C4ABEB4444AD1360284B038" }),
    [string]$Url = "http://localhost:8091/webhooks/adyen",
    [switch]$Tamper
)

$doc = Get-Content $File -Raw | ConvertFrom-Json
$keyBytes = [byte[]] -split ($HexKey -replace '..', '0x$& ')
$hmac = [Security.Cryptography.HMACSHA256]::new($keyBytes)

foreach ($wrapper in $doc.notificationItems) {
    $i = $wrapper.NotificationRequestItem
    $fields = $i.pspReference, $i.originalReference, $i.merchantAccountCode, $i.merchantReference,
              $i.amount.value, $i.amount.currency, $i.eventCode, $i.success
    $signingString = ($fields | ForEach-Object { if ($null -eq $_) { "" } else { "$_" } }) -join ":"
    $i.additionalData.hmacSignature = [Convert]::ToBase64String($hmac.ComputeHash([Text.Encoding]::UTF8.GetBytes($signingString)))
    if ($Tamper) { $i.amount.value = 1 }
}

$body = $doc | ConvertTo-Json -Depth 10 -Compress
try {
    $r = Invoke-WebRequest -Uri $Url -Method Post -ContentType "application/json" -Body $body -UseBasicParsing
    "$($r.StatusCode) $($r.Content)"
} catch {
    "$([int]$_.Exception.Response.StatusCode) rejected"   # works in Windows PowerShell 5.1 and PowerShell 7
}

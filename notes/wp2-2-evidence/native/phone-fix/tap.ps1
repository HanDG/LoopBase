$ErrorActionPreference='Stop'
. (Join-Path $PSScriptRoot '../../../wp5-1-evidence/native/native-tools.ps1')
$NativeProject=(@(Get-Content (Join-Path $PSScriptRoot 'projects.json') -Raw|ConvertFrom-Json)|Where-Object mode -eq native-button|Select-Object -Last 1).project
$NativeAudit=Join-Path $PSScriptRoot 'session.jsonl'
$before=Native-Data 'phoneAttempt'
Native-Tap 'button[open-type="getPhoneNumber"]'
Native-Assert ($before -ne (Native-Data 'phoneAttempt')) 'Actual native tap captures the rendered attempt and rotates the next button key'
Native-Assert ((Native-Data 'state') -eq 'working') 'Native button started the intended authorization flow'
Native-Tap 'button[aria-label="取消并返回"]'
Native-Assert ((Native-Data 'state') -eq 'entry') 'Actual cancel returns to entry'

. $PSScriptRoot/native-tools.ps1
for ($navigationIndex=0; $navigationIndex -lt 10; $navigationIndex++) {
    $page=(Invoke-Native 'automation_runtime_info' @('--action','currentPage')).currentPage.path
    if ($page -eq 'pages/workbench/workbench') { Native-Ready; break }
    if ($page -eq 'pages/points/points') { Native-Tap 'button[aria-label="返回"]' }
    elseif ($page -eq 'pages/patients/patients') { Native-Tap '.page-heading .back' }
    else { throw "Unexpected page $page" }
}
Native-Find '13900009608'
Native-Tap 'button[aria-label="客户 Point"]'
Native-Ready
$fixture=Get-Content (Join-Path $PSScriptRoot '../runtime-fixture.json') -Raw | ConvertFrom-Json
$originalId=$fixture.correctionEntryId
Native-Tap "button.record[data-id='$originalId']"
Native-Ready
$original=Native-Data 'detail'
Native-Assert ($original.delta -eq '20' -and $original.adjustments.Count -eq 1) 'Original reward remains 20 with one linked deduction'
Native-Assert ($original.adjustments[0].delta -eq '-5') 'Linked deduction is -5'
Native-Screen '21-original-with-adjustment.png'
Native-Tap '.saved-entry button'
Native-Ready
$adjusted=Native-Data 'detail'
Native-Assert ($adjusted.delta -eq '-5' -and $adjusted.originalRewardEntryId -eq $originalId) 'Adjustment points back to its original reward'
Native-Assert ($adjusted.operation.source.reason -eq '核对后应为15，原奖保留') 'Adjustment reason is readable'
Native-Tap 'button[aria-label="查看原奖励"]'
Native-Ready
Native-Assert ((Native-Data 'detail').id -eq $originalId) 'Original reward link opens the original record'
for ($trailIndex=0; $trailIndex -lt 6 -and (Native-Data 'view') -ne 'account'; $trailIndex++) { Native-Tap 'button[aria-label="返回"]'; Native-Ready }
Native-Assert ((Native-Data 'balance') -eq '55') 'Detail return restores the original patient account'
$historical=@(Native-Data 'items') | Where-Object delta -eq '40'
Native-Assert ($historical.Count -eq 1) 'One historical ADD exists'
Native-Tap "button.record[data-id='$($historical.id)']"
Native-Ready
Native-Assert ((Native-Data 'detail').operation.source.historicalOutstanding -eq $true) 'Historical record explicitly preserves its marker'
Native-Screen '22-historical-reason.png'
Native-Tap 'button[aria-label="返回"]'
Native-Ready
Native-Tap "button[data-kind='ADJUSTMENT']"
Native-Ready
Native-Assert (((Native-Data 'items').Count) -eq 2) 'Adjustment filter shows two adjustments'
Native-Tap "button[data-kind='REWARD']"
Native-Ready
Native-Assert (((Native-Data 'items').Count) -eq 1) 'Reward filter shows only original reward'
Native-Screen '23-reward-filter.png'
Native-Tap 'button[aria-label="返回"]'
Native-Ready
Native-Assert ((Native-Data 'patient').phone -eq '13900009608') 'Point back returns to the originating patient detail'
Native-Tap '.page-heading .back'
Native-Ready
Native-Tap '.page-heading .back'
Native-Ready
Native-WaitPage 'pages/workbench/workbench'
Native-Screen '24-final-owner-workbench.png'

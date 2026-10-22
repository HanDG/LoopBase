. $PSScriptRoot/native-tools.ps1
$NativeProject=(Get-Content (Join-Path $PSScriptRoot 'source-list-project.json') -Raw | ConvertFrom-Json).project
$NativeAudit=Join-Path $PSScriptRoot 'sol-review-session.jsonl'
$page=(Invoke-Native 'automation_runtime_info' @('--action','currentPage')).currentPage.path
if ($page -eq 'pages/index/index') { Native-Tap "view.sim-item[data-id='sim-boss']" }
Native-WaitPage 'pages/workbench/workbench'
Native-Ready
Native-Assert ((Native-Data 'roleType') -eq 'OWNER') 'Sol-fix native flow uses the normal owner login'
Native-Find '13900009609'
Native-Tap 'button[aria-label="查看带来的奖励"]'
Native-Ready
Native-Assert (((Native-Data 'items').Count) -eq 1) 'Original D02 consumer still has exactly one reward'
Native-Tap 'button.record'
Native-Ready
$originReward=(Native-Data 'detail').id
Native-Screen '33-sol-source-entry-link.png'
Native-Tap 'button[aria-label="查看这笔原奖与调整"]'
Native-Ready
$fixture=Get-Content (Join-Path $PSScriptRoot '../runtime-fixture.json') -Raw | ConvertFrom-Json
$recipientId=$fixture.patients.correctionZhang.id
$consumerId=$fixture.patients.correctionLi.id
$entryId=$fixture.correctionEntryId
$entry=Native-Data 'detail'
Native-Assert ((Native-Data 'view') -eq 'entry' -and $entry.id -eq $entryId) 'Consumer reward opens the exact original entry'
Native-Assert ((Native-Data 'patient').id -eq $recipientId -and $entry.patientId -eq $recipientId) 'Entry heading and actual record both use the recipient'
Native-Assert ($entry.adjustments.Count -eq 1 -and $entry.adjustments[0].delta -eq '-5') 'Original entry exposes the existing linked deduction'
Native-Screen '34-sol-exact-entry-and-adjustment.png'
Native-Tap 'button[aria-label="关联原奖扣减"]'
Native-Ready
Native-Assert ((Native-Data 'patient').id -eq $recipientId -and (Native-Data 'originalEntryId') -eq $entryId) 'Adjustment form belongs to the recipient and exact original'
Native-Assert ((Native-Data 'balance') -eq '55') 'Adjustment reads the recipient current balance 55'
Native-Input 'input[aria-label="调整 Point 数量"]' '3'
Native-Input 'textarea[aria-label="调整原因"]' '仅核对入口，本次取消'
Native-Tap 'button[aria-label="取消 Point 表单"]'
Native-Ready
Native-Assert ((Native-Data 'view') -eq 'entry' -and (Native-Data 'detail').id -eq $entryId) 'Cancelling adjustment returns to the exact entry'
Native-Tap 'button[aria-label="返回"]'
Native-Ready
Native-Assert ((Native-Data 'patient').id -eq $consumerId -and (Native-Data 'view') -eq 'reward' -and (Native-Data 'detail').id -eq $originReward) 'Returning from recipient restores the same consumer reward'
Native-Screen '35-sol-back-to-source-reward.png'
Native-Tap 'button[aria-label="返回"]'
Native-Ready
Native-Tap 'button[aria-label="返回"]'
Native-Ready
Native-Tap '.page-heading .back'
Native-Ready
Native-Tap '.page-heading .back'
Native-Ready
Native-WaitPage 'pages/workbench/workbench'
Native-Screen '36-sol-final-workbench.png'

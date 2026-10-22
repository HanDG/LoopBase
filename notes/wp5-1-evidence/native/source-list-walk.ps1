. $PSScriptRoot/native-tools.ps1
$NativeProject=(Get-Content (Join-Path $PSScriptRoot 'source-list-project.json') -Raw | ConvertFrom-Json).project
Native-Assert ((Native-Data 'patient').phone -eq '13900009603') 'P2 starts from the unchanged D01 consumer history'
$sourceItems=Native-Data 'items'
Native-Assert ($sourceItems.Count -eq 2) 'D01 still contains two independent reward items'
foreach ($sourceItem in $sourceItems) {
    $recordText=Invoke-Native 'automation_element_action' @('--action','text','--selector',"button.record[data-id='$($sourceItem.id)']")
    Native-Assert ($recordText -match '张三 · 推荐奖励：20 Point' -and $recordText -match '王五 · 推荐带来的额外奖励：10 Point') 'Rendered reward card lists both actual recipients and quantities'
}
$renderedRecipients=Invoke-Native 'automation_page_action' @('--action','querySelectorAll','--selector','.recorded-recipient')
Native-Assert ($renderedRecipients.elements.Count -eq 4) 'Two reward cards render exactly four recipient rows'
Native-Screen '30-fixed-source-two-rewards.png'
Native-Tap 'button[aria-label="返回"]'
Native-Ready
Native-Tap '.page-heading .back'
Native-Ready
Native-Tap '.page-heading .back'
Native-Ready
Native-Find '13900009609'
Native-Tap 'button[aria-label="查看带来的奖励"]'
Native-Ready
$singleText=Invoke-Native 'automation_element_action' @('--action','text','--selector','button.record')
Native-Assert ($singleText -match '张三（调整验收） · 推荐奖励：20 Point' -and $singleText -notmatch '额外奖励') 'Single-level card renders only its actual recipient and 20 Point'
$singleRecipients=Invoke-Native 'automation_page_action' @('--action','querySelectorAll','--selector','.recorded-recipient')
Native-Assert ($singleRecipients.elements.Count -eq 1) 'Single-level reward renders exactly one recipient row'
Native-Screen '31-fixed-source-single-reward.png'
Native-Tap 'button.record'
Native-Ready
Native-Assert ((Native-Data 'detail').entries.Count -eq 1 -and (Native-Data 'detail').entries[0].delta -eq '20') 'List and immutable reward detail agree'
Native-Tap 'button[aria-label="返回"]'
Native-Ready
Native-Tap 'button[aria-label="返回"]'
Native-Ready
Native-Tap '.page-heading .back'
Native-Ready
Native-Tap '.page-heading .back'
Native-Ready
Native-WaitPage 'pages/workbench/workbench'
Native-Screen '32-fix-final-workbench.png'

. (Join-Path $PSScriptRoot 'tools.ps1')
$NativeProject=$NativeProjects.owner
Native-Nav '/pages/workbench/workbench'
Native-State 'ready'
Native-Find '13800009001'
Native-Tap 'button[aria-label="客户 Point"]'
Native-State 'ready'
Native-Tap 'button[aria-label="补加 Point"]'
Native-Input 'input[aria-label="调整 Point 数量"]' '1'
Native-Input 'textarea[aria-label="调整原因"]' '本地fake明确拒绝场景'
Native-Tap 'button[aria-label="保存 Point"]'
Native-State 'ready'
Native-Nav '/pages/workbench/workbench'
Native-State 'ready'
Native-Tap 'button[aria-label="通知情况"]'
Native-State 'ready'
$items=Native-Data 'items'
Native-Assert ($items.Count -eq 1 -and $items[0].state -eq 'FAILED') 'Explicit fake rejection is FAILED, business change still saved'
Native-Tap ('.notice-row[data-id="'+$items[0].id+'"]')
Native-State 'ready'
Native-Tap 'button[data-action="contact"]'
Native-Input 'textarea[aria-label="联系备注或核实依据"]' '已经线下告知，本地场景'
Invoke-Native 'automation_wx_api' @('--action','mock','--method','request','--result-file',(Join-Path $PSScriptRoot '../../wp5-2-evidence/native/write-unavailable.json'))|Out-Null
try{Confirm-Tap 'button[aria-label="确认通知操作"]';Native-Assert ((Native-Data 'unknown') -eq $true) 'Contact500 keeps original operation with visible reconcile'}
finally{Invoke-Native 'automation_wx_api' @('--action','restore','--method','request')|Out-Null}
Native-Screen '11-failed-contact-reconcile.png'
Native-Tap 'button[aria-label="核对本次通知操作"]'
Native-State 'ready'
Native-Assert (!(Native-Data 'detail').needsContact -and (Native-Data 'detail').state -eq 'FAILED') 'Original contact reconciliation does not relabel failure as delivered'
Native-Screen '12-failed-original-history-kept.png'
'PASS D04 explicit rejection and contact500 current-page original-op recovery; no business change rollback.'

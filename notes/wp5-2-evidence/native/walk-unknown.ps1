. (Join-Path $PSScriptRoot 'tools.ps1')
$NativeProject=$NativeProjects.customer
Native-Tap 'button[aria-label="回到首页"]'
Native-State 'ready'
Native-Assert ((Native-Data 'balance') -ceq '30' -and -not (Native-Data 'activeRequest').id) 'Unknown-result fixture starts with no application'
Native-Tap 'button[aria-label="兑换申请"]'
Native-State 'ready'
Native-Input 'input[aria-label="本次兑换 Point"]' '10'
Invoke-Native 'automation_wx_api' @('--action','mock','--method','request','--result-file',(Join-Path $PSScriptRoot 'write-unavailable.json'))|Out-Null
try{Confirm-Tap 'button[aria-label="保存兑换操作"]';Native-Assert ((Native-Data 'unknown') -eq $true) 'Controlled500 is unknown, not safe to create a second operation'}
finally{Invoke-Native 'automation_wx_api' @('--action','restore','--method','request')|Out-Null}
Native-Nav '/pages/member-home/member-home?scene=clinic-a'
Native-State 'ready'
Native-Tap 'button[aria-label="兑换申请"]'
Native-State 'ready'
Native-Assert ((Native-Data 'unknown') -eq $true -and (Native-Data 'pendingPoints') -ceq '10') 'Re-entry restores original10 only after current verified member scope; no automatic POST'
Native-Screen '10-unknown-original10.png'
Native-Tap 'button[aria-label="核对本次保存"]'
Native-State 'ready'
Native-Assert ((Native-Data 'detail').points -ceq '10' -and (Native-Data 'balance') -ceq '30') 'Explicit reconciliation saves original10 once; actual lost-success replay covered by HTTP idempotency tests'
Native-Screen '11-unknown-reconciled.png'
'PASS D05 controlled500/re-entry/minimal pending/original payload/explicit reconciliation. Mock prevented original HTTP transport; this is not an actual persisted-and-lost native response.'

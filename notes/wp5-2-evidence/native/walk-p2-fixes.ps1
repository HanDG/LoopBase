. (Join-Path $PSScriptRoot 'tools.ps1')
$NativeProject=$NativeProjects.customer
Native-Nav '/pages/member/member?scene=clinic-a'
Native-Pick 1
Native-Tap 'button[aria-label="重新登录核对"]'
Native-Page 'pages/member-home/member-home'
Native-State 'ready'
Native-Assert ((Native-Data 'balance') -ceq '9007199254741038' -and (Native-Data 'activeRequest').id -ceq '7') 'P2 fixture B retains request7 before cancellation recovery'
Native-Tap 'button[aria-label="兑换申请"]'
Native-State 'ready'
Invoke-Native 'automation_wx_api' @('--action','mock','--method','request','--result-file',(Join-Path $PSScriptRoot 'write-unavailable.json'))|Out-Null
try{Confirm-Tap 'button[aria-label="取消未兑现部分"]'}finally{Invoke-Native 'automation_wx_api' @('--action','restore','--method','request')|Out-Null}
Native-Assert ((Native-Data 'view') -eq 'form' -and (Native-Data 'formKind') -eq 'cancel' -and (Native-Data 'unknown')) 'MEMBER unknown cancellation now exposes current-page reconciliation form'
Native-Screen '23-p2-member-cancel-unknown.png'
Native-Tap 'button[aria-label="核对本次保存"]'
Native-State 'ready'
Native-Assert ((Native-Data 'view') -eq 'request' -and (Native-Data 'detail').state -eq 'ENDED' -and (Native-Data 'detail').redeemed -ceq '55' -and (Native-Data 'balance') -ceq '9007199254741038') 'Visible MEMBER reconcile button ends original remainder only, without re-entry'
$NativeProject=$NativeProjects.owner
Native-Nav '/pages/index/index?loggedOut=1'
Native-Tap '.sim-item[data-id="sim-owner52"]'
Native-Page 'pages/workbench/workbench'
Native-State 'ready'
Native-Tap 'button[aria-label="兑换申请待办"]'
Native-State 'ready'
Native-Tap '.entry[data-id="6"]'
Native-State 'ready'
Invoke-Native 'automation_wx_api' @('--action','mock','--method','request','--result-file',(Join-Path $PSScriptRoot 'write-unavailable.json'))|Out-Null
try{Confirm-Tap 'button[aria-label="取消未兑现部分"]'}finally{Invoke-Native 'automation_wx_api' @('--action','restore','--method','request')|Out-Null}
Native-Assert ((Native-Data 'view') -eq 'form' -and (Native-Data 'formKind') -eq 'cancel' -and (Native-Data 'unknown')) 'OWNER communicated cancellation also exposes current-page reconciliation'
Native-Screen '24-p2-owner-cancel-unknown.png'
Native-Tap 'button[aria-label="核对本次保存"]'
Native-State 'ready'
Native-Assert ((Native-Data 'detail').state -eq 'ENDED' -and (Native-Data 'detail').endedByRole -eq 'OWNER' -and (Native-Data 'balance') -ceq '40') 'Visible OWNER reconcile button ends original10 without changing balance40'
Native-Nav '/pages/exchanges/exchanges?redemptionId=3'
Native-State 'ready'
Invoke-Native 'automation_runtime_info' @('--action','pageStack')|Out-Null
Native-Tap 'button[aria-label="返回上一页"]'
Native-Page 'pages/workbench/workbench'
Native-State 'ready'
Native-Assert ((Native-Data 'roleType') -eq 'OWNER' -and (Native-Data 'exchangeCount') -ceq '0') 'OWNER empty-stack back reaches actual workbench, never the member endpoint'
Native-Screen '25-p2-owner-empty-stack-back.png'
$NativeProject=$NativeProjects.customer
Native-Nav '/pages/exchanges/exchanges?member=1'
Native-State 'ready'
Native-Tap 'button[aria-label="返回上一页"]'
Native-Page 'pages/member-home/member-home'
Native-State 'ready'
Native-Assert ((Native-Data 'balance') -ceq '9007199254741038') 'MEMBER empty-stack positive still returns to own home'
'PASS P2 native MEMBER/OWNER cancellation500/current-page actual reconcile and role-aware empty-stack back. Mocks restored; no re-entry to recover original operations.'

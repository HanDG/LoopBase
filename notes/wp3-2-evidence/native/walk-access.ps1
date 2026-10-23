. (Join-Path $PSScriptRoot 'tools.ps1')
$NativeProject=$NativeProjects.customer
Native-Page 'pages/index/index'
Native-Nav '/pages/member/member?scene=clinic-a'
Native-Page 'pages/member/member'
Native-Tap 'button[aria-label="重新登录核对"]'
Native-Page 'pages/member-home/member-home'
Native-State 'ready'
Native-Assert ((Native-Data 'balance') -ceq '74') 'D04 final source re-enters same stored own account'
$NativeProject=$NativeProjects.owner
Native-Page 'pages/index/index'
Native-Tap '.sim-item[data-id="sim-owner32"]'
Native-Page 'pages/workbench/workbench'
Native-State 'ready'
Native-Find '13800008001'
Native-Tap 'button[data-tab="access"]'
Native-State 'ready'
Native-Tap 'button[aria-label="管理本人访问"]'
Native-Input 'textarea[aria-label="本人访问处理原因"]' '本人要求暂停测试'
Invoke-Native 'automation_wx_api' @('--action','mock','--method','showModal','--result-file',(Join-Path $PSScriptRoot 'modal-cancel.json'))|Out-Null
try{Native-Tap 'button[aria-label="确认本人访问操作"]';Native-Assert ((Native-Data 'memberAccess').status -eq 'ACTIVE') 'D04 cancellation does not revoke access'}
finally{Invoke-Native 'automation_wx_api' @('--action','restore','--method','showModal')|Out-Null}
Invoke-Native 'automation_wx_api' @('--action','mock','--method','showModal','--result-file',(Join-Path $PSScriptRoot 'modal-confirm.json'))|Out-Null
try{Native-Tap 'button[aria-label="确认本人访问操作"]';Native-State 'ready'}
finally{Invoke-Native 'automation_wx_api' @('--action','restore','--method','showModal')|Out-Null}
Native-Assert ((Native-Data 'memberAccess').status -eq 'DISABLED') 'D04 normal owner action commits member revocation'
$NativeProject=$NativeProjects.customer
Native-Tap 'button[aria-label="刷新本人首页"]'
Native-State 'expired'
Native-Assert (-not (Native-Data 'me').patientId -and (Native-Data 'balance') -isnot [string]) 'D04 old member session is rejected; own name and balance cleared'
Native-Screen '08-revoked-home.png'
Native-Tap 'button[aria-label="更换诊所或重新进入"]'
Native-Page 'pages/member/member'
Native-Tap 'button[aria-label="重新登录核对"]'
Native-State 'entry'
Native-Assert (-not @(Native-Data 'clinics').Count -and (Native-Data 'errorMessage') -match '停止') 'D04 ordinary login cannot restore stopped access'
Native-Tap '.text-button'
Native-Page 'pages/index/index'
Native-Tap '.sim-item[data-id="sim-member32-a"]'
Native-Page 'pages/workbench/workbench'
Native-State 'ready'
Native-Assert ((Native-Data 'roleType') -eq 'FRONTDESK') 'D03 same person retains independent staff role while member stopped'
Native-Screen '09-independent-staff.png'
$NativeProject=$NativeProjects.owner
Native-Tap 'button[aria-label="管理本人访问"]'
Native-Input 'textarea[aria-label="本人访问处理原因"]' '本人要求恢复测试'
Invoke-Native 'automation_wx_api' @('--action','mock','--method','showModal','--result-file',(Join-Path $PSScriptRoot 'modal-confirm.json'))|Out-Null
try{Native-Tap 'button[aria-label="确认本人访问操作"]';Native-State 'ready'}
finally{Invoke-Native 'automation_wx_api' @('--action','restore','--method','showModal')|Out-Null}
Native-Assert ((Native-Data 'memberAccess').status -eq 'ACTIVE' -and (Native-Data 'memberAccess').history.Count -eq 2) 'D04 explicit restore retains both history records'
$NativeProject=$NativeProjects.customer
Native-Nav '/pages/member/member?scene=clinic-a'
Native-Page 'pages/member/member'
Native-Tap 'button[aria-label="重新登录核对"]'
Native-Page 'pages/member-home/member-home'
Native-State 'ready'
Native-Assert ((Native-Data 'balance') -ceq '74') 'D04 new valid entry reads unchanged Point after restore'
Native-Nav '/pages/member/member?scene=clinic-b'
Native-Page 'pages/member/member'
Native-Pick 2
Native-Tap 'button[aria-label="模拟授权手机号并继续"]'
Native-State 'name'
Native-Input 'input[aria-label="本人姓名"]' '张三乙'
Native-Tap 'button[aria-label="保存姓名并继续"]'
Native-Page 'pages/member-home/member-home'
Native-State 'ready'
Native-Assert ((Native-Data 'me').tenantName -eq 'WP3.2乙诊所' -and (Native-Data 'balance') -ceq '0') 'D03 second clinic creates only own basic profile, no copied Point account'
Native-Screen '10-other-clinic-zero.png'
Native-Tap 'button[aria-label="更换诊所或重新进入"]'
Native-Page 'pages/member/member'
Native-Tap 'button[aria-label="重新登录核对"]'
Native-State 'entry'
Native-Assert (@(Native-Data 'clinics').Count -eq 2) 'D03 clinic selector shows only two authorized clinic metadata records'
Native-Tap 'button[data-scene="clinic-a"]'
Native-Page 'pages/member-home/member-home'
Native-State 'ready'
Native-Assert ((Native-Data 'balance') -ceq '74' -and (Native-Data 'me').name -eq '张三') 'D03 explicit clinic selection returns to correct account and original clinic name'
'PASS D03-D04 dual-client revoke/cancel/restore, staff independence, two clinics and explicit selection. showModal results controlled by official mock, all business HTTP real.'

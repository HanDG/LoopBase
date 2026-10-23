. (Join-Path $PSScriptRoot 'tools.ps1')
$ownerProject=(Get-Content (Join-Path $PSScriptRoot 'project-owner.json') -Raw|ConvertFrom-Json).project
$customerProject=(Get-Content (Join-Path $PSScriptRoot 'project-customer.json') -Raw|ConvertFrom-Json).project
$NativeProject=$ownerProject
Native-Assert ((Native-Data 'memberAccess').status -eq 'ACTIVE') 'D05 owner starts from an active associated customer'
Native-Tap 'button[aria-label="管理本人访问"]'
Native-Tap 'button[aria-label="确认本人访问操作"]'
Native-Assert ((Native-Data 'errorMessage') -match '原因') 'D05 access management requires a reason'
Native-Input 'textarea[aria-label="本人访问处理原因"]' '本人要求暂停访问'
# Official wx API mock controls only the platform confirmation result; all business HTTP is real.
Invoke-Native 'automation_wx_api' @('--action','mock','--method','showModal','--result-file',(Join-Path $PSScriptRoot 'modal-cancel.json'))|Out-Null
try {Native-Tap 'button[aria-label="确认本人访问操作"]';Native-Assert ((Native-Data 'memberAccess').status -eq 'ACTIVE' -and -not (Native-Data 'busy')) 'D05 platform confirmation cancel does not revoke access'}
finally {Invoke-Native 'automation_wx_api' @('--action','restore','--method','showModal')|Out-Null}
Invoke-Native 'automation_wx_api' @('--action','mock','--method','showModal','--result-file',(Join-Path $PSScriptRoot 'modal-confirm.json'))|Out-Null
try {Native-Tap 'button[aria-label="确认本人访问操作"]';Native-Ready}
finally {Invoke-Native 'automation_wx_api' @('--action','restore','--method','showModal')|Out-Null}
$access=Native-Data 'memberAccess'
Native-Assert ($access.status -eq 'DISABLED' -and $access.history[0].reason -eq '本人要求暂停访问') 'D05 real owner POST disables only member access and displays its cause'
Native-Screen '07-owner-stopped.png'
$NativeProject=$customerProject
Native-Tap 'button[aria-label="重新读取本人资料"]'
Native-State 'unknown'
Native-Assert (-not (Native-Data 'me').patientId -and (Native-Data 'errorMessage') -match '已失效') 'D05 existing customer session is rejected and its old identity view is cleared'
Native-Screen '08-old-member-rejected.png'
Native-Tap 'button[aria-label="重新登录核对"]'
Native-State 'entry'
Native-Assert ((Native-Data 'errorMessage') -match '已停止') 'D05 ordinary re-login cannot restore stopped member access'
$NativeProject=$ownerProject
Native-Tap '.page-heading .back'
Native-Ready
Native-Tap '.page-heading .back'
Native-WaitPage 'pages/workbench/workbench'
Native-Tap 'button[aria-label="我的账号"]'
Native-WaitPage 'pages/profile/profile'
Native-Ready
Native-Tap 'button[aria-label="退出登录"]'
Native-WaitPage 'pages/index/index'
Native-Tap '.sim-item[data-id="sim-customer-frontdesk"]'
Native-WaitPage 'pages/workbench/workbench'
Native-Ready
Native-Assert ((Native-Data 'roleType') -eq 'FRONTDESK') 'D05 the same identity retains the dentist staff session after member revocation'
Native-Screen '09-dentist-still-works.png'
Native-Find '13900002202'
Native-Assert ((Native-Data 'patient').createdRoleLabel -eq '客户本人') 'D05 clinic staff sees the truthful self-registration source'
$buttons=Invoke-Native 'automation_page_action' @('--action','querySelectorAll','--selector','button[data-tab="access"]')
Native-Assert ($buttons.elements.Count -eq 0) 'D05 dentist has no owner member-access tab'
Native-Tap '.page-heading .back'
Native-Ready
Native-Tap '.page-heading .back'
Native-WaitPage 'pages/workbench/workbench'
Native-Tap 'button[aria-label="我的账号"]'
Native-WaitPage 'pages/profile/profile'
Native-Ready
Native-Tap 'button[aria-label="退出登录"]'
Native-WaitPage 'pages/index/index'
Native-Tap '.sim-item[data-id="sim-boss"]'
Native-WaitPage 'pages/workbench/workbench'
Native-Ready
Native-Find '13900002202'
Native-Tap 'button[data-tab="access"]'
Native-Ready
Native-Tap 'button[aria-label="管理本人访问"]'
Native-Input 'textarea[aria-label="本人访问处理原因"]' '本人要求恢复访问'
Invoke-Native 'automation_wx_api' @('--action','mock','--method','showModal','--result-file',(Join-Path $PSScriptRoot 'modal-confirm.json'))|Out-Null
try {Native-Tap 'button[aria-label="确认本人访问操作"]';Native-Ready}
finally {Invoke-Native 'automation_wx_api' @('--action','restore','--method','showModal')|Out-Null}
$access=Native-Data 'memberAccess'
Native-Assert ($access.status -eq 'ACTIVE' -and $access.history.Count -eq 2 -and $access.history[0].action -eq 'ACCESS_RESTORE') 'D05 explicit owner restore preserves stop/restore history'
Native-Screen '10-owner-restored.png'
$NativeProject=$customerProject
Native-Tap 'button[aria-label="重新登录核对"]'
Native-State 'ready'
Native-Assert ((Native-Data 'me').name -eq '牙医本人') 'D05 valid unchanged proof can enter again after explicit restore'
Native-Screen '11-member-restored.png'
'PASS D05 dual native clients; actual business HTTP, platform showModal outcomes explicitly controlled and restored.'

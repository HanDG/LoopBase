. (Join-Path $PSScriptRoot 'tools.ps1')
Native-State 'entry'
Invoke-Native 'automation_wx_api' @('--action','mock','--method','request','--result-file',(Join-Path $PSScriptRoot 'unavailable-request.json'))|Out-Null
try {
 Native-Tap 'button[aria-label="模拟授权手机号并继续"]'
 Native-State 'entry'
 Native-Assert ((Native-Data 'errorMessage') -match '授权暂不可用' -and -not (Native-Data 'me').patientId) 'D06 current unavailable-provider UI is explicit and shows no customer information (wx.request result controlled)'
 Native-Screen '13-current-unavailable.png'
}finally{Invoke-Native 'automation_wx_api' @('--action','restore','--method','request')|Out-Null}
Native-Tap 'button[aria-label="重新登录核对"]'
Native-State 'ready'
Native-Assert ((Native-Data 'me').name -eq '张三') 'D06 current source and restarted server reuse the prebuilt own profile'
Invoke-Native 'automation_navigate' @('--action','navigateTo','--url','/pages/member/member?scene=clinic-b')|Out-Null
Native-State 'entry'
Native-Tap 'button[aria-label="重新登录核对"]'
Native-State 'entry'
Native-Assert (-not (Native-Data 'me').patientId) 'D03/D06 another scene never displays an earlier customer view'
$clinics=Native-Data 'clinics'
Native-Assert ($clinics.Count -eq 1 -and $clinics[0].scene -eq 'clinic-a' -and @($clinics[0].PSObject.Properties).Count -eq 2) 'D03 own clinic list is separate minimal identity metadata'
Native-Screen '14-other-scene.png'
Native-Tap 'button[data-scene="clinic-a"]'
Native-State 'ready'
Native-Assert ((Native-Data 'me').name -eq '张三') 'D03 selecting my clinic re-enters the same own profile'
Invoke-Native 'automation_navigate' @('--action','navigateTo','--url','/pages/workbench/workbench')|Out-Null
Native-State 'error'
Native-Assert (-not (Native-Data 'isOwner')) 'D03 customer member route has no owner workbench privileges'
Native-Screen '15-member-not-staff.png'
Invoke-Native 'automation_navigate' @('--action','navigateBack')|Out-Null
Native-State 'entry'
Native-Tap 'button[aria-label="重新登录核对"]'
Native-State 'ready'
Invoke-Native 'automation_navigate' @('--action','navigateTo','--url','/pages/member/member')|Out-Null
Native-State 'entry'
Native-Assert (-not (Native-Data 'scene') -and -not (Native-Data 'me').patientId) 'D06 missing scene has no business view or authorized continuation'
Native-Screen '16-missing-scene.png'
Invoke-Native 'automation_navigate' @('--action','navigateBack')|Out-Null
Native-State 'entry'
Native-Tap 'button[aria-label="重新登录核对"]'
Native-State 'ready'
Invoke-Native 'automation_runtime_info' @('--action','systemInfo')|Out-Null
Invoke-Native 'automation_element_action' @('--action','size','--selector','.member-page')|Out-Null
Invoke-Native 'automation_element_action' @('--action','scrollWidth','--selector','.member-page')|Out-Null
Invoke-Native 'automation_viewport_action' @('--action','pageScrollTo','--scroll-top','9999')|Out-Null
Native-Screen '17-current-member-bottom.png'
'PASS D03/D06 current source: unavailable result, own clinic metadata, wrong scene, staff route guard, missing scene, back/re-login and narrow bottom.'

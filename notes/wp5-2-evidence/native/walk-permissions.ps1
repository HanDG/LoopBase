. (Join-Path $PSScriptRoot 'tools.ps1')
$NativeProject=$NativeProjects.owner
Native-Nav '/pages/workbench/workbench'
Native-State 'ready'
Native-Tap 'button[aria-label="Point 查看权限"]'
Native-State 'ready'
Native-Assert (-not (Native-Data 'allowDentistViewPoints')) 'Dentist visibility initially closed'
$NativeProject=$NativeProjects.customer
Native-Nav '/pages/index/index'
Native-Tap '.sim-item[data-id="sim-dentist52"]'
Native-Page 'pages/workbench/workbench'
Native-State 'ready'
Native-Nav '/pages/exchanges/exchanges'
Native-State 'expired'
Native-Assert (-not (Native-Data 'detail').id -and -not (Native-Data 'canWrite')) 'Dentist cannot view exchanges by default and has no write capability'
$NativeProject=$NativeProjects.owner
Invoke-Native 'automation_element_action' @('--action','trigger','--selector','switch','--type','change','--detail-file',(Join-Path $PSScriptRoot '../../wp3-2-evidence/native/switch-on.json'))|Out-Null
Native-Tap 'button[aria-label="保存查看权限"]'
Native-State 'ready'
$NativeProject=$NativeProjects.customer
Native-Nav '/pages/exchanges/exchanges'
Native-State 'ready'
Native-Assert (@(Native-Data 'items').Count -eq 1 -and -not (Native-Data 'canWrite')) 'Open setting lets dentist read one current application only'
$requestId=(Native-Data 'items')[0].id
Native-Tap ".entry[data-id='$requestId']"
Native-State 'ready'
Native-Assert ((Native-Data 'detail').points -ceq '10' -and -not (Native-Data 'canWrite')) 'Dentist request detail remains read-only'
Native-Screen '12-dentist-readonly.png'
$NativeProject=$NativeProjects.owner
Invoke-Native 'automation_element_action' @('--action','trigger','--selector','switch','--type','change','--detail-file',(Join-Path $PSScriptRoot '../../wp3-2-evidence/native/switch-off.json'))|Out-Null
Native-Tap 'button[aria-label="保存查看权限"]'
Native-State 'ready'
$NativeProject=$NativeProjects.customer
Native-Tap 'button[aria-label="返回上一页"]'
Native-State 'expired'
Native-Assert (-not (Native-Data 'detail').id -and @(Native-Data 'items').Count -eq 0) 'Closing setting clears sensitive exchange content on next read'
Native-Nav '/pages/member/member?scene=clinic-a'
Native-Pick 0
Native-Tap 'button[aria-label="重新登录核对"]'
Native-Page 'pages/member-home/member-home'
Native-State 'ready'
Native-Assert ((Native-Data 'balance') -ceq '30' -and (Native-Data 'activeRequest').points -ceq '10') 'Staff read setting never removes own member qualification'
'PASS D02 dentist closed/open/read-only/closed and separate member entry.'

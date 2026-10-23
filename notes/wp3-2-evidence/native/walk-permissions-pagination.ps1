param([switch]$ResumePermission)
. (Join-Path $PSScriptRoot 'tools.ps1')
if(-not $ResumePermission){
$NativeProject=$NativeProjects.owner
Native-Nav '/pages/workbench/workbench'
Native-State 'ready'
Native-Tap 'button[aria-label="Point 查看权限"]'
Native-State 'ready'
Native-Assert (-not (Native-Data 'allowDentistViewPoints')) 'D03 dentist setting starts closed'
$NativeProject=$NativeProjects.customer
Native-Tap 'button[aria-label="退出本人首页"]'
Native-Page 'pages/member/member'
Native-Tap '.text-button'
Native-Page 'pages/index/index'
Native-Tap '.sim-item[data-id="sim-dentist32"]'
Native-Page 'pages/workbench/workbench'
Native-State 'ready'
Native-Find '13800008001'
Native-Tap 'button[aria-label="客户 Point"]'
Native-State 'error'
Native-Assert (-not (Native-Data 'canView')) 'D03 dentist cannot read Point before owner permission'
}
$NativeProject=$NativeProjects.owner
Invoke-Native 'automation_element_action' @('--action','trigger','--selector','switch','--type','change','--detail-file',(Join-Path $PSScriptRoot 'switch-on.json'))|Out-Null
Native-Tap 'button[aria-label="保存查看权限"]'
Native-State 'ready'
$NativeProject=$NativeProjects.customer
Native-Tap 'button[aria-label="重新读取"]'
Native-State 'ready'
Native-Assert ((Native-Data 'canView') -and -not (Native-Data 'canWrite') -and (Native-Data 'balance') -ceq '74') 'D03 enabled dentist reads but has no Point write capability'
Native-Screen '11-dentist-readonly.png'
$NativeProject=$NativeProjects.owner
Invoke-Native 'automation_element_action' @('--action','trigger','--selector','switch','--type','change','--detail-file',(Join-Path $PSScriptRoot 'switch-off.json'))|Out-Null
Native-Tap 'button[aria-label="保存查看权限"]'
Native-State 'ready'
$NativeProject=$NativeProjects.customer
Native-Tap '.page-heading .back'
Native-State 'ready'
Native-Tap 'button[aria-label="客户 Point"]'
Native-State 'error'
Native-Assert (-not (Native-Data 'canView') -and @(Native-Data 'items').Count -eq 0) 'D03 disabling permission clears staff records on re-entry'
Native-Nav '/pages/member/member?scene=clinic-a'
Native-Page 'pages/member/member'
Native-Pick 1
Native-Tap 'button[aria-label="模拟授权手机号并继续"]'
Native-Page 'pages/member-home/member-home'
Native-State 'ready'
Native-Assert ((Native-Data 'me').name -eq '李四' -and (Native-Data 'balance') -ceq '9007199254741053') 'D02 second customer has own exact large balance, independent of staff setting'
Native-Screen '12-large-balance-home.png'
Invoke-Native 'automation_runtime_info' @('--action','systemInfo')|Out-Null
Invoke-Native 'automation_element_action' @('--action','size','--selector','.member-page')|Out-Null
Invoke-Native 'automation_element_action' @('--action','scrollWidth','--selector','.member-page')|Out-Null
Native-Tap 'button[aria-label="查看 Point 明细"]'
Native-State 'ready'
Native-Tap 'button[aria-label="全部变动"]'
Native-State 'ready'
Native-Assert (@(Native-Data 'items').Count -eq 50 -and (Native-Data 'hasMore')) 'D02 first actual page holds50 own changes and a valid cursor'
Invoke-Native 'automation_viewport_action' @('--action','pageScrollTo','--scroll-top','999999')|Out-Null
Native-Tap 'button[aria-label="加载更多 Point 记录"]'
Native-State 'ready'
$items=Native-Data 'items'
Native-Assert ($items.Count -eq 57 -and -not (Native-Data 'hasMore')) 'D02 actual load-more appends remaining7 without duplication'
Native-Assert (-not (($items|ConvertTo-Json -Depth 12) -match '张三|13800008001|operation|source|reason')) 'D02 second customer never receives former customer name or internal fixture reason'
Invoke-Native 'automation_viewport_action' @('--action','pageScrollTo','--scroll-top','0')|Out-Null
Native-Tap '.entry[data-id="62"]'
Native-State 'ready'
Native-Assert ((Native-Data 'detail').delta -ceq '9007199254740993') 'D02 exact large delta survives list/detail rendering'
Native-Screen '13-large-detail.png'
Native-Tap 'button[aria-label="返回上一页"]'
Native-State 'ready'
Native-Assert (@(Native-Data 'items').Count -eq 57 -and (Native-Data 'tab') -eq 'ALL') 'D02 native back restores loaded pages and original tab'
Native-Nav '/pages/member-points/member-points?scene=clinic-a&entryId=1'
Native-State 'error'
Native-Assert (-not (Native-Data 'detail').id -and (Native-Data 'errorMessage') -match '本人') 'D03 direct other-customer entry returns no detail'
Native-Screen '14-foreign-entry-denied.png'
Native-Tap 'button[aria-label="回本人首页"]'
Native-Page 'pages/member-home/member-home'
Native-State 'ready'
Invoke-Native 'automation_runtime_info' @('--action','pageStack')|Out-Null
Invoke-Native 'automation_wx_api' @('--action','mock','--method','request','--result-file',(Join-Path $PSScriptRoot 'read-failure.json'))|Out-Null
try{Native-Tap 'button[aria-label="刷新本人首页"]';Native-State 'error';Native-Assert ((Native-Data 'balance') -isnot [string]) 'D04 failed read does not fabricate a zero balance';Native-Screen '15-read-failure.png'}
finally{Invoke-Native 'automation_wx_api' @('--action','restore','--method','request')|Out-Null}
Native-Tap 'button[aria-label="重新读取 Point"]'
Native-State 'ready'
Native-Assert ((Native-Data 'balance') -ceq '9007199254741053') 'D04 normal GET retry restores actual current balance'
Invoke-Native 'automation_viewport_action' @('--action','pageScrollTo','--scroll-top','99999')|Out-Null
Native-Screen '16-final-bottom.png'
'PASS D02-D04 owner-controlled staff visibility, separate customer, 50+7 pagination, exact large values, private deep link, read failure and GET-only recovery.'

. (Join-Path $PSScriptRoot 'tools.ps1')
Native-Nav '/pages/member-points/member-points?entryId=1'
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

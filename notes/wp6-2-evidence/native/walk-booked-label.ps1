. (Join-Path $PSScriptRoot 'tools.ps1')
Native-Nav '/pages/index/index?loggedOut=1'
Native-Tap '.sim-item[data-id="sim-owner62"]'
Native-Page 'pages/workbench/workbench'
Native-State 'ready'
Native-Nav '/pages/visit-plans/visit-plans?id=1'
Native-State 'ready'
$text=Invoke-Native 'automation_element_action' @('--action','text','--selector','view[aria-label="当前计划步骤"]')
Native-Assert (($text|ConvertTo-Json -Depth 8) -match '已预约 2026-10-31 13:00' -and ($text|ConvertTo-Json -Depth 8) -notmatch '尚未预约') 'Current step native card prioritizes its actual booked date, never says not booked'
Native-Screen '30-current-step-booked-label-fixed.png'
Native-Tap 'button[aria-label="调整来诊安排"]'
Native-State 'ready'
Native-Screen '31-adjustment-preview-booked-label-fixed.png'
$scrollFile=Join-Path $PSScriptRoot 'scroll-preview.json'
[IO.File]::WriteAllText($scrollFile,'[{"scrollTop":900,"duration":0}]',[Text.UTF8Encoding]::new($false))
Invoke-Native 'automation_wx_api' @('--action','call','--method','pageScrollTo','--args-file',$scrollFile)|Out-Null
Native-Screen '32-adjustment-booked-preview-scrolled.png'
Native-Tap 'button[aria-label="取消来诊安排表单"]'
Native-State 'ready'

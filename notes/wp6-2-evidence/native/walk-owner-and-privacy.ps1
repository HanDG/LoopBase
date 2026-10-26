. (Join-Path $PSScriptRoot 'tools.ps1')
$ids=Get-Content (Join-Path $PSScriptRoot 'walk-ids.json') -Raw|ConvertFrom-Json
Native-Nav '/pages/index/index?loggedOut=1'
Native-Tap '.sim-item[data-id="sim-owner62"]'
Native-Page 'pages/workbench/workbench'
Native-State 'ready'
Native-Nav ('/pages/notices/notices?member=0&id='+$ids.unknownReminderNotice)
Native-State 'ready'
$old=Native-Data 'detail'
Native-Assert ($old.state -ceq 'UNKNOWN' -and $old.attempts.Count -eq 1 -and $old.needsContact) 'OWNER sees UNKNOWN reminder and one original attempt; reading has not processed it'
Native-Tap 'button[aria-label="处理通知"][data-action="retry"]'
Native-Input 'textarea[aria-label="联系备注或核实依据"]' '隔离模拟核实：未收到本条提醒，再尝试一次；无真实消息发送。'
Confirm-Tap 'button[aria-label="确认通知操作"]'
$finished=$false
foreach($poll in 1..10){Native-Tap 'button[aria-label="刷新通知"]';Native-State 'ready';$d=Native-Data 'detail';if($d.state -ceq 'UNKNOWN' -and $d.attempts.Count -eq 2){$finished=$true;break};Start-Sleep -Milliseconds 500}
Native-Assert $finished 'Explicit verified retry creates exactly one further UNKNOWN attempt, no automatic retry'
Native-Screen '22-owner-verified-retry-unknown.png'
Native-Tap 'button[aria-label="处理通知"][data-action="contact"]'
Native-Input 'textarea[aria-label="联系备注或核实依据"]' '隔离演练：已另行联系，保留未知发送经过。'
Confirm-Tap 'button[aria-label="确认通知操作"]'
$d=Native-Data 'detail'
Native-Assert ($d.state -ceq 'UNKNOWN' -and -not $d.needsContact -and $d.attempts.Count -eq 2 -and $d.actions.Count -eq 2) 'Contact closes follow-up only, retaining UNKNOWN, both attempts and two actions'
Native-Screen '23-owner-contact-history-preserved.png'
Native-Nav '/pages/member/member?scene=clinic-a'
Native-Pick 1
Native-Tap 'button[aria-label="模拟授权手机号并继续"]'
Native-Page 'pages/member-home/member-home'
Native-State 'ready'
Native-Nav ('/pages/visit-plans/visit-plans?member=1&scene=clinic-a&id='+$ids.planOne)
Native-State 'error'
Native-Assert (-not (Native-Data 'detail').id) 'Different member cannot read planOne by guessing its ID'
Native-Screen '24-other-member-plan-denied.png'
Native-Nav '/pages/member/member?scene=clinic-b'
Native-Pick 3
Native-Tap 'button[aria-label="模拟授权手机号并继续"]'
Native-State 'name'
Native-Input 'input[aria-label="本人姓名"]' '李四乙诊所'
Native-Tap 'button[aria-label="保存姓名并继续"]'
Native-Page 'pages/member-home/member-home'
Native-State 'ready'
Native-Nav ('/pages/visit-plans/visit-plans?member=1&scene=clinic-b&id='+$ids.planOne)
Native-State 'error'
Native-Assert (-not (Native-Data 'detail').id) 'Different tenant cannot read planOne; self registration creates only basic profile'
Native-Screen '25-other-tenant-plan-denied.png'

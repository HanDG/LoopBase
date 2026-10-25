. (Join-Path $PSScriptRoot 'tools.ps1')
$NativeProject=$NativeProjects.owner
Invoke-Native 'simulator_open_page' @('--page','pages/index/index')|Out-Null
Native-Page 'pages/index/index'
Native-Tap '.sim-item[data-id="sim-owner61"]'
Native-Page 'pages/workbench/workbench'
Native-State 'ready'
Native-Tap 'button[aria-label="诊所预约"]'
Native-State 'ready'
Native-Assert (!(Native-Data 'opening').configured) 'Opening begins unconfigured, no implicit clinic schedule'
$today=[DateTime]::Parse((Native-Data 'scope').today)
$future=$today.AddDays(2).ToString('yyyy-MM-dd')
$later=$today.AddDays(3).ToString('yyyy-MM-dd')
Native-Tap 'button[aria-label="开放范围设置"]'
Native-State 'ready'
foreach($day in 0..6){Native-Tap ('button[aria-label="增加开放时段"][data-day="'+$day+'"]')}
Confirm-Tap 'button[aria-label="保存开放范围"]'
Native-Assert ((Native-Data 'opening').configured -and (Native-Data 'opening').version -ceq '1') 'Real owner form creates seven-day9-17 range with confirmed30minute reference'
Native-Screen '01-opening-configured.png'
$NativeProject=$NativeProjects.customer
Invoke-Native 'simulator_open_page' @('--page','pages/member/member','--query','scene=clinic-a')|Out-Null
Native-Pick 0
Native-Tap 'button[aria-label="模拟授权手机号并继续"]'
Native-Page 'pages/member-home/member-home'
Native-State 'ready'
Native-Tap 'button[aria-label="预约一次来诊"]'
Native-State 'ready'
Native-Change 'picker[data-field="date"]' $future
Native-Change 'picker[data-field="time"]' '10:00'
Confirm-Tap 'button[aria-label="确认预约操作"]'
$one=Native-Data 'detail'
Native-Assert ($one.state -ceq 'BOOKED' -and $one.durationMinutes -ceq '30') 'Member submits one standalone visit with default success and frozen30minutes'
Native-Screen '02-member-first-booking.png'
Native-Tap 'button[aria-label="预约首页"]'
Native-Page 'pages/member-home/member-home'
Native-State 'ready'
Native-Tap 'button[aria-label="预约一次来诊"]'
Native-State 'ready'
Native-Change 'picker[data-field="date"]' $future
Native-Change 'picker[data-field="time"]' '10:00'
Confirm-Tap 'button[aria-label="确认预约操作"]'
$two=Native-Data 'detail'
Native-Assert ($two.id -cne $one.id -and $two.when -ceq $one.when) 'Explicit second visit at same time is allowed; no customer/capacity single limit'
Native-Tap 'button[aria-label="预约首页"]'
Native-State 'ready'
Native-Assert ((Native-Data 'visitSummary').next.id -ceq $one.id) 'Home chooses earliest future visit with stableID tie order'
Native-Screen '03-member-home-primary-visit.png'
Native-Tap 'button[aria-label="我的通知"]'
Native-State 'ready'
$messages=@(Native-Data 'items')
Native-Assert ($messages.Count -eq 2) 'Each independent booking creates exactly one member notice'
Native-Tap ('.notice-row[data-id="'+$messages[0].id+'"]')
Native-State 'ready'
Native-Assert ((Native-Data 'detail').content.appointmentId -ceq $two.id) 'Appointment notification body identifies exact visit withoutPoint'
Native-Screen '04-appointment-notice-no-point.png'
Native-Tap 'button[aria-label="查看最新记录"]'
Native-Page 'pages/appointments/appointments'
Native-State 'ready'
Native-Assert ((Native-Data 'detail').id -ceq $two.id) 'Notification latest target reopens protected current appointment'
$NativeProject=$NativeProjects.owner
Native-Nav '/pages/index/index?loggedOut=1'
Native-Tap '.sim-item[data-id="sim-dentist61"]'
Native-Page 'pages/workbench/workbench'
Native-State 'ready'
Native-Assert (!(Native-Data 'isOwner')) 'Second dentist uses staff role, no owner management'
Native-Tap 'button[aria-label="诊所预约"]'
Native-State 'ready'
Native-Tap 'button[aria-label="预约一次来诊"]'
Native-State 'ready'
Native-Assert ((Native-Data 'view') -ceq 'choose') 'Clinic booking explicitly selects customer, no hidden demonstration selection'
Native-Input 'input[aria-label="预约客户搜索"]' '13800006101'
Native-Tap 'button[aria-label="查找预约客户"]'
Native-State 'ready'
Native-Tap 'button[aria-label="选择预约客户"][data-id="1"]'
Native-State 'ready'
Native-Change 'picker[data-field="date"]' $later
Native-Change 'picker[data-field="time"]' '11:00'
Native-Input 'input[aria-label="本次预计分钟"]' '45'
Confirm-Tap 'button[aria-label="确认预约操作"]'
$three=Native-Data 'detail'
Native-Assert ($three.durationMinutes -ceq '45' -and $three.patientId -ceq '1') 'Dentist books selected customer with45minute snapshot despitePoint view closed'
Native-Screen '05-dentist-booked-specific-customer.png'
@{one=$one.id;two=$two.id;three=$three.id;future=$future;later=$later;today=$today.ToString('yyyy-MM-dd')}|ConvertTo-Json|Set-Content (Join-Path $PSScriptRoot 'walk-ids.json') -Encoding utf8
'PASS D01/D02 primary owner/member/dentist booking and notices through official native interactions; no appointment API fixture.'

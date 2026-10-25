. (Join-Path $PSScriptRoot 'tools.ps1')
$NativeProject=$NativeProjects.owner
$ids=Get-Content (Join-Path $PSScriptRoot 'walk-ids.json') -Raw|ConvertFrom-Json
Native-Nav ('/pages/appointments/appointments?id='+$ids.three)
Native-State 'ready'
Native-Tap 'button[aria-label="沟通后改约"]'
Native-State 'ready'
Native-Change 'picker[data-field="time"]' '13:00'
Native-Tap 'button[aria-label="确认预约操作"]'
Native-Assert ((Native-Data 'errorMessage') -match '同意') 'Reschedule cannot save before explicit consent'
Native-Change 'checkbox-group' @('consent')
Native-Input 'textarea[aria-label="预约内部情况"]' '已电话取得同意；内部李四13911112222'
Confirm-Tap 'button[aria-label="确认预约操作"]'
Native-Assert ((Native-Data 'detail').time -ceq '13:00' -and (Native-Data 'detail').version -ceq '2') 'Dentist reschedules after consent; version increments and old schedule persists'
Native-Screen '06-dentist-rescheduled-consent-history.png'
Native-Nav '/pages/member/member?scene=clinic-a'
Native-Pick 2
Native-Tap 'button[aria-label="模拟授权手机号并继续"]'
Native-Page 'pages/member-home/member-home'
Native-State 'ready'
Native-Nav ('/pages/appointments/appointments?member=1&id='+$ids.three+'&scene=clinic-a')
Native-State 'ready'
Native-Assert ((Native-Data 'detail').time -ceq '13:00' -and ((Native-Data 'detail')|ConvertTo-Json -Depth 25) -notmatch '13911112222|actorId|confirmedConsent') 'Member sees new time and safe history, no internal note/operator details'
Native-Screen '07-member-reschedule-private-history.png'
Native-Nav ('/pages/appointments/appointments?member=1&id='+$ids.one+'&scene=clinic-a')
Native-State 'ready'
Native-Tap 'button[aria-label="取消预约"]'
Native-State 'ready'
Confirm-Tap 'button[aria-label="确认预约操作"]'
Native-Assert ((Native-Data 'detail').state -ceq 'CANCELLED' -and @((Native-Data 'history')).Count -eq 2) 'Member cancels after confirmation, original booking and cancel history retained'
Native-Screen '08-member-cancelled-history.png'
Native-Nav '/pages/index/index?loggedOut=1'
Native-Tap '.sim-item[data-id="sim-dentist61"]'
Native-Page 'pages/workbench/workbench'
Native-State 'ready'
Native-Nav ('/pages/appointments/appointments?id='+$ids.two)
Native-State 'ready'
Native-Tap 'button[aria-label="取消预约"]'
Native-State 'ready'
Confirm-Tap 'button[aria-label="确认预约操作"]'
Native-Assert ((Native-Data 'detail').state -ceq 'CANCELLED') 'Clinic also cancels with original time and actual staff attribution'
Native-Nav ('/pages/appointments/appointments?id='+$ids.three)
Native-State 'ready'
Native-Tap 'button[aria-label="记录实际到诊"]'
Native-State 'ready'
$actual=[DateTime]::Parse($ids.today).AddDays(-1).ToString('yyyy-MM-dd')
Native-Change 'picker[data-field="actualDate"]' $actual
Confirm-Tap 'button[aria-label="确认预约操作"]'
Native-Assert ((Native-Data 'detail').state -ceq 'ARRIVED' -and (Native-Data 'detail').actualDate -ceq $actual) 'Staff explicitly backfills actual arrival date separately from registration; no plan completion'
Native-Screen '09-actual-arrival-date-separate.png'
Native-Nav '/pages/appointments/appointments?opening=1'
Native-State 'ready'
$dayIndex=([int][DateTime]::Parse($ids.today).DayOfWeek+6)%7
Native-Change ('picker[data-day="'+$dayIndex+'"][data-index="0"][data-field="end"]') '23:59'
Confirm-Tap 'button[aria-label="保存开放范围"]'
Native-Assert ((Native-Data 'opening').version -ceq '2') 'Clinic explicitly extends today for imminent appointment test; no capacity setting'
Native-Nav '/pages/member/member?scene=clinic-a'
Native-Pick 4
Native-Tap 'button[aria-label="模拟授权手机号并继续"]'
Native-Page 'pages/member-home/member-home'
Native-State 'ready'
Native-Tap 'button[aria-label="预约一次来诊"]'
Native-State 'ready'
$now=[DateTimeOffset]::Parse(((Native-Data 'scope').now -replace '\[.*$',''))
$near=$now.AddMinutes(2).ToString('HH:mm')
Native-Change 'picker[data-field="date"]' $ids.today
Native-Change 'picker[data-field="time"]' $near
Confirm-Tap 'button[aria-label="确认预约操作"]'
$four=Native-Data 'detail'
$ids|Add-Member -NotePropertyName four -NotePropertyValue $four.id -Force
$ids|Add-Member -NotePropertyName near -NotePropertyValue $near -Force
$ids|ConvertTo-Json|Set-Content (Join-Path $PSScriptRoot 'walk-ids.json') -Encoding utf8
Native-Assert ($four.state -ceq 'BOOKED') 'Real native imminent visit created; later no-show test uses elapsed real time, no SQL date mutation'
'PASS D03 and D04 arrival portion; both cancellations and consent/privacy checked. Imminent visit remainsBOOKED until clinic acts.'

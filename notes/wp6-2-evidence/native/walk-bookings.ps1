. (Join-Path $PSScriptRoot 'tools.ps1')
$ids=Get-Content (Join-Path $PSScriptRoot 'walk-ids.json') -Raw|ConvertFrom-Json
Native-Nav '/pages/workbench/workbench'
Native-State 'ready'
Native-Tap 'button[aria-label="诊所预约"]'
Native-State 'ready'
$today=[DateTime]::Parse((Native-Data 'scope').today)
$future=$today.AddDays(2).ToString('yyyy-MM-dd')
Native-Tap 'button[aria-label="开放范围设置"]'
Native-State 'ready'
foreach($day in 0..6){Native-Tap ('button[aria-label="增加开放时段"][data-day="'+$day+'"]')}
Confirm-Tap 'button[aria-label="保存开放范围"]'
Native-Assert ((Native-Data 'opening').configured) 'Dentist sets real seven-day opening range without Point permission'
Native-Nav '/pages/member/member?scene=clinic-a'
Native-Pick 0
Native-Tap 'button[aria-label="模拟授权手机号并继续"]'
Native-Page 'pages/member-home/member-home'
Native-State 'ready'
Native-Assert (@((Native-Data 'visitSummary').planPreviews).Count -eq 2) 'Member home presents two unbooked personal plans separately from actual visits'
Native-Screen '04-member-home-future-plans.png'
Native-Tap 'button[aria-label="查看本人未来计划"]'
Native-State 'ready'
Native-Tap ('[aria-label="打开来诊计划"][data-id="'+$ids.planOne+'"]')
Native-State 'ready'
Native-Assert ((Native-Data 'detail').steps.Count -eq 4) 'Member reads all future steps, no fabricated starting date'
Native-Tap 'button[aria-label="预约当前计划步骤"]'
Native-Page 'pages/appointments/appointments'
Native-State 'ready'
Native-Assert ((Native-Data 'plan').current.durationMinutes -ceq '60') 'Plan booking uses personal60 minute snapshot, not clinic30 or public45'
Native-Change 'picker[data-field="date"]' $future
Native-Change 'picker[data-field="time"]' '10:00'
Confirm-Tap 'button[aria-label="确认预约操作"]'
$one=Native-Data 'detail'
Native-Assert ($one.planId -ceq $ids.planOne -and $one.durationMinutes -ceq '60' -and $one.reminder.state -ceq 'WAITING') 'First plan booking succeeds and persists a future24h task'
Native-Tap 'button[aria-label="查看关联来诊计划"]'
Native-State 'ready'
Native-Assert ((Native-Data 'detail').bookedAppointment.id -ceq $one.id) 'Plan exposes existing booking instead of a second booking entrance'
Native-Nav '/pages/member-home/member-home?scene=clinic-a'
Native-State 'ready'
Native-Tap 'button[aria-label="查看本人未来计划"]'
Native-State 'ready'
Native-Tap ('[aria-label="打开来诊计划"][data-id="'+$ids.planTwo+'"]')
Native-State 'ready'
Native-Tap 'button[aria-label="预约当前计划步骤"]'
Native-State 'ready'
Native-Change 'picker[data-field="date"]' $future
Native-Change 'picker[data-field="time"]' '10:00'
Confirm-Tap 'button[aria-label="确认预约操作"]'
$two=Native-Data 'detail'
Native-Tap 'button[aria-label="预约首页"]'
Native-State 'ready'
Native-Tap 'button[aria-label="预约一次来诊"]'
Native-State 'ready'
Native-Change 'picker[data-field="date"]' $future
Native-Change 'picker[data-field="time"]' '10:00'
Confirm-Tap 'button[aria-label="确认预约操作"]'
$three=Native-Data 'detail'
Native-Assert ($one.id -cne $two.id -and $two.id -cne $three.id -and $null -eq $three.planId -and $one.when -ceq $two.when -and $two.when -ceq $three.when) 'Two independent plans and one standalone appointment coexist at identical time'
Native-Screen '05-member-unplanned-visit-still-available.png'
Native-Tap 'button[aria-label="预约首页"]'
Native-State 'ready'
Native-Tap 'button[aria-label="全部来诊预约"]'
Native-State 'ready'
Native-Assert (@(Native-Data 'items').Count -eq 3) 'Member actual appointment list contains all three independent records'
Native-Screen '06-three-appointments-with-plan-labels.png'
$ids|Add-Member -NotePropertyName appointmentOne -NotePropertyValue $one.id -Force
$ids|Add-Member -NotePropertyName appointmentTwo -NotePropertyValue $two.id -Force
$ids|Add-Member -NotePropertyName appointmentThree -NotePropertyValue $three.id -Force
$ids|Add-Member -NotePropertyName future -NotePropertyValue $future -Force
$ids|Add-Member -NotePropertyName today -NotePropertyValue $today.ToString('yyyy-MM-dd') -Force
$ids|ConvertTo-Json -Depth 6|Set-Content (Join-Path $PSScriptRoot 'walk-ids.json') -Encoding utf8

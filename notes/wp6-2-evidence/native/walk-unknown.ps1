. (Join-Path $PSScriptRoot 'tools.ps1')
$ids=Get-Content (Join-Path $PSScriptRoot 'walk-ids.json') -Raw|ConvertFrom-Json
Invoke-Native 'automation_runtime_info' @('--action','currentPage')|Out-Null
Native-Nav '/pages/member/member?scene=clinic-a'
Native-Pick 6
Native-Tap 'button[aria-label="模拟授权手机号并继续"]'
Native-Page 'pages/member-home/member-home'
Native-State 'ready'
Native-Nav ('/pages/notices/notices?member=1&scene=clinic-a&id='+$ids.reminderSixNotice)
Native-State 'ready'
$words=Invoke-Native 'automation_element_action' @('--action','text','--selector','.member-page')
Native-Assert (($words|ConvertTo-Json -Depth 6) -match '来诊安排' -and ($words|ConvertTo-Json -Depth 6) -notmatch '单次来诊') 'Fresh final-source native project labels planned reminder as generic visit arrangement'
Native-Screen '19-final-reminder-generic-visit-label.png'
Native-Tap 'button[aria-label="通知首页"]'
Native-State 'ready'
Native-Tap 'button[aria-label="预约一次来诊"]'
Native-State 'ready'
$future=([DateTime]::Parse($ids.today)).AddDays(6).ToString('yyyy-MM-dd')
Native-Change 'picker[data-field="date"]' $future
Native-Change 'picker[data-field="time"]' '10:00'
Confirm-Tap 'button[aria-label="确认预约操作"]'
$seven=Native-Data 'detail'
Native-Assert ($seven.state -ceq 'BOOKED' -and (Native-Data 'scope').today -ceq $ids.today) 'UNKNOWN fake outcome does not roll back booking or advance authentication clock'
$ids|Add-Member -NotePropertyName appointmentSeven -NotePropertyValue $seven.id -Force
$ids|ConvertTo-Json -Depth 6|Set-Content (Join-Path $PSScriptRoot 'walk-ids.json') -Encoding utf8
& wsl -d Ubuntu-Hermes -- python3 /mnt/d/Project/LoopBase/notes/wp6-2-evidence/native/advance-reminder.py $seven.id
$unknown=$false
foreach($poll in 1..10){Native-Tap 'button[aria-label="刷新预约"]';Native-State 'ready';if((Native-Data 'detail').reminder.noticeState -ceq 'UNKNOWN'){$unknown=$true;break};Start-Sleep -Milliseconds 500}
Native-Assert ($unknown -and (Native-Data 'detail').state -ceq 'BOOKED') 'Due reminder result UNKNOWN preserves saved booking and stops automatic retry'
Native-Screen '20-member-reminder-unknown-booking-kept.png'
Native-Nav '/pages/index/index?loggedOut=1'
Native-Tap '.sim-item[data-id="sim-dentist62"]'
Native-Page 'pages/workbench/workbench'
Native-State 'ready'
Native-Nav ('/pages/appointments/appointments?id='+$seven.id)
Native-State 'ready'
$messages=@((Native-Data 'detail').notifications)
Native-Assert ($messages.Count -eq 2 -and @($messages|Where-Object{$_.state -ceq 'UNKNOWN'}).Count -eq 2) 'Dentist reads only this visit result and reminder UNKNOWN states'
$reminder=@($messages|Where-Object{$_.type -ceq 'APPOINTMENT_REMINDER'})[0]
$ids|Add-Member -NotePropertyName unknownReminderNotice -NotePropertyValue $reminder.id -Force
$ids|ConvertTo-Json -Depth 6|Set-Content (Join-Path $PSScriptRoot 'walk-ids.json') -Encoding utf8
Native-Nav '/pages/notices/notices?member=0'
Native-State 'expired'
Native-Assert (-not (Native-Data 'detail').id) 'Appointment visibility does not grant dentist OWNER notice management'
Native-Screen '21-dentist-owner-management-denied.png'

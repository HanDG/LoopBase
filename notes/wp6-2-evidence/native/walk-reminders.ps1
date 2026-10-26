. (Join-Path $PSScriptRoot 'tools.ps1')
$ids=Get-Content (Join-Path $PSScriptRoot 'walk-ids.json') -Raw|ConvertFrom-Json
& wsl -d Ubuntu-Hermes -- python3 /mnt/d/Project/LoopBase/notes/wp6-2-evidence/native/advance-reminder.py $ids.appointmentThree
Native-Nav ('/pages/appointments/appointments?id='+$ids.appointmentThree)
Native-State 'ready'
$accepted=$false
foreach($poll in 1..10){Native-Tap 'button[aria-label="刷新预约"]';Native-State 'ready';if((Native-Data 'detail').reminder.noticeState -ceq 'ACCEPTED'){$accepted=$true;break};Start-Sleep -Milliseconds 500}
Native-Assert $accepted 'Existing standalone visit becomes due and is accepted once by isolated fake channel'
Native-Assert ((Native-Data 'scope').today -ceq $ids.today) 'Reminder test clock does not advance authentication or appointment database clock'
Native-Screen '15-due-reminder-simulated-accepted.png'
Native-Nav ('/pages/appointments/appointments?id='+$ids.appointmentFive)
Native-State 'ready'
Native-Tap 'button[aria-label="取消预约"]'
Native-State 'ready'
Confirm-Tap 'button[aria-label="确认预约操作"]'
Native-Assert ((Native-Data 'detail').reminder.state -ceq 'SUPERSEDED') 'Clinic cancellation stops original waiting reminder without step completion'
Native-Nav ('/pages/appointments/appointments?id='+$ids.appointmentSix)
Native-State 'ready'
Native-Tap 'button[aria-label="沟通后改约"]'
Native-State 'ready'
$newDate=([DateTime]::Parse($ids.today)).AddDays(5).ToString('yyyy-MM-dd')
Native-Change 'picker[data-field="date"]' $newDate
Native-Change 'picker[data-field="time"]' '13:00'
Native-Input 'textarea[aria-label="预约内部情况"]' '已与客户协商改到新时间，内部记录13911112222'
Native-Change 'checkbox-group' @('consent')
Confirm-Tap 'button[aria-label="确认预约操作"]'
Native-Assert ((Native-Data 'detail').date -ceq $newDate -and (Native-Data 'detail').version -ceq '2' -and (Native-Data 'detail').reminder.appointmentVersion -ceq '2') 'Consented reschedule saves new version2 and its own reminder task'
& wsl -d Ubuntu-Hermes -- python3 /mnt/d/Project/LoopBase/notes/wp6-2-evidence/native/advance-reminder.py $ids.appointmentSix --version 1 --offset-seconds 1
foreach($poll in 1..3){Native-Tap 'button[aria-label="刷新预约"]';Native-State 'ready'}
$current=Native-Data 'detail'
Native-Assert ($current.reminder.state -ceq 'WAITING' -and @($current.notifications|Where-Object{$_.type -ceq 'APPOINTMENT_REMINDER'}).Count -eq 0) 'Passing old version1 due does not emit an obsolete reminder; version2 remains waiting'
Native-Screen '16-old-due-passed-new-version-still-waiting.png'
& wsl -d Ubuntu-Hermes -- python3 /mnt/d/Project/LoopBase/notes/wp6-2-evidence/native/advance-reminder.py $ids.appointmentSix --version 2
$accepted=$false
foreach($poll in 1..10){Native-Tap 'button[aria-label="刷新预约"]';Native-State 'ready';if((Native-Data 'detail').reminder.noticeState -ceq 'ACCEPTED'){$accepted=$true;break};Start-Sleep -Milliseconds 500}
$current=Native-Data 'detail'
Native-Assert ($accepted -and @($current.notifications|Where-Object{$_.type -ceq 'APPOINTMENT_REMINDER'}).Count -eq 1) 'Only current version2 emits one accepted reminder'
$notice=@($current.notifications|Where-Object{$_.type -ceq 'APPOINTMENT_REMINDER'})[0].id
Native-Screen '17-current-rescheduled-reminder-accepted-once.png'
Native-Nav '/pages/member/member?scene=clinic-a'
Native-Pick 4
Native-Tap 'button[aria-label="模拟授权手机号并继续"]'
Native-Page 'pages/member-home/member-home'
Native-State 'ready'
Native-Tap 'button[aria-label="我的通知"]'
Native-State 'ready'
Native-Tap ('.notice-row[data-id="'+$notice+'"]')
Native-State 'ready'
$message=Native-Data 'detail'
Native-Assert ($message.content.date -ceq $newDate -and $message.content.time -ceq '13:00' -and $message.content.title -ceq '来诊提醒' -and -not (($message|ConvertTo-Json -Depth 15) -match '13911112222|balance')) 'Member reminder uses safe current time, no internal phone or Point payload'
Native-Screen '18-member-reminder-safe-body.png'
Native-Tap 'button[aria-label="查看最新记录"]'
Native-State 'ready'
Native-Assert ((Native-Data 'detail').id -ceq $ids.appointmentSix -and (Native-Data 'detail').date -ceq $newDate) 'Reminder link reauthorizes and opens latest appointment'
$ids|Add-Member -NotePropertyName reminderThree -NotePropertyValue 'standalone-accepted' -Force
$ids|Add-Member -NotePropertyName reminderSixNotice -NotePropertyValue $notice -Force
$ids|Add-Member -NotePropertyName rescheduledDate -NotePropertyValue $newDate -Force
$ids|ConvertTo-Json -Depth 6|Set-Content (Join-Path $PSScriptRoot 'walk-ids.json') -Encoding utf8

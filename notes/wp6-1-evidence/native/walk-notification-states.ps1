. (Join-Path $PSScriptRoot 'tools.ps1')
$NativeProject=$NativeProjects.owner
$ids=Get-Content (Join-Path $PSScriptRoot 'walk-ids.json') -Raw|ConvertFrom-Json
function Wait-AppointmentNotice([string]$Expected){for($i=0;$i -lt 8;$i++){if(@((Native-Data 'detail').notifications)[0].state -ceq $Expected){return};Native-Tap 'button[aria-label="刷新预约"]';Native-State 'ready'};throw "Notice did not become $Expected"}
& wsl -d Ubuntu-Hermes -- bash /mnt/d/Project/LoopBase/notes/wp6-1-evidence/native/restart.sh ACCEPTED disabled true > (Join-Path $PSScriptRoot 'restart-disabled.log')
if($LASTEXITCODE -ne 0){throw 'Disabled restart failed'}
Native-Nav '/pages/member/member?scene=clinic-a'
Native-Pick 10
Native-Tap 'button[aria-label="模拟授权手机号并继续"]'
Native-Page 'pages/member-home/member-home'
Native-State 'ready'
Native-Tap 'button[aria-label="预约一次来诊"]'
Native-State 'ready'
$later=[DateTime]::Parse($ids.today).AddDays(6).ToString('yyyy-MM-dd')
Native-Change 'picker[data-field="date"]' $later
Native-Change 'picker[data-field="time"]' '10:00'
Confirm-Tap 'button[aria-label="确认预约操作"]'
$six=Native-Data 'detail'
Native-Assert ($six.state -ceq 'BOOKED') 'Unconfigured notification channel does not roll back successful appointment'
$ids|Add-Member -NotePropertyName six -NotePropertyValue $six.id -Force
$ids|ConvertTo-Json|Set-Content (Join-Path $PSScriptRoot 'walk-ids.json') -Encoding utf8
Native-Nav '/pages/index/index?loggedOut=1'
Native-Tap '.sim-item[data-id="sim-dentist61"]'
Native-Page 'pages/workbench/workbench'
Native-State 'ready'
Native-Nav ('/pages/appointments/appointments?id='+$six.id)
Native-State 'ready'
Wait-AppointmentNotice 'BLOCKED'
Native-Assert (@((Native-Data 'detail').notifications)[0].needsContact) 'Dentist can see this appointment blocked/needs contact without owner notice management'
Native-Screen '17-dentist-appointment-notice-blocked.png'
Native-Nav '/pages/notices/notices?member=0'
Native-State 'expired'
Native-Assert (-not (Native-Data 'detail').id) 'Dentist remains forbidden from owner notification management'
Native-Screen '18-dentist-owner-management-denied.png'
& wsl -d Ubuntu-Hermes -- bash /mnt/d/Project/LoopBase/notes/wp6-1-evidence/native/restart.sh UNKNOWN fake true > (Join-Path $PSScriptRoot 'restart-unknown.log')
if($LASTEXITCODE -ne 0){throw 'Unknown restart failed'}
Native-Nav '/pages/member/member?scene=clinic-a'
Native-Pick 12
Native-Tap 'button[aria-label="模拟授权手机号并继续"]'
Native-Page 'pages/member-home/member-home'
Native-State 'ready'
Native-Nav ('/pages/appointments/appointments?member=1&id='+$ids.five+'&scene=clinic-a')
Native-State 'ready'
Native-Tap 'button[aria-label="取消预约"]'
Native-State 'ready'
Confirm-Tap 'button[aria-label="确认预约操作"]'
Native-Assert ((Native-Data 'detail').state -ceq 'CANCELLED') 'Existing closed-day appointment can still be cancelled; unknown send does not undo cancellation'
Native-Nav '/pages/index/index?loggedOut=1'
Native-Tap '.sim-item[data-id="sim-dentist61"]'
Native-Page 'pages/workbench/workbench'
Native-State 'ready'
Native-Nav ('/pages/appointments/appointments?id='+$ids.five)
Native-State 'ready'
Wait-AppointmentNotice 'UNKNOWN'
Native-Screen '19-dentist-appointment-notice-unknown.png'
Native-Nav '/pages/index/index?loggedOut=1'
Native-Tap '.sim-item[data-id="sim-owner61"]'
Native-Page 'pages/workbench/workbench'
Native-State 'ready'
Native-Tap 'button[aria-label="通知情况"]'
Native-State 'ready'
$items=@(Native-Data 'items')
Native-Assert ($items.Count -eq 2 -and @($items|Where-Object{$_.state -ceq 'BLOCKED'}).Count -eq 1 -and @($items|Where-Object{$_.state -ceq 'UNKNOWN'}).Count -eq 1) 'Owner sees two distinct followups; blocked and unknown do not claim delivered'
Native-Screen '20-owner-two-notification-followups.png'
'PASS D05 blocked/unknown real fake-provider states, staff-only appointment diagnosis, owner management permission boundary and unchanged appointment facts.'

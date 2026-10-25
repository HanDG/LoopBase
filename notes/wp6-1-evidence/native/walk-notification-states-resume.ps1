. (Join-Path $PSScriptRoot 'tools.ps1')
$NativeProject=$NativeProjects.owner
$ids=Get-Content (Join-Path $PSScriptRoot 'walk-ids.json') -Raw|ConvertFrom-Json
Native-Nav ('/pages/appointments/appointments?id='+$ids.five)
Native-State 'ready'
$messages=@((Native-Data 'detail').notifications)
Native-Assert ($messages[0].id -ceq '10' -and $messages[0].state -ceq 'UNKNOWN' -and $messages[1].id -ceq '8') 'Fixed numeric order shows newUNKNOWN10 before oldACCEPTED8; no business replay needed'
Native-Screen '19-dentist-appointment-notice-unknown.png'
Native-Nav '/pages/index/index?loggedOut=1'
Native-Tap '.sim-item[data-id="sim-owner61"]'
Native-Page 'pages/workbench/workbench'
Native-State 'ready'
Native-Tap 'button[aria-label="通知情况"]'
Native-State 'ready'
$items=@(Native-Data 'items')
Native-Assert ($items.Count -eq 2 -and @($items|Where-Object{$_.state -ceq 'BLOCKED'}).Count -eq 1 -and @($items|Where-Object{$_.state -ceq 'UNKNOWN'}).Count -eq 1) 'Owner sees both remaining followups; no false delivered state'
Native-Screen '20-owner-two-notification-followups.png'
'PASS D05 final-source sorted send states; original mutation remained saved once, resume only read/login.'

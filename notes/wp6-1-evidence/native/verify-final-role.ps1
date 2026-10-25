. (Join-Path $PSScriptRoot 'tools.ps1')
$NativeProject=$NativeProjects.verification
Native-Page 'pages/appointments/appointments'
Native-State 'ready'
Native-Assert (@((Native-Data 'history')|Where-Object{$_.actorRoleLabel -ceq '牙医'}).Count -eq 3) 'Final current-source verification copy displays three human dentist role labels'
Native-Assert ((Native-Data 'historyExpanded')) 'History only appears after actual native expand tap'
Native-Screen '26-final-staff-history-natural-role.png'
'PASS final label read-only check; new isolated verification project used because original automator disconnected after refresh. Main business flows were already completed.'

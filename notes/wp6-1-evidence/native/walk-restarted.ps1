. (Join-Path $PSScriptRoot 'tools.ps1')
$NativeProject=$NativeProjects.owner
$ids=Get-Content (Join-Path $PSScriptRoot 'walk-ids.json') -Raw|ConvertFrom-Json
& wsl -d Ubuntu-Hermes -- python3 /mnt/d/Project/LoopBase/notes/wp6-1-evidence/native/snapshot.py before > (Join-Path $PSScriptRoot 'snapshot-before.log')
if($LASTEXITCODE -ne 0){throw 'Before snapshot failed'}
& wsl -d Ubuntu-Hermes -- bash /mnt/d/Project/LoopBase/notes/wp6-1-evidence/native/restart.sh ACCEPTED fake true > (Join-Path $PSScriptRoot 'restart-final.log')
if($LASTEXITCODE -ne 0){throw 'Final restart failed'}
Native-Nav '/pages/member/member?scene=clinic-a'
Native-Pick 14
Native-Tap 'button[aria-label="模拟授权手机号并继续"]'
Native-Page 'pages/member-home/member-home'
Native-State 'ready'
Native-Assert ((Native-Data 'visitSummary').next.id -ceq $ids.six -and (Native-Data 'balance') -ceq '0') 'Fresh authorized login after sameDB/currentjar restart preserves next appointment andPoint0'
Native-Screen '21-final-member-home-primary-visit.png'
Native-Tap 'button[aria-label="全部来诊预约"]'
Native-State 'ready'
Native-Assert (@(Native-Data 'items').Count -eq 1 -and @((Native-Data 'items'))[0].id -ceq $ids.six) 'Only remaining active visit is appointment6 after restart'
Native-Screen '22-final-member-active-appointments.png'
Native-Nav ('/pages/appointments/appointments?member=1&id='+$ids.one+'&scene=clinic-a')
Native-State 'ready'
Native-Assert (!(Native-Data 'historyExpanded')) 'Final source keeps old processing history folded by default'
Native-Tap 'button[aria-label="展开预约处理经过"]'
Native-Assert ((Native-Data 'historyExpanded') -and @((Native-Data 'history')).Count -eq 2) 'Actual native history expand button reveals original booking and cancellation'
Native-Screen '23-final-member-cancel-history-expanded.png'
Native-Tap 'button[aria-label="预约首页"]'
Native-State 'ready'
Native-Tap 'button[aria-label="我的通知"]'
Native-State 'ready'
$old=@((Native-Data 'items')|Where-Object{$_.noticeType -ceq 'APPOINTMENT_BOOK' -and $_.content.appointmentId -ceq $ids.one})[0]
Native-Tap ('.notice-row[data-id="'+$old.id+'"]')
Native-State 'ready'
Native-Assert ((Native-Data 'detail').content.appointmentState -ceq 'BOOKED') 'Old booking message remains historicalBOOKED, not rewritten by later cancellation'
Native-Tap 'button[aria-label="查看最新记录"]'
Native-State 'ready'
Native-Assert ((Native-Data 'detail').state -ceq 'CANCELLED' -and (Native-Data 'detail').id -ceq $ids.one) 'Old message latest target rechecks and displays current cancelled appointment'
Native-Screen '24-old-message-latest-cancelled-record.png'
Native-Tap 'button[aria-label="返回预约上一级"]'
Native-Page 'pages/notices/notices'
Native-State 'ready'
Native-Nav '/pages/index/index?loggedOut=1'
Native-Tap '.sim-item[data-id="sim-owner61"]'
Native-Page 'pages/workbench/workbench'
Native-State 'ready'
Native-Assert ((Native-Data 'visitSummary').appointmentCount -ceq '0' -and (Native-Data 'exchangeCount') -ceq '0') 'Today excludes manual no-show and arrival; actual exchange bell remains0'
Native-Tap 'button[aria-label="通知情况"]'
Native-State 'ready'
Native-Assert (@(Native-Data 'items').Count -eq 2) 'Restart does not automatically resendUNKNOWN/BLOCKED; both followups persist'
Native-Screen '25-restarted-owner-followups.png'
& wsl -d Ubuntu-Hermes -- python3 /mnt/d/Project/LoopBase/notes/wp6-1-evidence/native/snapshot.py after > (Join-Path $PSScriptRoot 'snapshot-after.log')
if($LASTEXITCODE -ne 0){throw 'After snapshot failed'}
$before=Get-Content (Join-Path $PSScriptRoot 'snapshot-before.json') -Raw
$after=Get-Content (Join-Path $PSScriptRoot 'snapshot-after.json') -Raw
Native-Assert ($before -ceq $after) 'All15 business table hashes/counts, appointment outcomes andV9 unchanged across restart/newlogins/native reads'
'PASS D06 current source actual history fold, original source return, frozen oldbody/current target, sameDB process restart and no implicit retries.'

. (Join-Path $PSScriptRoot 'tools.ps1')
$ids=Get-Content (Join-Path $PSScriptRoot 'walk-ids.json') -Raw|ConvertFrom-Json
Native-Nav '/pages/member/member?scene=clinic-a'
Native-Pick 8
Native-Tap 'button[aria-label="模拟授权手机号并继续"]'
Native-Page 'pages/member-home/member-home'
Native-State 'ready'
Native-Assert ((Native-Data 'balance') -ceq '0') 'Fresh member login after restart still has zero Point'
Native-Screen '26-restart-member-home.png'
Native-Nav ('/pages/visit-plans/visit-plans?member=1&scene=clinic-a&id='+$ids.planOne)
Native-State 'ready'
$p=Native-Data 'detail'
Native-Assert ($p.version -ceq '3' -and $p.steps.Count -eq 3 -and $p.steps[0].actualCompletedDate -ceq $ids.actualCompletedDate -and $p.steps[2].id -ceq $ids.oneSteps[3] -and $p.bookedAppointment.id -ceq $ids.appointmentSix) 'Restart preserves actual completion, stable remaining IDs and original booked link'
Native-Tap 'button[aria-label="展开计划处理经过"]'
Native-Screen '27-restart-member-plan-history.png'
Native-Nav ('/pages/notices/notices?member=1&scene=clinic-a&id='+$ids.reminderSixNotice)
Native-State 'ready'
Native-Assert ((Native-Data 'detail').content.date -ceq $ids.rescheduledDate) 'Old safe reminder content remains frozen after restart'
Native-Tap 'button[aria-label="查看最新记录"]'
Native-State 'ready'
Native-Assert ((Native-Data 'detail').id -ceq $ids.appointmentSix -and (Native-Data 'detail').reminder.state -ceq 'EMITTED') 'Old reminder reauthorizes latest appointment, without rebuilding a task'
Native-Nav '/pages/index/index?loggedOut=1'
Native-Tap '.sim-item[data-id="sim-owner62"]'
Native-Page 'pages/workbench/workbench'
Native-State 'ready'
Native-Nav ('/pages/visit-plans/visit-plans?id='+$ids.planOne)
Native-State 'ready'
$p=Native-Data 'detail'
Native-Assert ($p.originalSnapshot.steps.Count -eq 4 -and $p.templateVersion -ceq '1') 'OWNER still sees original four-step template v1 snapshot after public template v2'
Native-Tap 'button[aria-label="展开计划处理经过"]'
Native-Screen '28-restart-owner-original-snapshot.png'
Native-Nav ('/pages/notices/notices?member=0&id='+$ids.unknownReminderNotice)
Native-State 'ready'
$d=Native-Data 'detail'
Native-Assert ($d.state -ceq 'UNKNOWN' -and $d.attempts.Count -eq 2 -and $d.actions.Count -eq 2 -and -not $d.needsContact) 'Restart retains contact resolution and UNKNOWN attempts, no automatic retry'
Native-Screen '29-restart-owner-unknown-contact.png'

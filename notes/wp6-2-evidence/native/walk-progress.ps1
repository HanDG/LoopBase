. (Join-Path $PSScriptRoot 'tools.ps1')
$ids=Get-Content (Join-Path $PSScriptRoot 'walk-ids.json') -Raw|ConvertFrom-Json
$actual=([DateTime]::Parse($ids.today)).AddDays(-1).ToString('yyyy-MM-dd')
Native-Nav '/pages/index/index?loggedOut=1'
Native-Tap '.sim-item[data-id="sim-dentist62"]'
Native-Page 'pages/workbench/workbench'
Native-State 'ready'
Native-Nav ('/pages/appointments/appointments?id='+$ids.appointmentOne)
Native-State 'ready'
Native-Tap 'button[aria-label="记录实际到诊"]'
Native-State 'ready'
Native-Change 'picker[data-field="actualDate"]' $actual
Confirm-Tap 'button[aria-label="确认预约操作"]'
Native-Tap 'button[aria-label="查看关联来诊计划"]'
Native-State 'ready'
Native-Assert ((Native-Data 'detail').currentStepId -ceq $ids.oneSteps[0]) 'Recording actual arrival does not complete plan step'
Native-Tap 'button[aria-label="确认当前步骤完成"]'
Native-Change 'picker[aria-label="步骤实际完成日期"]' $actual
Confirm-Tap 'button[aria-label="保存来诊安排"]'
$p=Native-Data 'detail'
$nextDate=([DateTime]::Parse($actual)).AddDays(7).ToString('yyyy-MM-dd')
Native-Assert ($p.steps[0].actualCompletedDate -ceq $actual -and $p.currentStepId -ceq $ids.oneSteps[1] -and $p.current.expectedDate -ceq $nextDate) 'Separate actual completion date drives next step7days, not booked or recorded date'
Native-Screen '07-actual-completion-next-estimate.png'
Native-Nav ('/pages/visit-plans/visit-plans?id='+$ids.planTwo)
Native-State 'ready'
Native-Assert ((Native-Data 'detail').currentStepId -ceq $ids.twoSteps[0]) 'Completing planOne did not advance independent planTwo'
Native-Tap 'button[aria-label="确认当前步骤完成"]'
Native-Change 'picker[aria-label="步骤实际完成日期"]' $actual
Native-Screen '08-completion-warns-original-booking-remains.png'
Confirm-Tap 'button[aria-label="保存来诊安排"]'
$two=Native-Data 'detail'
Native-Assert ($two.currentStepId -ceq $ids.twoSteps[1] -and $two.bookedAppointment.id -ceq $ids.appointmentTwo -and $two.bookedAppointment.stepId -ceq $ids.twoSteps[0]) 'Step completion leaves original BOOKED on old step and keeps plan occupied'
Native-Screen '09-next-step-with-original-booking-still-held.png'
Native-Nav ('/pages/visit-plans/visit-plans?id='+$ids.planOne)
Native-State 'ready'
Native-Tap 'button[aria-label="调整来诊安排"]'
Native-Input 'input[aria-label="步骤预计分钟"][data-index="1"]' '55'
Native-Input 'textarea[aria-label="计划调整原因"]' '调整参考时长，移除尚未开始的中间步骤'
Native-Tap 'button[aria-label="移除未完成步骤"][data-index="2"]'
Native-Assert ((Native-Data 'form').steps[2].id -ceq $ids.oneSteps[3]) 'Deleting middle C retains stable D ID and relative order'
Confirm-Tap 'button[aria-label="保存来诊安排"]'
$revised=Native-Data 'detail'
Native-Assert ($revised.steps.Count -eq 3 -and $revised.steps[2].id -ceq $ids.oneSteps[3] -and $revised.originalSnapshot.steps.Count -eq 4 -and $revised.steps[0].actualCompletedDate -ceq $actual) 'Actual form saves revised future parameters, retains completed prefix and original four-step snapshot'
Native-Screen '10-middle-step-removed-completed-prefix-retained.png'
Native-Nav ('/pages/appointments/appointments?id='+$ids.appointmentOne)
Native-State 'ready'
Native-Assert ((Native-Data 'detail').durationMinutes -ceq '60' -and (Native-Data 'detail').actualDate -ceq $actual) 'Old arrival date and60minute snapshot do not follow personal55minute change'
Native-Tap 'button[aria-label="查看关联来诊计划"]'
Native-State 'ready'
Native-Tap 'button[aria-label="预约当前计划步骤"]'
Native-State 'ready'
$near=([DateTimeOffset]::Parse(((Native-Data 'scope').now -replace '\[.*\]$',''))).AddMinutes(3)
Native-Change 'picker[data-field="date"]' $near.ToString('yyyy-MM-dd')
Native-Change 'picker[data-field="time"]' $near.ToString('HH:mm')
Confirm-Tap 'button[aria-label="确认预约操作"]'
$four=Native-Data 'detail'
Native-Assert ($four.planId -ceq $ids.planOne -and $four.stepId -ceq $ids.oneSteps[1] -and $four.durationMinutes -ceq '55' -and $four.reminder.state -ceq 'NOT_SCHEDULED') 'Dentist books current personal step55minutes outside estimated date; under24h has no reminder task'
Native-Screen '11-near-current-step-booking-no-expired-reminder.png'
$ids|Add-Member -NotePropertyName appointmentFour -NotePropertyValue $four.id -Force
$ids|Add-Member -NotePropertyName nearDate -NotePropertyValue $near.ToString('yyyy-MM-dd') -Force
$ids|Add-Member -NotePropertyName nearTime -NotePropertyValue $near.ToString('HH:mm') -Force
$ids|Add-Member -NotePropertyName actualCompletedDate -NotePropertyValue $actual -Force
$ids|ConvertTo-Json -Depth 6|Set-Content (Join-Path $PSScriptRoot 'walk-ids.json') -Encoding utf8

. (Join-Path $PSScriptRoot 'tools.ps1')
$ids=Get-Content (Join-Path $PSScriptRoot 'walk-ids.json') -Raw|ConvertFrom-Json
Native-Nav ('/pages/visit-plans/visit-plans?id='+$ids.planTwo)
Native-State 'ready'
Native-Tap 'button[aria-label="调整来诊安排"]'
Native-Input 'input[aria-label="步骤间隔天数"][data-index="1"]' '6'
Native-Input 'textarea[aria-label="计划调整原因"]' '核对后改为6天参考间隔'
Invoke-Native 'automation_wx_api' @('--action','mock','--method','request','--result-file',(Join-Path $PSScriptRoot '../../wp5-2-evidence/native/write-unavailable.json'))|Out-Null
try{Confirm-Tap 'button[aria-label="保存来诊安排"]';Native-Assert ((Native-Data 'unknown') -eq $true) 'Controlled500 preserves original plan-update operation on current visible view'}
finally{Invoke-Native 'automation_wx_api' @('--action','restore','--method','request')|Out-Null}
Native-Screen '12-plan-original-operation-reconcile-visible.png'
Native-Tap 'button[aria-label="核对本次计划操作"]'
Native-State 'ready'
Native-Assert ((Native-Data 'detail').version -ceq '3' -and (Native-Data 'detail').steps[1].days -ceq '6') 'Actual current-page reconcile saves original personal update once'
Native-Nav '/pages/member/member?scene=clinic-a'
Native-Pick 2
Native-Tap 'button[aria-label="模拟授权手机号并继续"]'
Native-Page 'pages/member-home/member-home'
Native-State 'ready'
Native-Nav ('/pages/appointments/appointments?member=1&scene=clinic-a&id='+$ids.appointmentTwo)
Native-State 'ready'
Native-Tap 'button[aria-label="取消预约"]'
Native-State 'ready'
Confirm-Tap 'button[aria-label="确认预约操作"]'
Native-Assert ((Native-Data 'detail').state -ceq 'CANCELLED') 'Member explicitly cancels old booking, not the completed step'
Native-Tap 'button[aria-label="查看关联来诊计划"]'
Native-State 'ready'
Native-Assert ((Native-Data 'detail').currentStepId -ceq $ids.twoSteps[1] -and -not (Native-Data 'detail').bookedAppointment.id) 'Cancellation releases plan occupancy without changing actual progress'
Native-Tap 'button[aria-label="预约当前计划步骤"]'
Native-State 'ready'
$later=([DateTime]::Parse($ids.today)).AddDays(3).ToString('yyyy-MM-dd')
Native-Change 'picker[data-field="date"]' $later
Native-Change 'picker[data-field="time"]' '11:00'
Confirm-Tap 'button[aria-label="确认预约操作"]'
$five=Native-Data 'detail'
Native-Assert ($five.id -cne $ids.appointmentTwo -and $five.stepId -ceq $ids.twoSteps[1]) 'After old booking cancellation member books current next step as a new record'
Native-Nav '/pages/index/index?loggedOut=1'
Native-Tap '.sim-item[data-id="sim-dentist62"]'
Native-Page 'pages/workbench/workbench'
Native-State 'ready'
Native-Nav ('/pages/appointments/appointments?id='+$ids.appointmentFour)
Native-State 'ready'
Native-Assert ((Native-Data 'detail').state -ceq 'BOOKED' -and (Native-Data 'detail').overdue) 'Actual clock has passed near appointment, still BOOKED without automatic no-show'
Native-Tap 'button[aria-label="标记未到诊"]'
Native-State 'ready'
Confirm-Tap 'button[aria-label="确认预约操作"]'
Native-Assert ((Native-Data 'detail').state -ceq 'NO_SHOW') 'Dentist manually records no-show, no actual completion recorded'
Native-Screen '13-manual-no-show-ended-current-booking.png'
Native-Tap 'button[aria-label="查看关联来诊计划"]'
Native-State 'ready'
Native-Assert ((Native-Data 'detail').currentStepId -ceq $ids.oneSteps[1] -and -not (Native-Data 'detail').bookedAppointment.id) 'No-show releases booking but leaves same personal step current'
Native-Tap 'button[aria-label="预约当前计划步骤"]'
Native-State 'ready'
Native-Change 'picker[data-field="date"]' (([DateTime]::Parse($ids.today)).AddDays(4).ToString('yyyy-MM-dd'))
Native-Change 'picker[data-field="time"]' '11:00'
Confirm-Tap 'button[aria-label="确认预约操作"]'
$six=Native-Data 'detail'
Native-Assert ($six.id -cne $ids.appointmentFour -and $six.stepId -ceq $ids.oneSteps[1] -and $six.durationMinutes -ceq '55') 'Dentist rebooks same uncompleted step with new record and current55minute reference'
Native-Screen '14-rebook-same-uncompleted-step.png'
$ids|Add-Member -NotePropertyName appointmentFive -NotePropertyValue $five.id -Force
$ids|Add-Member -NotePropertyName appointmentSix -NotePropertyValue $six.id -Force
$ids|ConvertTo-Json -Depth 6|Set-Content (Join-Path $PSScriptRoot 'walk-ids.json') -Encoding utf8
'Controlled500 blocked original HTTP; real saved-but-lost recovery is covered by HTTP idempotency plus Page regression, not fabricated as native transmission.'

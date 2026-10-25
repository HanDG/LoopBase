. (Join-Path $PSScriptRoot 'tools.ps1')
$NativeProject=$NativeProjects.owner
$ids=Get-Content (Join-Path $PSScriptRoot 'walk-ids.json') -Raw|ConvertFrom-Json
$extra=[DateTime]::Parse($ids.today).AddDays(4).ToString('yyyy-MM-dd')
Native-Nav '/pages/member/member?scene=clinic-a'
Native-Pick 8
Native-Tap 'button[aria-label="模拟授权手机号并继续"]'
Native-Page 'pages/member-home/member-home'
Native-State 'ready'
Native-Tap 'button[aria-label="预约一次来诊"]'
Native-State 'ready'
Native-Change 'picker[data-field="date"]' $extra
Native-Change 'picker[data-field="time"]' '11:00'
Invoke-Native 'automation_wx_api' @('--action','mock','--method','request','--result-file',(Join-Path $PSScriptRoot '../../wp5-2-evidence/native/write-unavailable.json'))|Out-Null
try{Confirm-Tap 'button[aria-label="确认预约操作"]';Native-Assert ((Native-Data 'unknown') -eq $true) 'Controlled500 retains original booking operation on current visible view'}
finally{Invoke-Native 'automation_wx_api' @('--action','restore','--method','request')|Out-Null}
Native-Screen '10-original-booking-reconcile-visible.png'
Native-Tap 'button[aria-label="核对本次预约操作"]'
Native-State 'ready'
$five=Native-Data 'detail'
Native-Assert ($five.state -ceq 'BOOKED') 'Actual current-page reconcile saves original operation once'
$ids|Add-Member -NotePropertyName five -NotePropertyValue $five.id -Force
$ids|Add-Member -NotePropertyName extra -NotePropertyValue $extra -Force
$ids|ConvertTo-Json|Set-Content (Join-Path $PSScriptRoot 'walk-ids.json') -Encoding utf8
Native-Nav '/pages/index/index?loggedOut=1'
Native-Tap '.sim-item[data-id="sim-dentist61"]'
Native-Page 'pages/workbench/workbench'
Native-State 'ready'
Native-Tap 'button[aria-label="诊所预约"]'
Native-State 'ready'
Native-Tap 'button[aria-label="开放范围设置"]'
Native-State 'ready'
Native-Input 'input[aria-label="停诊日期列表"]' $extra
Confirm-Tap 'button[aria-label="保存开放范围"]'
$affected=@(Native-Data 'affected')
Native-Assert ($affected.Count -eq 1 -and $affected[0].id -ceq $five.id -and $affected[0].state -ceq 'BOOKED') 'Closing date preserves one existingBOOKED visit and flags only it as affected'
Native-Screen '11-closed-date-existing-booking-preserved.png'
Native-Nav ('/pages/appointments/appointments?id='+$ids.four)
Native-State 'ready'
Native-Assert ((Native-Data 'detail').state -ceq 'BOOKED' -and (Native-Data 'detail').overdue) 'Elapsed real appointment time does not automatically mark no-show'
Native-Screen '12-time-passed-still-booked.png'
Native-Tap 'button[aria-label="标记未到诊"]'
Native-State 'ready'
Confirm-Tap 'button[aria-label="确认预约操作"]'
Native-Assert ((Native-Data 'detail').state -ceq 'NO_SHOW' -and -not (Native-Data 'detail').actualDate) 'Dentist manually ends no-show, no actual arrival or automatic replacement'
Native-Screen '13-manual-no-show-terminal.png'
Native-Nav '/pages/member/member?scene=clinic-a'
Native-Pick 6
Native-Tap 'button[aria-label="模拟授权手机号并继续"]'
Native-Page 'pages/member-home/member-home'
Native-State 'ready'
Native-Tap 'button[aria-label="预约一次来诊"]'
Native-State 'ready'
Native-Change 'picker[data-field="date"]' $extra
Native-Change 'picker[data-field="time"]' '11:00'
Confirm-Tap 'button[aria-label="确认预约操作"]'
Native-Assert ((Native-Data 'view') -ceq 'form' -and (Native-Data 'form').date -ceq $extra -and !(Native-Data 'unknown') -and (Native-Data 'errorMessage') -match '未开放') 'Closed-day booking rejected with original input retained; no fake success or new pending'
Native-Screen '14-closed-date-error-preserves-draft.png'
Native-Tap 'button[aria-label="取消预约表单"]'
Native-Nav '/pages/member/member?scene=clinic-a'
Native-Pick 1
Native-Tap 'button[aria-label="模拟授权手机号并继续"]'
Native-Page 'pages/member-home/member-home'
Native-State 'ready'
Native-Nav ('/pages/appointments/appointments?member=1&id='+$ids.three+'&scene=clinic-a')
Native-State 'error'
Native-Assert (-not (Native-Data 'detail').id) 'Different customer receives no appointment DTO for guessed ID'
Native-Screen '15-other-customer-private-denial.png'
Native-Nav '/pages/member/member?scene=clinic-b'
Native-Pick 3
Native-Tap 'button[aria-label="模拟授权手机号并继续"]'
Native-State 'name'
Native-Input 'input[aria-label="本人姓名"]' '李四乙诊所'
Native-Tap 'button[aria-label="保存姓名并继续"]'
Native-Page 'pages/member-home/member-home'
Native-State 'ready'
Native-Nav ('/pages/appointments/appointments?member=1&id='+$ids.three+'&scene=clinic-b')
Native-State 'error'
Native-Assert (-not (Native-Data 'detail').id) 'Same global phone authorized in clinicB cannot read clinicA appointment'
Native-Screen '16-other-clinic-private-denial.png'
'PASS D04 no-show and D05 closure/recovery/privacy; mock500 blocked original transport, not fabricated lost-success. Three profiles now exist due actual clinicB self-registration.'

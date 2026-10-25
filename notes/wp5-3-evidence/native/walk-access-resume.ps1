. (Join-Path $PSScriptRoot 'tools.ps1')
$latestRoute=Get-Content (Join-Path $PSScriptRoot 'session.jsonl')|ForEach-Object{$_|ConvertFrom-Json -Depth 65}|Where-Object{$_.tool -eq 'automation_navigate' -and $_.project -eq $NativeProjects.customer -and ($_.options -join ' ') -match '&id=([0-9]+)'}|Select-Object -Last 1
if(($latestRoute.options -join ' ') -notmatch '&id=([0-9]+)'){throw 'Missing observed notice ID'}
$aid=$Matches[1]
$NativeProject=$NativeProjects.customer
Native-State 'error'
Native-Assert (-not (Native-Data 'detail').id -and -not (Native-Data 'detail').content) 'Wrong customer deep link returns empty DTO (DevTools represents null as empty object)'
Native-Screen '16-other-customer-denied.png'
Native-Nav '/pages/member/member?scene=clinic-b'
Native-Pick 8
Native-Tap 'button[aria-label="模拟授权手机号并继续"]'
Native-State 'name'
Native-Input 'input[aria-label="本人姓名"]' '张三乙诊所'
Native-Tap 'button[aria-label="保存姓名并继续"]'
Native-Page 'pages/member-home/member-home'
Native-State 'ready'
Native-Tap 'button[aria-label="我的通知"]'
Native-State 'ready'
Native-Assert (@(Native-Data 'items').Count -eq 0) 'Same person in clinicB cannot read clinicA history'
Native-Nav ("/pages/notices/notices?member=1&id=$aid&scene=clinic-b")
Native-State 'error'
Native-Assert (-not (Native-Data 'detail').id -and -not (Native-Data 'detail').content) 'Cross-tenant direct notice link denied'
$NativeProject=$NativeProjects.owner
Native-Nav '/pages/index/index?loggedOut=1'
Native-Tap '.sim-item[data-id="sim-dentist53"]'
Native-Page 'pages/workbench/workbench'
Native-State 'ready'
Native-Assert ((Native-Data 'isOwner') -eq $false) 'Dentist workbench does not gain owner notification management'
Native-Nav '/pages/notices/notices?member=0'
Native-State 'expired'
Native-Assert (-not (Native-Data 'detail').id -and @(Native-Data 'items').Count -eq 0) 'Direct dentist notification route fails closed'
Native-Screen '17-dentist-management-denied.png'
Native-Nav '/pages/index/index?loggedOut=1'
Native-Tap '.sim-item[data-id="sim-owner53"]'
Native-Page 'pages/workbench/workbench'
Native-State 'ready'
Native-Nav '/pages/notices/notices?member=0'
Native-State 'ready'
Native-Tap 'button[aria-label="返回通知上一级"]'
Native-Page 'pages/workbench/workbench'
Native-State 'ready'
Native-Assert ((Native-Data 'isOwner') -eq $true) 'OWNER empty-stack back returns workbench, not customer home'
$NativeProject=$NativeProjects.customer
Native-Nav '/pages/member/member?scene=clinic-a'
Native-Pick 10
Native-Tap 'button[aria-label="模拟授权手机号并继续"]'
Native-Page 'pages/member-home/member-home'
Native-State 'ready'
Native-Nav '/pages/notices/notices?member=1&scene=clinic-a'
Native-State 'ready'
Native-Tap 'button[aria-label="返回通知上一级"]'
Native-Page 'pages/member-home/member-home'
Native-State 'ready'
'PASS D05 final-source wrong-person/two-clinic/dentist isolation and both empty-stack returns; combined with walk-access.log owner latest and authorized deep-link return.'

. (Join-Path $PSScriptRoot 'tools.ps1')
$repo='D:/Project/LoopBase'
Copy-Item (Join-Path $PSScriptRoot 'projects.json') (Join-Path $PSScriptRoot 'projects-at-permissions.json')
Copy-Item (Join-Path $PSScriptRoot 'source-manifest.json') (Join-Path $PSScriptRoot 'source-at-permissions.json')
$oldCustomer=$NativeProjects.customer
Invoke-Native 'close_project_window' @()|Out-Null
$NativeProject=Join-Path $env:TEMP ('loopbase-wp32-customer-'+[guid]::NewGuid().ToString('N').Substring(0,8))
New-Item -ItemType Directory $NativeProject|Out-Null
$files=@(Get-ChildItem (Join-Path $repo 'miniapp') -Recurse -File|Where-Object{$_.Extension -in @('.js','.json','.wxml','.wxss') -and $_.Name -ne 'config.js'})
foreach($file in $files){
 $relative=[IO.Path]::GetRelativePath($repo,$file.FullName)
 $target=Join-Path $NativeProject $relative
 New-Item -ItemType Directory -Path (Split-Path $target) -Force|Out-Null
 Copy-Item $file.FullName $target
 Copy-Item $file.FullName (Join-Path $NativeProjects.owner $relative)
}
Copy-Item (Join-Path $oldCustomer 'project.config.json') $NativeProject
Copy-Item (Join-Path $oldCustomer 'miniapp/config.js') (Join-Path $NativeProject 'miniapp/config.js')
$NativeProjects.customer=$NativeProject
$NativeProjects|ConvertTo-Json|Set-Content (Join-Path $PSScriptRoot 'projects.json') -Encoding utf8
$manifest=$files|ForEach-Object{[ordered]@{path=[IO.Path]::GetRelativePath($repo,$_.FullName).Replace('\','/');sha256=(Get-FileHash $_.FullName).Hash}}
$manifest|ConvertTo-Json|Set-Content (Join-Path $PSScriptRoot 'source-manifest.json') -Encoding utf8
Invoke-Native 'open_project_window' @('--window-mode','fullMode')|Out-Null
Native-Page 'pages/index/index'
Native-Nav '/pages/member/member?scene=clinic-a'
Native-Page 'pages/member/member'
Native-Pick 1
Native-Tap 'button[aria-label="重新登录核对"]'
Native-Page 'pages/member-home/member-home'
Native-State 'ready'
Native-Assert ((Native-Data 'me').name -eq '李四' -and (Native-Data 'balance') -ceq '9007199254741053') 'D05 normal new login after backend restart reads exact existing customer balance'
Native-Tap 'button[aria-label="查看 Point 明细"]'
Native-State 'ready'
Native-Tap 'button[aria-label="全部变动"]'
Native-State 'ready'
$items=Native-Data 'items'
Native-Assert ($items.Count -eq 50 -and $items[0].displayTime -match '^\d{4}-\d\d-\d\d \d\d:\d\d$') 'Final source renders minute precision while retaining original API timestamp'
Native-Screen '17-final-source-list.png'
Native-Tap '.entry[data-id="62"]'
Native-State 'ready'
Native-Assert ((Native-Data 'detail').delta -ceq '9007199254740993') 'D05 exact existing entry detail survives restart'
Native-Screen '18-final-source-detail.png'
foreach($role in @('customer','owner')){foreach($entry in $manifest){Native-Assert ((Get-FileHash (Join-Path $NativeProjects.$role $entry.path)).Hash -ceq $entry.sha256) ("Final source hash $role / "+$entry.path)}}
'PASS final current-source native presentation and restarted database readback.'

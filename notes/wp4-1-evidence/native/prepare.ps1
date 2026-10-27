$ErrorActionPreference='Stop'
. (Join-Path $PSScriptRoot '../../wp5-1-evidence/native/native-tools.ps1')
$NativeAudit=Join-Path $PSScriptRoot 'session.jsonl'
$repo='D:/Project/LoopBase'
$old=(Get-Content (Join-Path $PSScriptRoot '../../wp2-2-evidence/native/project-final.json') -Raw|ConvertFrom-Json).project
$ip=((& wsl -d Ubuntu-Hermes -- hostname -I)|Out-String).Trim().Split(' ')[0]
$NativeProject=Join-Path $env:TEMP ('loopbase-wp41-main-'+[guid]::NewGuid().ToString('N').Substring(0,8))
New-Item -ItemType Directory -Path $NativeProject|Out-Null
$files=@(Get-ChildItem (Join-Path $repo 'miniapp') -Recurse -File|Where-Object{$_.Extension -in @('.js','.json','.wxml','.wxss') -and $_.Name -ne 'config.js'})
foreach($file in $files){$relative=[IO.Path]::GetRelativePath($repo,$file.FullName);$target=Join-Path $NativeProject $relative;New-Item -ItemType Directory -Path (Split-Path $target) -Force|Out-Null;Copy-Item -LiteralPath $file.FullName -Destination $target}
Copy-Item -LiteralPath (Join-Path $old 'project.config.json') -Destination $NativeProject
$fixtures=0..9|ForEach-Object{@{label="模拟张三 · 材料$_";loginCode="wp41-login-$_";phoneAuthorizationCode="wp41-phone-$_";reloginCode='dev:openid:sim-member41'}}
$config=@{baseUrl="http://${ip}:18941";fakeIdentity=$true;fakeMemberAuthorization=$true;memberFixtures=$fixtures;simIdentities=@('sim-owner41','sim-dentist41','sim-member41');storage=@{token='loopbase_token';simIdentity='loopbase_sim_identity'}}
[IO.File]::WriteAllText((Join-Path $NativeProject 'miniapp/config.js'),('module.exports = '+($config|ConvertTo-Json -Depth 8)+';'),[Text.UTF8Encoding]::new($false))
@{main=$NativeProject;customer=$NativeProject;owner=$NativeProject;baseUrl="http://${ip}:18941"}|ConvertTo-Json|Set-Content (Join-Path $PSScriptRoot 'projects.json') -Encoding utf8
$files|ForEach-Object{[ordered]@{path=[IO.Path]::GetRelativePath($repo,$_.FullName).Replace('\','/');sha256=(Get-FileHash -LiteralPath $_.FullName).Hash}}|ConvertTo-Json|Set-Content (Join-Path $PSScriptRoot 'source-manifest.json') -Encoding utf8
Invoke-Native 'open_project_window' @('--window-mode','fullMode')|Out-Null
'PASS prepared isolated WP4.1 native project; current repository source copied, local-only config.'

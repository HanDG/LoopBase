$ErrorActionPreference='Stop'
. (Join-Path $PSScriptRoot '../../wp5-1-evidence/native/native-tools.ps1')
$NativeAudit=Join-Path $PSScriptRoot 'session.jsonl'
$repo='D:/Project/LoopBase'
$old=(Get-Content (Join-Path $PSScriptRoot '../../wp2-2-evidence/native/project-final.json') -Raw|ConvertFrom-Json).project
$ip=((& wsl -d Ubuntu-Hermes -- hostname -I)|Out-String).Trim().Split(' ')[0]
$projects=@{}
$files=@(Get-ChildItem (Join-Path $repo 'miniapp') -Recurse -File|Where-Object{$_.Extension -in @('.js','.json','.wxml','.wxss') -and $_.Name -ne 'config.js'})
foreach($role in @('main')){
 $NativeProject=Join-Path $env:TEMP ('loopbase-wp62-'+$role+'-'+[guid]::NewGuid().ToString('N').Substring(0,8))
 New-Item -ItemType Directory -Path $NativeProject|Out-Null
 foreach($file in $files){$relative=[IO.Path]::GetRelativePath($repo,$file.FullName);$target=Join-Path $NativeProject $relative;New-Item -ItemType Directory -Path (Split-Path $target) -Force|Out-Null;Copy-Item -LiteralPath $file.FullName -Destination $target}
 Copy-Item -LiteralPath (Join-Path $old 'project.config.json') -Destination $NativeProject
 $fixtures=0..59|ForEach-Object{$person=if($_%2 -eq 0){'a'}else{'b'};@{label="模拟$person · 材料$_";loginCode="wp62-login-$_";phoneAuthorizationCode="wp62-phone-$_";reloginCode="dev:openid:sim-member62-$person"}}
 $config=@{baseUrl="http://${ip}:18962";fakeIdentity=$true;fakeMemberAuthorization=$true;memberFixtures=$fixtures;simIdentities=@('sim-owner62','sim-dentist62','sim-member62-a');storage=@{token='loopbase_token';simIdentity='loopbase_sim_identity'}}
 [IO.File]::WriteAllText((Join-Path $NativeProject 'miniapp/config.js'),('module.exports = '+($config|ConvertTo-Json -Depth 8)+';'),[Text.UTF8Encoding]::new($false))
 $projects[$role]=$NativeProject
 Invoke-Native 'open_project_window' @('--window-mode','fullMode')|Out-Null
}
$projects.customer=$projects.main
$projects.owner=$projects.main
$projects.baseUrl="http://${ip}:18962"
$projects|ConvertTo-Json|Set-Content (Join-Path $PSScriptRoot 'projects.json') -Encoding utf8
$manifest=$files|ForEach-Object{[ordered]@{path=[IO.Path]::GetRelativePath($repo,$_.FullName).Replace('\','/');sha256=(Get-FileHash -LiteralPath $_.FullName).Hash}}
$manifest|ConvertTo-Json|Set-Content (Join-Path $PSScriptRoot 'source-manifest.json') -Encoding utf8
"Prepared one isolated project for sequential native roles with $($files.Count) current source files each; repository configuration unchanged."

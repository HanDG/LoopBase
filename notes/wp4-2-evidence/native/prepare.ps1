$ErrorActionPreference='Stop'
. (Join-Path $PSScriptRoot '../../wp5-1-evidence/native/native-tools.ps1')
$NativeAudit=Join-Path $PSScriptRoot 'session.jsonl'
$repo='D:/Project/LoopBase'
$old=(Get-Content (Join-Path $PSScriptRoot '../../wp2-2-evidence/native/project-final.json') -Raw|ConvertFrom-Json).project
$ip=((& wsl -d Ubuntu-Hermes -- hostname -I)|Out-String).Trim().Split(' ')[0]
$NativeProject=Join-Path $env:TEMP ('loopbase-wp42-main-'+[guid]::NewGuid().ToString('N').Substring(0,8))
New-Item -ItemType Directory -Path $NativeProject|Out-Null
$files=@(Get-ChildItem (Join-Path $repo 'miniapp') -Recurse -File|Where-Object{$_.Extension -in @('.js','.json','.wxml','.wxss') -and $_.Name -ne 'config.js'})
foreach($file in $files){$relative=[IO.Path]::GetRelativePath($repo,$file.FullName);$target=Join-Path $NativeProject $relative;New-Item -ItemType Directory -Path (Split-Path $target) -Force|Out-Null;Copy-Item -LiteralPath $file.FullName -Destination $target}
Copy-Item -LiteralPath (Join-Path $old 'project.config.json') -Destination $NativeProject
$config=@{baseUrl="http://${ip}:18942";fakeIdentity=$true;fakeMemberAuthorization=$false;simIdentities=@('sim-owner42','sim-dentist42');storage=@{token='loopbase_token';simIdentity='loopbase_sim_identity'}}
[IO.File]::WriteAllText((Join-Path $NativeProject 'miniapp/config.js'),('module.exports = '+($config|ConvertTo-Json -Depth 8)+';'),[Text.UTF8Encoding]::new($false))
@{main=$NativeProject;baseUrl="http://${ip}:18942";syntheticOnly=$true}|ConvertTo-Json|Set-Content (Join-Path $PSScriptRoot 'projects.json') -Encoding utf8
$files|ForEach-Object{[ordered]@{path=[IO.Path]::GetRelativePath($repo,$_.FullName).Replace('\','/');sha256=(Get-FileHash -LiteralPath $_.FullName).Hash}}|ConvertTo-Json|Set-Content (Join-Path $PSScriptRoot 'source-manifest.json') -Encoding utf8
Invoke-Native 'open_project_window' @('--window-mode','fullMode')|Out-Null
'PASS isolated native project copied; no env/real credentials in project.'

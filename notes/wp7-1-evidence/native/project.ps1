$ErrorActionPreference='Stop'
$repo='D:/Project/LoopBase'
$out=$PSScriptRoot
$target=Join-Path $env:TEMP ('loopbase-wp71-'+[Guid]::NewGuid().ToString('N').Substring(0,8))
if(Test-Path -LiteralPath $target){throw 'Owned target already exists'}
New-Item -ItemType Directory -Path $target | Out-Null
Copy-Item -LiteralPath (Join-Path $repo 'miniapp') -Destination (Join-Path $target 'miniapp') -Recurse
$project=Get-Content (Join-Path $repo 'project.config.json') -Raw|ConvertFrom-Json
$project.setting|Add-Member -NotePropertyName urlCheck -NotePropertyValue $false -Force
$project|Add-Member -NotePropertyName projectname -NotePropertyValue 'WP7.1-isolated' -Force
[IO.File]::WriteAllText((Join-Path $target 'project.config.json'),($project|ConvertTo-Json -Depth 30),[Text.UTF8Encoding]::new($false))
[IO.File]::WriteAllText((Join-Path $target 'project.private.config.json'),'{"projectname":"WP7.1-isolated"}',[Text.UTF8Encoding]::new($false))
$ip=((& wsl -d Ubuntu-Hermes -- hostname -I)|Out-String).Trim().Split(' ')[0]
$fixtures=@('a','b','c')|ForEach-Object { @{label=('人工虚构'+$_);loginCode=('wp71-'+$_+'-login');phoneAuthorizationCode=('wp71-'+$_+'-phone');reloginCode=('dev:openid:sim-member71-'+$_)} }
$config=@{baseUrl="http://${ip}:18972";fakeIdentity=$true;fakeMemberAuthorization=$true;simIdentities=@('sim-owner71','sim-dentist71');memberFixtures=@($fixtures);storage=@{token='loopbase_token';simIdentity='loopbase_sim_identity'}}
[IO.File]::WriteAllText((Join-Path $target 'miniapp/config.js'),('module.exports = '+($config|ConvertTo-Json -Depth 12)+';'),[Text.UTF8Encoding]::new($false))
@{main=$target;baseUrl=$config.baseUrl;artificialOnly=$true}|ConvertTo-Json|Set-Content (Join-Path $out 'projects.json') -Encoding utf8
'PASS new isolated native project created; original project untouched'

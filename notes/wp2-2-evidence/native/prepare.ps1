$ErrorActionPreference='Stop'
$repo='D:/Project/LoopBase'
$taskProject=Join-Path $env:TEMP ('loopbase-wp22-native-20261023-'+[guid]::NewGuid().ToString('N').Substring(0,8))
if(Test-Path -LiteralPath $taskProject){throw 'New isolated path already exists'}
New-Item -ItemType Directory -Path $taskProject|Out-Null
Copy-Item -LiteralPath "$repo/miniapp" -Destination "$taskProject/miniapp" -Recurse
$projectConfig=Get-Content "$repo/project.config.json" -Raw|ConvertFrom-Json
$projectConfig.setting|Add-Member -NotePropertyName urlCheck -NotePropertyValue $false -Force
$projectConfig|ConvertTo-Json -Depth 20|Set-Content "$taskProject/project.config.json" -Encoding utf8
$wslAddress=((& wsl -d Ubuntu-Hermes -- hostname -I)|Out-String).Trim().Split(' ',[StringSplitOptions]::RemoveEmptyEntries)[0]
$fixtures=@()
for($i=0;$i -lt 16;$i++){
 $person=if($i -eq 1 -or $i -eq 5){'li'}elseif($i -eq 6){'frontdesk'}else{'zhang'}
 $fixtures+= [ordered]@{label="模拟$person · 材料$($i+1)";loginCode="wp22-native-login-$i";phoneAuthorizationCode="wp22-native-phone-$i";reloginCode="dev:openid:sim-customer-$person"}
}
$config=[ordered]@{baseUrl="http://${wslAddress}:18922";fakeIdentity=$true;simIdentities=@('sim-admin','sim-boss','sim-customer-frontdesk');fakeMemberAuthorization=$true;memberFixtures=$fixtures;storage=@{token='loopbase_token';simIdentity='loopbase_sim_identity'}}
[IO.File]::WriteAllText("$taskProject/miniapp/config.js",'module.exports = '+($config|ConvertTo-Json -Depth 10)+';',[Text.UTF8Encoding]::new($false))
$manifest=@(Get-ChildItem "$repo/miniapp" -Recurse -File|Where-Object{$_.Extension -in '.js','.json','.wxml','.wxss' -and $_.Name -ne 'config.js'}|ForEach-Object{
 $rel=[IO.Path]::GetRelativePath($repo,$_.FullName).Replace('\','/')
 $a=(Get-FileHash -LiteralPath $_.FullName -Algorithm SHA256).Hash
 $b=(Get-FileHash -LiteralPath (Join-Path $taskProject $rel) -Algorithm SHA256).Hash
 if($a -ne $b){throw "Source mismatch: $rel"}
 [ordered]@{path=$rel;sha256=$a}
})
$manifest|ConvertTo-Json -Depth 5|Set-Content (Join-Path $PSScriptRoot 'source-manifest.json') -Encoding utf8
[ordered]@{project=$taskProject;baseUrl=$config.baseUrl;sourceFiles=$manifest.Count;configuration='isolated fake only; repository config unchanged';scene='clinic-a'}|ConvertTo-Json|Set-Content (Join-Path $PSScriptRoot 'project.json') -Encoding utf8
Write-Output "Prepared $taskProject; $($manifest.Count) source files match; isolated fake config only."

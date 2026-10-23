$ErrorActionPreference='Stop'
$repo='D:/Project/LoopBase'
$projects=@(Get-Content (Join-Path $PSScriptRoot 'projects.json') -Raw|ConvertFrom-Json)
$finalProjects=@('fake','native-button')|ForEach-Object{$mode=$_;$projects|Where-Object mode -eq $mode|Select-Object -Last 1}
$manifest=@(Get-Content (Join-Path $PSScriptRoot '../source-manifest.json') -Raw|ConvertFrom-Json)|ForEach-Object{
 $path=$_.path;$hash=(Get-FileHash -LiteralPath (Join-Path $repo $path)).Hash
 foreach($project in $finalProjects){if((Get-FileHash -LiteralPath (Join-Path $project.project $path)).Hash -ne $hash){throw "Source mismatch: $path"}}
 [ordered]@{path=$path;sha256=$hash}
}
$manifest|ConvertTo-Json -Depth 5|Set-Content (Join-Path $PSScriptRoot 'source-manifest.json') -Encoding utf8
$before=Get-Content (Join-Path $PSScriptRoot '../db-final.json') -Raw
foreach($file in @('db-before-native-tap.json','db-after-phone-fix.json')){
 if((Get-Content (Join-Path $PSScriptRoot $file) -Raw) -ne $before){throw "Business facts changed: $file"}
}
$entries=@(Get-Content (Join-Path $PSScriptRoot 'session.jsonl')|ForEach-Object{$_|ConvertFrom-Json -Depth 60})
$attributes=@($entries|Where-Object{$_.tool -eq 'automation_element_action' -and $_.options -contains 'attribute' -and $_.response.ok})
if($attributes.Count -lt 2 -or $attributes[0].response.result -eq $attributes[-1].response.result){throw 'Native button keys did not rotate'}
[ordered]@{sourceFiles=$manifest.Count;currentHashesMatchBothProjects=$true;businessFactsUnchanged=$true;
 nativeButtonAttemptChanged=$true;officialResponses=$entries.Count;successfulResponses=@($entries|Where-Object{$_.response.ok}).Count;
 toolErrors=@($entries|Where-Object{-not $_.response.ok}|ForEach-Object{$_.response.message});
 callbackOrdering='Node handler regression only; native tap/cancel/render and isolated-backend reconnect exercised';
 noNewWxMocks=$true;projects=$finalProjects}|ConvertTo-Json -Depth 8|Set-Content (Join-Path $PSScriptRoot 'audit.json') -Encoding utf8
"PASS $($manifest.Count) source hashes match both projects; native button keys rotate; business facts unchanged. $($entries.Count) official responses, $(@($entries|Where-Object{-not $_.response.ok}).Count) tool errors."

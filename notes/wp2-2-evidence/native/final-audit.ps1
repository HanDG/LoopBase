$ErrorActionPreference='Stop'
$repo='D:/Project/LoopBase'
$manifest=Get-Content (Join-Path $PSScriptRoot 'source-manifest.json') -Raw|ConvertFrom-Json
$project=(Get-Content (Join-Path $PSScriptRoot 'project-final.json') -Raw|ConvertFrom-Json).project
foreach($item in $manifest){
 $source=(Get-FileHash -LiteralPath (Join-Path $repo $item.path) -Algorithm SHA256).Hash
 $copy=(Get-FileHash -LiteralPath (Join-Path $project $item.path) -Algorithm SHA256).Hash
 if($source -ne $item.sha256 -or $source -ne $copy){throw "Current source mismatch: $($item.path)"}
}
$before=Get-Content (Join-Path $PSScriptRoot 'db-before-restart.json') -Raw
$after=Get-Content (Join-Path $PSScriptRoot 'db-after-restart.json') -Raw
$final=Get-Content (Join-Path $PSScriptRoot 'db-final.json') -Raw
if($before -ne $after -or $before -ne $final){throw 'Persistent business facts changed across restart or new entry'}
$entries=@(Get-Content (Join-Path $PSScriptRoot 'session.jsonl')|ForEach-Object{$_|ConvertFrom-Json -Depth 60})
$mockState=@{}
foreach($entry in $entries|Where-Object tool -eq 'automation_wx_api'){
 $options=$entry.options;$method=$options[[array]::IndexOf($options,'--method')+1];$action=$options[[array]::IndexOf($options,'--action')+1]
 if($entry.response.ok){$mockState["$($entry.project)|$method"]=($action -eq 'mock')}
}
if(@($mockState.Values|Where-Object{$_}).Count){throw 'A controlled wx API mock was left active'}
$lastSystem=$entries|Where-Object{$_.tool -eq 'automation_runtime_info' -and $_.options -contains 'systemInfo'}|Select-Object -Last 1
$width=$lastSystem.response.result.systemInfo.result.windowWidth
if($width -ne 390){throw 'Unexpected native viewport width'}
$audit=[ordered]@{at=[datetime]::UtcNow.ToString('o');currentProject=$project;sourceFiles=$manifest.Count;allCurrentSourceHashesMatch=$true;
 businessFactsIdenticalBeforeAfterAndFinal=$true;retainedPoint='12';viewportWidth=$width;scrollWidthResult='null: not used as a no-overflow assertion';
 platformMocksRestored=$true;officialResponses=$entries.Count;successfulResponses=@($entries|Where-Object{$_.response.ok}).Count;
 toolErrors=@($entries|Where-Object{-not $_.response.ok}|ForEach-Object{[ordered]@{tool=$_.tool;message=$_.response.message}});
 intermediateSource='D01-D05 use source-at-d01-d05.json; D06 first run source-at-first-d06.json; final run uses current source-manifest.json'}
$audit|ConvertTo-Json -Depth 8|Set-Content (Join-Path $PSScriptRoot 'final-audit.json') -Encoding utf8
"PASS: $($manifest.Count) current runtime source files match; before/after/final facts identical; all wx API mocks restored; width390. $($entries.Count) tool responses, $($audit.toolErrors.Count) recorded tool errors (not test counts)."

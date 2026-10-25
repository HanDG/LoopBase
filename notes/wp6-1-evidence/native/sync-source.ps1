$ErrorActionPreference='Stop'
$repo='D:/Project/LoopBase'
$projects=Get-Content (Join-Path $PSScriptRoot 'projects.json') -Raw|ConvertFrom-Json
$files=@(Get-ChildItem (Join-Path $repo 'miniapp') -Recurse -File|Where-Object{$_.Extension -in @('.js','.json','.wxml','.wxss') -and $_.Name -ne 'config.js'})
foreach($project in @($projects.owner,$projects.customer)){foreach($file in $files){$relative=[IO.Path]::GetRelativePath($repo,$file.FullName);$target=Join-Path $project $relative;Copy-Item -LiteralPath $file.FullName -Destination $target;if((Get-FileHash $file.FullName).Hash -cne (Get-FileHash $target).Hash){throw "Mismatch: $relative"}}}
$manifest=$files|ForEach-Object{[ordered]@{path=[IO.Path]::GetRelativePath($repo,$_.FullName).Replace('\','/');sha256=(Get-FileHash -LiteralPath $_.FullName).Hash}}
$manifest|ConvertTo-Json|Set-Content (Join-Path $PSScriptRoot 'source-manifest.json') -Encoding utf8
"PASS $($files.Count) current repository files and $($files.Count*2) isolated copies match final manifest; fake config preserved."

$ErrorActionPreference='Stop'
$repo='D:/Project/LoopBase'
$out=Split-Path -Parent $PSCommandPath
$project=(Get-Content (Join-Path $out 'projects.json') -Raw|ConvertFrom-Json).main
$item=Get-Item -LiteralPath $project
if(!$item.PSIsContainer -or $item.Name -notlike 'loopbase-wp42-main-*' -or ($item.Attributes -band [IO.FileAttributes]::ReparsePoint)){throw 'Not the owned native project directory'}
$base=[IO.Path]::GetFullPath($project)+[IO.Path]::DirectorySeparatorChar
$manifest=@()
foreach($file in Get-ChildItem (Join-Path $repo 'miniapp') -Recurse -File){
 if($file.Extension -notin @('.js','.json','.wxml','.wxss') -or $file.Name -eq 'config.js'){continue}
 $relative=[IO.Path]::GetRelativePath($repo,$file.FullName)
 $target=[IO.Path]::GetFullPath((Join-Path $project $relative))
 if(!$target.StartsWith($base,[StringComparison]::OrdinalIgnoreCase)){throw 'Copy destination escaped owned project'}
 Copy-Item -LiteralPath $file.FullName -Destination $target
 $manifest+=@{path=$relative.Replace('\','/');sha256=(Get-FileHash -LiteralPath $file.FullName).Hash}
}
$manifest|ConvertTo-Json|Set-Content (Join-Path $out 'current-source-manifest.json') -Encoding utf8
'PASS owned source copy synchronized by filesystem only; no GUI input or native rendering acceptance.'

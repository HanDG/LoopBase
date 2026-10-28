. (Join-Path $PSScriptRoot '../../wp4-1-evidence/native/tools.ps1')
$NativeEvidence=$PSScriptRoot
$NativeAudit=Join-Path $PSScriptRoot 'session.jsonl'
$NativeProjects=Get-Content (Join-Path $PSScriptRoot 'projects.json') -Raw|ConvertFrom-Json
$NativeProject=$NativeProjects.main

. (Join-Path $PSScriptRoot '../../wp6-1-evidence/native/tools.ps1')
$NativeEvidence=$PSScriptRoot
$NativeAudit=Join-Path $NativeEvidence 'session.jsonl'
$NativeProjects=Get-Content (Join-Path $NativeEvidence 'projects.json') -Raw|ConvertFrom-Json
$NativeProject=$NativeProjects.main

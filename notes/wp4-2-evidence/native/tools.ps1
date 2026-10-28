. (Join-Path $PSScriptRoot '../../wp4-1-evidence/native/tools.ps1')
$NativeEvidence=$PSScriptRoot
$NativeAudit=Join-Path $PSScriptRoot 'session.jsonl'
$NativeProjects=Get-Content (Join-Path $PSScriptRoot 'projects.json') -Raw|ConvertFrom-Json
$NativeProject=$NativeProjects.main
function Native-AiData([string]$Field){
 if($Field -notmatch '^[A-Za-z_][A-Za-z0-9_]*(\.[A-Za-z_][A-Za-z0-9_]*)*$'){throw 'Read path is not a field path'}
 $r=Invoke-Native 'automation_evaluate' @('--fn-source',("function(){var p=getCurrentPages();var c=p.length&&p[p.length-1].selectComponent('#aiSummary');return c?c.data."+$Field+":null;}"))
 return $r.result.result
}

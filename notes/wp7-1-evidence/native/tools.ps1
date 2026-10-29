. (Join-Path $PSScriptRoot '../../wp4-1-evidence/native/tools.ps1')
$NativeEvidence=$PSScriptRoot
$NativeAudit=Join-Path $PSScriptRoot 'session.jsonl'
$NativeProjects=Get-Content (Join-Path $PSScriptRoot 'projects.json') -Raw|ConvertFrom-Json
$NativeProject=$NativeProjects.main
function Native-Tap([string]$Selector){Invoke-Native 'automation_element_action' @('--action','tap','--selector',$Selector.Replace('"',"'"))|Out-Null}
function Native-Input([string]$Selector,[string]$Value){Invoke-Native 'automation_element_action' @('--action','input','--selector',$Selector.Replace('"',"'"),'--value',$Value)|Out-Null}

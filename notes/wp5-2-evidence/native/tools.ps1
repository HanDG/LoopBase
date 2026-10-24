. (Join-Path $PSScriptRoot '../../wp3-2-evidence/native/tools.ps1')
$NativeEvidence=$PSScriptRoot
$NativeAudit=Join-Path $NativeEvidence 'session.jsonl'
$NativeProjects=Get-Content (Join-Path $NativeEvidence 'projects.json') -Raw|ConvertFrom-Json
$NativeProject=$NativeProjects.customer
function Confirm-Tap([string]$selector){
 Invoke-Native 'automation_wx_api' @('--action','mock','--method','showModal','--result-file',(Join-Path $PSScriptRoot 'modal-confirm.json'))|Out-Null
 try{Native-Tap $selector}finally{Invoke-Native 'automation_wx_api' @('--action','restore','--method','showModal')|Out-Null}
 Native-State 'ready'
}

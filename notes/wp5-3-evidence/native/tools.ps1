. (Join-Path $PSScriptRoot '../../wp3-2-evidence/native/tools.ps1')
$NativeEvidence=$PSScriptRoot
$NativeAudit=Join-Path $NativeEvidence 'session.jsonl'
$NativeProjects=Get-Content (Join-Path $NativeEvidence 'projects.json') -Raw|ConvertFrom-Json
$NativeProject=$NativeProjects.customer
function Native-Nav([string]$Route){Invoke-Native 'automation_navigate' @('--action','reLaunch','--url',('"'+$Route+'"'))|Out-Null}
function Confirm-Tap([string]$selector){
 Invoke-Native 'automation_wx_api' @('--action','mock','--method','showModal','--result-file',(Join-Path $PSScriptRoot '../../wp5-2-evidence/native/modal-confirm.json'))|Out-Null
 try{Native-Tap $selector}finally{Invoke-Native 'automation_wx_api' @('--action','restore','--method','showModal')|Out-Null}
 Native-State 'ready'
}

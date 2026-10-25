. (Join-Path $PSScriptRoot '../../wp3-2-evidence/native/tools.ps1')
$NativeEvidence=$PSScriptRoot
$NativeAudit=Join-Path $NativeEvidence 'session.jsonl'
$NativeProjects=Get-Content (Join-Path $NativeEvidence 'projects.json') -Raw|ConvertFrom-Json
$NativeProject=$NativeProjects.customer
function Native-Nav([string]$Route){Invoke-Native 'automation_navigate' @('--action','reLaunch','--url',('"'+$Route+'"'))|Out-Null}
function Native-Change([string]$Selector,$Value){
 $file=Join-Path $NativeEvidence 'control-value.json';[IO.File]::WriteAllText($file,(@{value=$Value}|ConvertTo-Json -Compress),[Text.UTF8Encoding]::new($false))
 Invoke-Native 'automation_element_action' @('--action','trigger','--selector',$Selector.Replace('"',"'"),'--type','change','--detail-file',$file)|Out-Null
}
function Confirm-Tap([string]$Selector){
 Invoke-Native 'automation_wx_api' @('--action','mock','--method','showModal','--result-file',(Join-Path $PSScriptRoot '../../wp5-2-evidence/native/modal-confirm.json'))|Out-Null
 try{Native-Tap $Selector}finally{Invoke-Native 'automation_wx_api' @('--action','restore','--method','showModal')|Out-Null}
 Native-State 'ready'
}

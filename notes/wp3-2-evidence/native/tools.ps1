$ErrorActionPreference='Stop'
. (Join-Path $PSScriptRoot '../../wp5-1-evidence/native/native-tools.ps1')
$NativeEvidence=$PSScriptRoot
$NativeAudit=Join-Path $NativeEvidence 'session.jsonl'
$NativeProjects=Get-Content (Join-Path $NativeEvidence 'projects.json') -Raw|ConvertFrom-Json
$NativeProject=$NativeProjects.customer
function Native-Screen([string]$Name){Invoke-Native 'simulator_screenshot' @('--path',(Join-Path $NativeEvidence $Name),'--optimize','false')|Out-Null}
function Native-State([string]$Expected){
 for($index=0;$index -lt 8;$index++){
  $state=(Invoke-Native 'automation_page_action' @('--action','getData','--data-path','state','--wait','1')).data
  $busy=Native-Data 'busy'
  if($state -eq $Expected -and ($busy -isnot [bool] -or -not $busy)){return}
 }
 throw "Expected $Expected, got $state / $(Native-Data 'errorMessage')"
}
function Native-Page([string]$Route){
 for($index=0;$index -lt 8;$index++){
  try{$runtime=Invoke-Native 'automation_runtime_info' @('--action','currentPage');if($runtime.currentPage.path -eq $Route){return}}
  catch{if($_ -notmatch 'rawPath'){throw}}
 }
 throw "Not on $Route"
}
function Native-Nav([string]$Route){Invoke-Native 'automation_navigate' @('--action','reLaunch','--url',$Route)|Out-Null}
function Native-Pick([int]$Index){
 $file=Join-Path $NativeEvidence 'picker-value.json';[IO.File]::WriteAllText($file,(@{value="$Index"}|ConvertTo-Json -Compress),[Text.UTF8Encoding]::new($false))
 Invoke-Native 'automation_element_action' @('--action','trigger','--selector','picker[aria-label="模拟授权身份"]','--type','change','--detail-file',$file)|Out-Null
}

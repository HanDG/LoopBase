$ErrorActionPreference='Stop'
. (Join-Path $PSScriptRoot '../../wp5-1-evidence/native/native-tools.ps1')
$NativeEvidence=$PSScriptRoot
$NativeProject=(Get-Content (Join-Path $NativeEvidence 'project.json') -Raw|ConvertFrom-Json).project
$NativeAudit=Join-Path $NativeEvidence 'session.jsonl'
function Native-Screen([string]$Name) {Invoke-Native 'simulator_screenshot' @('--path',(Join-Path $NativeEvidence $Name),'--optimize','false')|Out-Null}
function Native-State([string]$Expected) {
 for($i=0;$i -lt 8;$i++){
  $state=(Invoke-Native 'automation_page_action' @('--action','getData','--data-path','state','--wait','1')).data
  $busy=Native-Data 'busy'
  if($state -eq $Expected -and ($busy -isnot [bool] -or -not $busy)){return}
 }
 throw "Expected $Expected; got $state / $(Native-Data 'errorMessage')"
}
function Native-Pick([int]$Index) {
 $detail=Join-Path $NativeEvidence 'picker-value.json'
 [IO.File]::WriteAllText($detail,(@{value="$Index"}|ConvertTo-Json -Compress),[Text.UTF8Encoding]::new($false))
 Invoke-Native 'automation_element_action' @('--action','trigger','--selector','picker[aria-label="模拟授权身份"]','--type','change','--detail-file',$detail)|Out-Null
}

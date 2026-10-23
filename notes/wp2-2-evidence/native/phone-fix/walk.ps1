param([switch]$Resume,[string]$OnlyMode='')
$ErrorActionPreference='Stop'
. (Join-Path $PSScriptRoot '../../../wp5-1-evidence/native/native-tools.ps1')
$NativeAudit=Join-Path $PSScriptRoot 'session.jsonl'
function Native-Screen([string]$Name){Invoke-Native 'simulator_screenshot' @('--path',(Join-Path $PSScriptRoot $Name),'--optimize','false')|Out-Null}
$taskRepo='D:/Project/LoopBase'
$taskOriginal=(Get-Content (Join-Path $PSScriptRoot '../project-final.json') -Raw|ConvertFrom-Json).project
$taskProjects=@()
$taskExisting=if($Resume){@(Get-Content (Join-Path $PSScriptRoot 'projects.json') -Raw|ConvertFrom-Json)}else{@()}
$taskProjects=@($taskExisting)
foreach($taskMode in @('fake','native-button')) {
 if($OnlyMode -and $OnlyMode -ne $taskMode){continue}
 $taskExistingProject=$taskExisting|Where-Object mode -eq $taskMode|Select-Object -First 1
 if($taskExistingProject){$NativeProject=$taskExistingProject.project}else{
 $NativeProject=Join-Path $env:TEMP ('loopbase-wp22-phone-fix-'+$taskMode+'-'+[guid]::NewGuid().ToString('N').Substring(0,8))
 New-Item -ItemType Directory -Path $NativeProject|Out-Null
 Copy-Item -LiteralPath (Join-Path $taskOriginal 'miniapp') -Destination $NativeProject -Recurse
 Copy-Item -LiteralPath (Join-Path $taskOriginal 'project.config.json') -Destination $NativeProject
 foreach($taskFile in @('member.js','member.wxml')) {Copy-Item -LiteralPath (Join-Path $taskRepo "miniapp/pages/member/$taskFile") -Destination (Join-Path $NativeProject "miniapp/pages/member/$taskFile")}
 if($taskMode -eq 'native-button') {
  $taskConfig=Join-Path $NativeProject 'miniapp/config.js'
  $taskText=[IO.File]::ReadAllText($taskConfig).Replace('"fakeMemberAuthorization": true','"fakeMemberAuthorization": false')
  [IO.File]::WriteAllText($taskConfig,$taskText,[Text.UTF8Encoding]::new($false))
 }
 }
 $taskProjects+=@{mode=$taskMode;project=$NativeProject}
 $taskProjects|ConvertTo-Json -Depth 5|Set-Content (Join-Path $PSScriptRoot 'projects.json') -Encoding utf8
 if(-not $taskExistingProject){Invoke-Native 'open_project_window' @('--window-mode','fullMode')|Out-Null}
 Invoke-Native 'compile_wxml' @('--file-path','pages/member/member.wxml')|Out-Null
 for($taskWarm=0;$taskWarm -lt 3;$taskWarm++){
  try {Native-WaitPage 'pages/index/index';break}catch{if($_ -notmatch 'rawPath' -or $taskWarm -eq 2){throw}}
 }
 Invoke-Native 'automation_navigate' @('--action','reLaunch','--url','/pages/member/member?scene=clinic-a')|Out-Null
 Native-WaitPage 'pages/member/member'
 if($taskMode -eq 'fake') {
  Native-Tap 'button[aria-label="重新登录核对"]'
  Native-Ready
  Native-Assert ((Native-Data 'me').name -eq '张三') 'Current fixed source reconnects through real isolated backend to own profile'
  Native-Screen '18-fixed-member-ready.png'
 } else {
  $taskBefore=Native-Data 'phoneAttempt'
  $taskAttribute=Invoke-Native 'automation_element_action' @('--action','attribute','--selector','button[open-type="getPhoneNumber"]','--name','data-phone-attempt')
  Native-Assert (-not [string]::IsNullOrEmpty($taskBefore)) 'Native authorization button has a nonempty rendered attempt'
  Native-Tap 'button[aria-label="取消并返回"]'
  $taskAfter=Native-Data 'phoneAttempt'
  Native-Assert ($taskBefore -ne $taskAfter) 'Actual cancel replaces the native authorization button attempt without changing scene'
  Invoke-Native 'automation_element_action' @('--action','attribute','--selector','button[open-type="getPhoneNumber"]','--name','data-phone-attempt')|Out-Null
  Native-Screen '19-fixed-native-button.png'
 }
}
'PASS fixed-source native compile/render, backend own read, actual cancel and new native-button attempt. Late callback ordering is covered by Node, not claimed as real WeChat authorization.'

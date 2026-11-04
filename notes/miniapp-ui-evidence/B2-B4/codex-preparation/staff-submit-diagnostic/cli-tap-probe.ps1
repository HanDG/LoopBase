$ErrorActionPreference='Stop'
$taskCli='C:/Program Files (x86)/Tencent/微信web开发者工具/wechatide.cmd'
$taskProject='C:/Users/HanDianGuang/AppData/Local/Temp/loopbase-b234-final-59bp9h5l'
$records=@()
foreach($argsList in @(
 @('automation_page_action','--action','getData','--data-path','pendingInvitations'),
 @('automation_element_action','--action','input','--selector','#staff-phone','--value','123'),
 @('automation_element_action','--action','tap','--selector','form.staff__form button'),
 @('automation_page_action','--action','getData','--data-path','phone'),
 @('automation_page_action','--action','getData','--data-path','errorMessage')
)) {
 $raw=(& $taskCli -c Codex $argsList[0] --project $taskProject $argsList[1..($argsList.Length-1)] | Out-String)
 $start=$raw.IndexOf('{'); if($start -lt 0){throw 'Missing CLI JSON'}
 $result=$raw.Substring($start) | ConvertFrom-Json
 $records+=@{command=$argsList;response=$result}
 if(-not $result.ok -or -not $result.result.success){throw $raw}
}
$records | ConvertTo-Json -Depth 25 | Set-Content -LiteralPath (Join-Path $env:TEMP 'loopbase-staff-submit-probe.json') -Encoding UTF8
$observed=$records[-1].response.result.data
Write-Output ('Observed errorMessage: '+$observed)
if($observed -ne '请输入正确的手机号'){Write-Output 'FAIL: actual button click did not produce required validation feedback'; exit 1}
Write-Output 'PASS: actual button triggered the form validation'

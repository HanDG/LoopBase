. (Join-Path $PSScriptRoot 'tools.ps1')
Invoke-Native 'simulator_open_page' @('--page','pages/index/index')|Out-Null
Native-Page 'pages/index/index'
Native-Tap '.sim-item[data-id="sim-owner62"]'
Native-Page 'pages/workbench/workbench'
Native-State 'ready'
Native-Tap 'button[aria-label="公共来诊模板"]'
Native-Page 'pages/visit-plans/visit-plans'
Native-State 'ready'
Native-Assert (@(Native-Data 'items').Count -eq 0) 'No seeded medical templates'
Native-Tap 'button[aria-label="新建来诊安排"]'
Native-State 'ready'
Native-Input 'input[aria-label="安排名称"]' '连续来诊参考'
Native-Input 'input[aria-label="步骤名称"][data-index="0"]' '第1次来诊'
Native-Input 'input[aria-label="步骤预计分钟"][data-index="0"]' '45'
foreach($i in 1..3){
 Native-Tap 'button[aria-label="增加来诊步骤"]'
 Native-Input ('input[aria-label="步骤名称"][data-index="'+$i+'"]') ('第'+($i+1)+'次来诊')
 Native-Input ('input[aria-label="步骤间隔天数"][data-index="'+$i+'"]') (@('0','7','14','3')[$i])
 Native-Input ('input[aria-label="步骤预计分钟"][data-index="'+$i+'"]') (@('45','30','20','15')[$i])
}
Confirm-Tap 'button[aria-label="保存来诊安排"]'
$template=Native-Data 'detail'
Native-Assert ($template.id -ceq '1' -and $template.steps.Count -eq 4 -and $template.version -ceq '1') 'Owner actual form creates four neutral reference steps, not clinical defaults'
Native-Screen '01-owner-template-four-steps.png'
$template|ConvertTo-Json -Depth 12|Set-Content (Join-Path $PSScriptRoot 'template-first.json') -Encoding utf8

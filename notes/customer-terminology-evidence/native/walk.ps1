$ErrorActionPreference='Stop'
$evidence=$PSScriptRoot
$repo=(Resolve-Path (Join-Path $PSScriptRoot '../../..')).Path
. (Join-Path $repo 'notes/wp5-1-evidence/native/native-tools.ps1')
$NativeProject=(Get-Content (Join-Path $evidence 'project.json') -Raw|ConvertFrom-Json).project
$NativeAudit=Join-Path $evidence 'session.jsonl'
function Native-Screen([string]$Name) {
    Invoke-Native 'simulator_screenshot' @('--path',(Join-Path $evidence $Name),'--optimize','false')|Out-Null
}
function Rendered([string]$Selector) {
    return (Invoke-Native 'automation_element_action' @('--action','text','--selector',$Selector)|ConvertTo-Json -Depth 5 -Compress)
}
function Back-Workbench {
    for($step=0;$step -lt 12;$step++) {
        $page=(Invoke-Native 'automation_runtime_info' @('--action','currentPage')).currentPage.path
        if($page -eq 'pages/workbench/workbench'){Native-Ready;return}
        if($page -eq 'pages/points/points'){Native-Tap 'button[aria-label="返回"]'}
        elseif($page -eq 'pages/patients/patients'){Native-Tap '.page-heading .back'}
        else{throw "Unexpected return page: $page"}
        Native-Ready
    }
    throw 'Return route did not reach workbench'
}
function Login-As([string]$Identity,[string]$Role) {
    Native-Tap "view.sim-item[data-id='$Identity']"
    Native-WaitPage 'pages/workbench/workbench'
    Native-Ready
    Native-Assert ((Native-Data 'roleType') -eq $Role) "Normal login reaches $Role"
}
function Logout {
    Back-Workbench
    Native-Tap 'button[aria-label="我的账号"]'
    Native-Ready
    Native-Tap 'button[aria-label="退出登录"]'
    Native-WaitPage 'pages/index/index'
    Native-Assert ((Native-Data 'state') -eq 'signed-out') 'Normal logout completes'
}

$initialPage=(Invoke-Native 'automation_runtime_info' @('--action','currentPage')).currentPage.path
if($initialPage -eq 'pages/index/index'){Login-As 'sim-boss' 'OWNER'}
else{Back-Workbench;Native-Assert ((Native-Data 'roleType') -eq 'OWNER') 'Normal owner session is ready'}
$workbenchText=Rendered '.workbench-page'
Native-Assert ($workbenchText -match '客户资料与推荐登记' -and $workbenchText -match '登记客户' -and $workbenchText -match '查找客户' -and $workbenchText -notmatch '患者') 'Owner workbench renders customer terminology'
Native-Screen '01-owner-workbench.png'
Native-Tap 'button[aria-label="登记客户"]'
Native-Ready
Native-Assert ((Rendered '.patients-page') -match '登记客户') 'Registration heading uses customer terminology'
Native-Tap '.card > button.primary'
Native-Assert ((Native-Data 'errorMessage') -match '姓名及正确的手机号') 'Empty registration rejects without saving'
Native-Input 'input[aria-label="姓名"]' '称呼验收占位'
Native-Input 'input[aria-label="手机号"]' '12'
Native-Tap '.card > button.primary'
Native-Assert ((Native-Data 'form').phone -eq '12' -and (Native-Data 'errorMessage') -match '正确的手机号') 'Invalid phone rejects and preserves input'
Native-Screen '02-registration-validation.png'
Native-Input 'input[aria-label="手机号"]' '13900009609'
Native-Tap '.card > button.primary'
Native-Ready
Native-Assert ((Native-Data 'existingId') -eq 9 -and (Native-Data 'errorMessage') -match '已有资料') 'Duplicate phone offers existing customer without overwriting name'
Native-Screen '03-duplicate-customer.png'
Native-Tap '.error.card button'
Native-Ready
Native-Assert ((Native-Data 'patient').id -eq 9 -and (Native-Data 'patient').name -eq '李四（调整验收）') 'Existing customer opens with original name'
Back-Workbench
Native-Tap 'button[aria-label="登记客户"]'
Native-Ready
Native-Input 'input[aria-label="姓名"]' '取消登记测试'
Native-Input 'input[aria-label="手机号"]' '13900009791'
Native-Tap '.page-heading .back'
Native-Ready
Native-Assert ((Native-Data 'view') -eq 'list') 'Top return cancels the unsaved registration and opens customer list'
Native-Assert ((Rendered '.patients-page') -match '查找客户') 'Search heading uses customer terminology'
Native-Screen '04-customer-search.png'
Native-Input 'input[aria-label="客户姓名或手机号"]' '13900009791'
Native-Tap '.card > button.primary'
Native-Ready
Native-Assert (((Native-Data 'patients').Count) -eq 0) 'Cancelled registration leaves no customer record'
Back-Workbench
Native-Find '13900009609'
Native-Assert ((Rendered '.patients-page') -notmatch '患者') 'Customer detail uses current labels'
Native-Tap 'button[aria-label="查看带来的奖励"]'
Native-Ready
Native-Assert ((Rendered '.points-page') -match '由这位客户带来的奖励') 'Source account uses customer wording'
Native-Tap 'button[aria-label="新增本次奖励"]'
Native-Ready
Native-Assert ((Rendered '.points-page') -match '来源客户') 'Reward form names the source customer'
Native-Input 'input[aria-label="直接推荐奖励 Point"]' '10.5'
Native-Tap 'button[aria-label="保存 Point"]'
Native-Assert ((Native-Data 'errorMessage') -match '整数') 'Decimal reward remains invalid'
Native-Screen '05-reward-form-validation.png'
Native-Tap 'button[aria-label="取消 Point 表单"]'
Native-Ready
Native-Assert (((Native-Data 'items').Count) -eq 1) 'Cancelling reward preserves one original reward'
Native-Tap 'button.record'
Native-Ready
$sourceReward=(Native-Data 'detail').id
Native-Assert ((Rendered '.points-page') -match '来源客户' -and (Rendered '.points-page') -notmatch '来源患者') 'Reward detail shows source customer'
Native-Screen '06-reward-source.png'
Native-Tap 'button[aria-label="查看这笔原奖与调整"]'
Native-Ready
$entry=Native-Data 'detail'
Native-Assert ($entry.id -eq 8 -and $entry.patientId -eq 8 -and (Native-Data 'patient').id -eq 8) 'Exact original reward opens in recipient context'
Native-Assert ($entry.adjustments.Count -eq 1 -and $entry.adjustments[0].delta -eq '-5') 'Original reward preserves its linked adjustment'
Native-Assert ((Rendered '.points-page') -match '来源客户') 'Original entry also uses source customer wording'
Native-Screen '07-original-and-adjustment.png'
Native-Tap 'button[aria-label="关联原奖扣减"]'
Native-Ready
Native-Assert ((Native-Data 'balance') -eq '55' -and (Native-Data 'originalEntryId') -eq 8) 'Adjustment reads unchanged balance and original reference'
Native-Input 'input[aria-label="调整 Point 数量"]' '3'
Native-Input 'textarea[aria-label="调整原因"]' '称呼核对，仅取消不保存'
Native-Tap 'button[aria-label="取消 Point 表单"]'
Native-Ready
Native-Assert ((Native-Data 'detail').id -eq 8) 'Adjustment cancellation returns to original reward'
Native-Tap 'button[aria-label="返回"]'
Native-Ready
Native-Assert ((Native-Data 'patient').id -eq 9 -and (Native-Data 'detail').id -eq $sourceReward) 'Return restores the same source customer reward'
Back-Workbench
Logout
Login-As 'sim-frontdesk' 'FRONTDESK'
Native-Assert ((Rendered '.workbench-page') -match '登记客户' -and (Rendered '.workbench-page') -notmatch '患者') 'Dentist workbench uses customer terminology'
Native-Find '13900009608'
Native-Tap 'button[aria-label="客户 Point"]'
for($step=0;$step -lt 6;$step++) {
    $state=(Invoke-Native 'automation_page_action' @('--action','getData','--data-path','state','--wait','1')).data
    if($state -eq 'error'){break}
}
Native-Assert ($state -eq 'error' -and (Native-Data 'errorMessage') -match '未开放') 'Dentist Point access remains denied by owner setting'
Native-Assert (-not (Native-Data 'canWrite') -and ((Native-Data 'items').Count) -eq 0) 'Denied view has no Point records or write capability'
Native-Screen '08-dentist-denied.png'
Logout
Login-As 'sim-boss' 'OWNER'
Native-Screen '09-final-owner-workbench.png'
Write-Output 'PASS: customer terminology native walkthrough completed; only validation and cancellation, no Point writes or permission changes.'

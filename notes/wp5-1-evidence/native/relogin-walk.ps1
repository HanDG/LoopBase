. $PSScriptRoot/native-tools.ps1
function Return-ToWorkbench {
    for ($backIndex=0; $backIndex -lt 10; $backIndex++) {
        $page=(Invoke-Native 'automation_runtime_info' @('--action','currentPage')).currentPage.path
        if ($page -eq 'pages/workbench/workbench') { Native-Ready; return }
        if ($page -eq 'pages/points/points') { Native-Tap 'button[aria-label="返回"]' }
        elseif ($page -eq 'pages/patients/patients') { Native-Tap '.page-heading .back' }
        else { throw "Unexpected page $page" }
    }
    throw 'Could not return to workbench'
}
function Relogin([string]$Identity,[string]$Role) {
    Return-ToWorkbench
    Native-Tap 'button[aria-label="我的账号"]'
    Native-Ready
    Native-Tap 'button[aria-label="退出登录"]'
    Native-WaitPage 'pages/index/index'
    Native-Assert ((Native-Data 'state') -eq 'signed-out') 'Post-restart normal logout completed'
    Native-Tap "view.sim-item[data-id='$Identity']"
    Native-WaitPage 'pages/workbench/workbench'
    Native-Ready
    Native-Assert ((Native-Data 'roleType') -eq $Role) "Post-restart new $Role login completed"
}
Relogin 'sim-boss' 'OWNER'
Native-Find '13900009606'
Native-Tap 'button[aria-label="客户 Point"]'
Native-Ready
Native-Assert ((Native-Data 'balance') -eq '1' -and ((Native-Data 'items').Count) -eq 1) 'New owner session reads exactly the one D04 reward after service restart'
Native-Screen '25-post-restart-owner.png'
Relogin 'sim-frontdesk' 'FRONTDESK'
Native-Find '13900009608'
Native-Assert ((Native-Data 'patient').phone -eq '13900009608') 'New dentist session still reads patient after restart'
Native-Tap 'button[aria-label="客户 Point"]'
for ($denyIndex=0; $denyIndex -lt 6; $denyIndex++) {
    $denyState=(Invoke-Native 'automation_page_action' @('--action','getData','--data-path','state','--wait','1')).data
    if ($denyState -eq 'error') { break }
}
Native-Assert ($denyState -eq 'error' -and ((Native-Data 'items').Count) -eq 0 -and -not (Native-Data 'canWrite')) 'New dentist session remains denied and has no Point cache after restart'
Native-Screen '26-post-restart-dentist.png'
Relogin 'sim-boss' 'OWNER'
Native-Screen '27-final-owner-workbench.png'

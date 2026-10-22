. $PSScriptRoot/native-tools.ps1

function Back-ToWorkbench {
    for ($backIndex=0; $backIndex -lt 12; $backIndex++) {
        $page=(Invoke-Native 'automation_runtime_info' @('--action','currentPage')).currentPage.path
        if ($page -eq 'pages/workbench/workbench') { Native-Ready; return }
        if ($page -eq 'pages/points/points') { Native-Tap 'button[aria-label="返回"]' }
        elseif ($page -eq 'pages/patients/patients') { Native-Tap '.page-heading .back' }
        else { throw "Unexpected page $page" }
    }
    throw 'Could not return to workbench'
}
function Switch-Role([string]$Identity,[string]$ExpectedRole) {
    Back-ToWorkbench
    Native-Tap 'button[aria-label="我的账号"]'
    Native-Ready
    Native-Tap 'button[aria-label="退出登录"]'
    Native-WaitPage 'pages/index/index'
    Native-Assert ((Native-Data 'state') -eq 'signed-out') 'Normal UI logout finished'
    Native-Tap "view.sim-item[data-id='$Identity']"
    Native-WaitPage 'pages/workbench/workbench'
    Native-Ready
    Native-Assert ((Native-Data 'roleType') -eq $ExpectedRole) "Normal UI login reaches $ExpectedRole workbench"
}
function Open-DentistPoint([bool]$Allowed,[string]$Screenshot) {
    Native-Find '13900009608'
    Native-Tap 'button[aria-label="客户 Point"]'
    if ($Allowed) {
        Native-Ready
        Native-Assert ((Native-Data 'balance') -eq '55') 'Dentist sees current balance 55 after owner allows read'
        Native-Assert (-not (Native-Data 'canWrite')) 'Dentist remains read only'
        Native-Assert (((Native-Data 'items').Count) -eq 3) 'Dentist can read exactly three entries'
    } else {
        for ($denyIndex=0; $denyIndex -lt 6; $denyIndex++) {
            $denyState=(Invoke-Native 'automation_page_action' @('--action','getData','--data-path','state','--wait','1')).data
            if ($denyState -eq 'error') { break }
        }
        Native-Assert ($denyState -eq 'error') 'Dentist Point read denied'
        Native-Assert ((Native-Data 'errorMessage') -match '未开放') 'Denied view explains owner permission'
        Native-Assert (-not (Native-Data 'canWrite')) 'Denied view cannot write'
        Native-Assert (((Native-Data 'items').Count) -eq 0) 'Denied view has no cached entries'
    }
    Native-Screen $Screenshot
}
function Save-Permission([bool]$Allowed,[int]$HistoryCount) {
    Native-Tap 'button[aria-label="Point 查看权限"]'
    Native-Ready
    $detailFile=Join-Path $PSScriptRoot $(if ($Allowed) {'switch-true.json'} else {'switch-false.json'})
    Invoke-Native 'automation_element_action' @('--action','trigger','--selector',"switch[aria-label='允许牙医查看 Point']",'--type','change','--detail-file',$detailFile) | Out-Null
    Native-Assert ((Native-Data 'settingDraft') -eq $Allowed) 'Permission switch model matches selected value'
    Native-Tap 'button[aria-label="保存查看权限"]'
    Native-Ready
    Native-Assert (((Native-Data 'items').Count) -eq $HistoryCount) 'Permission audit history is appended once'
    Native-Screen $(if ($Allowed) {'14-owner-permission-on.png'} else {'16-owner-permission-off.png'})
}

Switch-Role 'sim-frontdesk' 'FRONTDESK'
Open-DentistPoint $false '13-dentist-default-denied.png'
Switch-Role 'sim-boss' 'OWNER'
Save-Permission $true 1
Switch-Role 'sim-frontdesk' 'FRONTDESK'
Open-DentistPoint $true '15-dentist-read-only.png'
Switch-Role 'sim-boss' 'OWNER'
Save-Permission $false 2
Switch-Role 'sim-frontdesk' 'FRONTDESK'
Open-DentistPoint $false '17-dentist-closed-denied.png'
Back-ToWorkbench
Native-Find '13900009608'
Native-Assert ((Native-Data 'patient').phone -eq '13900009608') 'Dentist patient detail remains available after Point permission closes'
Switch-Role 'sim-boss' 'OWNER'

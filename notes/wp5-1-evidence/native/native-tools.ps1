$ErrorActionPreference = 'Stop'
$NativeCli = 'C:/Program Files (x86)/Tencent/微信web开发者工具/wechatide.cmd'
$NativeProject = 'C:/Users/HanDianGuang/AppData/Local/Temp/loopbase-wp51-20261022-090d9be8'
$NativeAudit = Join-Path $PSScriptRoot 'session.jsonl'

function Invoke-Native([string]$Tool, [string[]]$Options) {
    $raw = (& $NativeCli -c Codex $Tool --project $NativeProject @Options | Out-String)
    $jsonStart = $raw.IndexOf('{')
    if ($jsonStart -lt 0) { throw "No structured result for $Tool" }
    $response = $raw.Substring($jsonStart) | ConvertFrom-Json -Depth 60
    # Only fake-project UI facts are queried; never read token storage or login user details.
    $entry = [ordered]@{ at = [DateTime]::UtcNow.ToString('o'); project = $NativeProject; tool = $Tool; options = $Options; response = $response }
    [System.IO.File]::AppendAllText($NativeAudit, ($entry | ConvertTo-Json -Depth 65 -Compress) + "`n", [System.Text.UTF8Encoding]::new($false))
    if (-not $response.ok) { throw "$Tool failed: $($response.message)" }
    return $response.result
}

function Native-Data([string]$Field) {
    return (Invoke-Native 'automation_page_action' @('--action','getData','--data-path',$Field)).data
}
function Native-Tap([string]$Selector) {
    $Selector = $Selector.Replace('"', "'")
    Invoke-Native 'automation_element_action' @('--action','tap','--selector',$Selector,'--wait-for-selector',$Selector) | Out-Null
}
function Native-Input([string]$Selector, [string]$Value) {
    $Selector = $Selector.Replace('"', "'")
    if ($Value -eq '') {
        Invoke-Native 'automation_element_action' @('--action','trigger','--selector',$Selector,'--type','input','--detail-file',(Join-Path $PSScriptRoot 'clear-input.json'),'--wait-for-selector',$Selector) | Out-Null
        return
    }
    Invoke-Native 'automation_element_action' @('--action','input','--selector',$Selector,'--value',$Value,'--wait-for-selector',$Selector) | Out-Null
}
function Native-Assert([bool]$Condition, [string]$Message) {
    if (-not $Condition) { throw $Message }
    "PASS: $Message"
}
function Native-WaitPage([string]$Route) {
    for ($pollIndex = 0; $pollIndex -lt 8; $pollIndex++) {
        $runtime = Invoke-Native 'automation_runtime_info' @('--action','currentPage')
        if ($runtime.currentPage.path -eq $Route) { return }
    }
    throw "Page did not reach $Route"
}

function Native-Ready {
    for ($readyIndex=0; $readyIndex -lt 8; $readyIndex++) {
        $readyState=(Invoke-Native 'automation_page_action' @('--action','getData','--data-path','state','--wait','1')).data
        $readyBusy=Native-Data 'busy'
        if ($readyState -eq 'ready' -and ($readyBusy -isnot [bool] -or -not $readyBusy)) { return }
        if ($readyState -eq 'error') { throw "UI error: $(Native-Data 'errorMessage')" }
    }
    throw 'Page did not become ready'
}
function Native-Screen([string]$Name) {
    Invoke-Native 'simulator_screenshot' @('--path',(Join-Path $PSScriptRoot $Name),'--optimize','false') | Out-Null
}
function Native-Find([string]$Phone) {
    Native-Tap 'button[aria-label="查找客户"]'
    Native-Input 'input[aria-label="客户姓名或手机号"]' $Phone
    Native-Tap '.card > button.primary'
    Native-Ready
    $found=Native-Data 'patients'
    Native-Assert ($found.Count -eq 1 -and $found[0].phone -eq $Phone) "Found exactly one patient $Phone"
    Native-Tap '.patient-row'
    Native-Ready
}

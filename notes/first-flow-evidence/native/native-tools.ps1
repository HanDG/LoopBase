$ErrorActionPreference = 'Stop'
$NativeCli = 'C:/Program Files (x86)/Tencent/微信web开发者工具/wechatide.cmd'
$NativeProject = 'C:/Users/HanDianGuang/AppData/Local/Temp/loopbase-first-flow-8914eb51'
$NativeAudit = Join-Path $PSScriptRoot 'session.jsonl'

function Invoke-Native([string]$Tool, [string[]]$Options) {
    $raw = (& $NativeCli -c Codex $Tool --project $NativeProject @Options | Out-String)
    $jsonStart = $raw.IndexOf('{')
    if ($jsonStart -lt 0) { throw "No structured result for $Tool" }
    $response = $raw.Substring($jsonStart) | ConvertFrom-Json -Depth 60
    # Only fake-project UI facts are queried; never read token storage or login user details.
    $entry = [ordered]@{ at = [DateTime]::UtcNow.ToString('o'); tool = $Tool; options = $Options; response = $response }
    [System.IO.File]::AppendAllText($NativeAudit, ($entry | ConvertTo-Json -Depth 65 -Compress) + "`n", [System.Text.UTF8Encoding]::new($false))
    if (-not $response.ok) { throw "$Tool failed: $($response.message)" }
    return $response.result
}

function Native-Data([string]$Field) {
    return (Invoke-Native 'automation_page_action' @('--action','getData','--data-path',$Field)).data
}
function Native-Tap([string]$Selector) {
    Invoke-Native 'automation_element_action' @('--action','tap','--selector',$Selector,'--wait-for-selector',$Selector) | Out-Null
}
function Native-Input([string]$Selector, [string]$Value) {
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

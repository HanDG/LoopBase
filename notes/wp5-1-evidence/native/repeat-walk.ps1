. $PSScriptRoot/native-tools.ps1
function Dedicated-Sql([string]$File) {
    & wsl -d Ubuntu-Hermes -- bash -lc "cd /mnt/d/Project/LoopBase && docker exec -i loopbase-pg psql -U loopbase -d loopbase_wp51_20261022 -v ON_ERROR_STOP=1 < notes/wp5-1-evidence/native/$File"
    if ($LASTEXITCODE -ne 0) { throw "Dedicated fixture SQL failed: $File" }
}
Native-Find '13900009607'
Native-Tap 'button[aria-label="查看带来的奖励"]'
Native-Ready
Native-Assert (((Native-Data 'items').Count) -eq 0) 'D04 starts with no reward for its independent consumer'
Native-Tap 'button[aria-label="新增本次奖励"]'
Native-Ready
Native-Input 'input[aria-label="直接推荐奖励 Point"]' '1'
Invoke-Native 'automation_viewport_action' @('--action','pageScrollTo','--scroll-top','2000') | Out-Null
Native-Screen '18-form-bottom.png'
try {
    Dedicated-Sql 'repeat-delay.sql'
    Native-Tap 'button[aria-label="保存 Point"]'
    Native-Assert ((Native-Data 'busy') -eq $true) 'D04 first reward write is demonstrably in flight'
    Native-Tap 'button[aria-label="保存 Point"]'
    Native-Ready
    $saved=Native-Data 'result'
    Native-Assert ($saved.entries.Count -eq 1 -and $saved.entries[0].delta -eq '1' -and $saved.entries[0].balanceAfter -eq '1') 'D04 repeated tap produces one 1-Point result'
    Native-Screen '19-repeat-result.png'
} finally {
    Dedicated-Sql 'repeat-cleanup.sql'
}
Native-Tap 'button[aria-label="返回"]'
Native-Ready
Native-Assert (((Native-Data 'items').Count) -eq 1) 'D04 source history contains exactly one reward'
Native-Screen '20-repeat-source-history.png'

. (Join-Path $PSScriptRoot 'tools.ps1')
$NativeProject=$NativeProjects.owner
Native-Nav '/pages/index/index?loggedOut=1'
Native-Tap '.sim-item[data-id="sim-owner53"]'
Native-Page 'pages/workbench/workbench'
Native-State 'ready'
Native-Tap 'button[aria-label="通知情况"]'
Native-State 'ready'
$rows=@(Native-Data 'items')
Native-Assert ($rows.Count -eq 1) 'Revoked member creates exactly one blocked followup after explicit fixture +1'
$id=$rows[0].id
Native-Tap ('.notice-row[data-id="'+$id+'"]')
Native-State 'ready'
$d=Native-Data 'detail'
Native-Assert ($d.state -ceq 'BLOCKED' -and @($d.attempts).Count -eq 0 -and $d.content.balance -ceq '54') 'Stopped MEMBER is blocked before any provider attempt; original saved balance54 remains'
Native-Screen '24-role-revoked-blocked-zero-attempt.png'
Native-Tap 'button[data-action="retry"]'
Confirm-Tap 'button[aria-label="确认通知操作"]'
Native-Tap 'button[aria-label="刷新通知"]'
Native-State 'ready'
$d=Native-Data 'detail'
Native-Assert ($d.state -ceq 'BLOCKED' -and @($d.attempts).Count -eq 0) 'Explicit retry while revoked rechecks role and remains blocked, zero attempt'
& wsl -d Ubuntu-Hermes -- python3 /mnt/d/Project/LoopBase/notes/wp5-3-evidence/native/role-fix-fixture.py restore
if($LASTEXITCODE -ne 0){throw 'Restore fixture failed'}
Native-Tap 'button[aria-label="刷新通知"]'
Native-State 'ready'
Native-Assert ((Native-Data 'detail').state -ceq 'BLOCKED') 'RESTORE alone does not automatically resend'
Native-Tap 'button[data-action="retry"]'
Confirm-Tap 'button[aria-label="确认通知操作"]'
Native-Tap 'button[aria-label="刷新通知"]'
Native-State 'ready'
$d=Native-Data 'detail'
Native-Assert ($d.state -ceq 'ACCEPTED' -and @($d.attempts).Count -eq 1 -and $d.content.balance -ceq '54') 'Restored MEMBER explicit retry makes exactly one simulated attempt, frozen balance54'
Native-Screen '25-role-restored-explicit-retry.png'
'PASS final role fix native walk; fixture is explicit +1 after previous snapshots, no original snapshot overwritten.'

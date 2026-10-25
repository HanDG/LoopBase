. (Join-Path $PSScriptRoot 'tools.ps1')
$NativeProject=$NativeProjects.customer
Native-Nav '/pages/member/member?scene=clinic-a'
Native-Pick 16
Native-Tap 'button[aria-label="模拟授权手机号并继续"]'
Native-Page 'pages/member-home/member-home'
Native-State 'ready'
Native-Assert ((Native-Data 'balance') -ceq '53' -and (Native-Data 'activeRequest').pending -ceq '60') 'Same DB restart and fresh member session preserve A balance53 and original pending60'
Native-Tap 'button[aria-label="我的通知"]'
Native-State 'ready'
Native-Assert (@(Native-Data 'items').Count -eq 9) 'Same immutable9 customer notifications after restart'
$old=@((Native-Data 'items')|Where-Object{$_.noticeType -eq 'REWARD'})[0]
Native-Tap ('.notice-row[data-id="'+$old.id+'"]')
Native-State 'ready'
Native-Assert ((Native-Data 'detail').content.balance -ceq '100') 'Old reward body retains original100 despite current53'
Native-Screen '22-restarted-old-historical-body.png'
$NativeProject=$NativeProjects.owner
Native-Nav '/pages/index/index?loggedOut=1'
Native-Tap '.sim-item[data-id="sim-owner53"]'
Native-Page 'pages/workbench/workbench'
Native-State 'ready'
Native-Assert ((Native-Data 'exchangeCount') -ceq '1') 'Restart preserved one actual request, notices did not multiply tasks'
Native-Tap 'button[aria-label="通知情况"]'
Native-State 'ready'
Native-Assert (@(Native-Data 'items').Count -eq 0) 'Three contact actions persisted; no new unhandled notification created by restart'
Native-Tap 'button[data-filter="ALL"]'
Native-State 'ready'
Native-Assert (@(Native-Data 'items').Count -eq 50 -and (Native-Data 'hasMore')) 'Owner complete notification history still paginates after restart'
Native-Screen '23-restarted-owner-history.png'
'PASS D06 same database/current jar restart, new login, historical bodies/contact outcomes/balances and request count persist; snapshot verifier follows.'

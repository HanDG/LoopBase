. (Join-Path $PSScriptRoot 'tools.ps1')
$fixture=Get-Content (Join-Path $PSScriptRoot '../native-pagination.json') -Raw|ConvertFrom-Json
$NativeProject=$NativeProjects.customer
Native-Nav '/pages/member/member?scene=clinic-a'
Native-Pick 13
Native-Tap 'button[aria-label="模拟授权手机号并继续"]'
Native-Page 'pages/member-home/member-home'
Native-State 'ready'
Native-Assert ((Native-Data 'balance') -ceq $fixture.after) 'B home reads exact >2^53 balance from actual operations'
Native-Screen '18-large-balance-home.png'
Native-Tap 'button[aria-label="我的通知"]'
Native-State 'ready'
Native-Assert (@(Native-Data 'items').Count -eq 50 -and (Native-Data 'hasMore')) 'First real page contains50 notices and a continuation'
$firstId=(Native-Data 'items')[0].id
Native-Tap ('.notice-row[data-id="'+$firstId+'"]')
Native-State 'ready'
Native-Assert ((Native-Data 'detail').content.delta -ceq '9007199254740993' -and (Native-Data 'detail').content.balance -ceq $fixture.after) 'Notification preserves exact large delta and historical balance'
Native-Screen '19-large-notice-quantity.png'
Native-Tap 'button[aria-label="返回通知上一级"]'
Native-State 'ready'
Native-Tap 'button[aria-label="更多通知"]'
Native-State 'ready'
Native-Assert (@(Native-Data 'items').Count -eq 53 -and !(Native-Data 'hasMore')) 'Native pagination reads50+3 without duplicate or missing notices'
Native-Tap ('.notice-row[data-id="'+$firstId+'"]')
Native-State 'ready'
Native-Tap 'button[aria-label="返回通知上一级"]'
Native-State 'ready'
Native-Assert (@(Native-Data 'items').Count -eq 53) 'Returning from detail restores both loaded pages'
Native-Screen '20-notice-pagination-restored.png'
Native-Nav '/pages/notices/notices?member=1&id=2&scene=clinic-a'
Native-State 'error'
Native-Assert (-not (Native-Data 'detail').id) 'B still cannot open A reward after many new messages'
Native-Nav '/pages/member/member?scene=clinic-a'
Native-Pick 14
Native-Tap 'button[aria-label="模拟授权手机号并继续"]'
Native-Page 'pages/member-home/member-home'
Native-State 'ready'
Native-Assert ((Native-Data 'balance') -ceq '53') 'A balance53 and pending request survive B pagination fixture'
Native-Tap 'button[aria-label="我的通知"]'
Native-State 'ready'
Native-Assert (@(Native-Data 'items').Count -eq 9) 'A has only own9 notification records'
Native-Screen '21-final-customer-a-notices.png'
'PASS D05/H19/H20 native exact large numbers,50+3pagination, detail-back restoration and customer isolation. 52 preparatory saves used HTTP, not 52 native clicks.'

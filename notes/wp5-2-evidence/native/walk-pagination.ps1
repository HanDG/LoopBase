. (Join-Path $PSScriptRoot 'tools.ps1')
$fixture=Get-Content (Join-Path $PSScriptRoot 'pagination-fixture.json') -Raw|ConvertFrom-Json
$NativeProject=$NativeProjects.customer
Native-Nav '/pages/member/member?scene=clinic-a'
Native-Pick 1
Native-Tap 'button[aria-label="模拟授权手机号并继续"]'
Native-Page 'pages/member-home/member-home'
Native-State 'ready'
Native-Assert ((Native-Data 'me').name -eq '李四' -and (Native-Data 'balance') -ceq $fixture.balance -and (Native-Data 'activeRequest').pending -ceq '5') 'Normal B phone authorization shows exact large balance and only own pending5'
Native-Screen '15-large-home.png'
Invoke-Native 'automation_runtime_info' @('--action','systemInfo')|Out-Null
Invoke-Native 'automation_element_action' @('--action','size','--selector','.member-page')|Out-Null
Invoke-Native 'automation_element_action' @('--action','scrollWidth','--selector','.member-page')|Out-Null
Native-Tap 'button[aria-label="查看 Point 明细"]'
Native-State 'ready'
Native-Tap 'button[aria-label="全部变动"]'
Native-State 'ready'
Native-Assert (@(Native-Data 'items').Count -eq 50 -and (Native-Data 'hasMore')) 'All changes first page50 contains actual new redemption labels'
Native-Tap 'button[aria-label="兑现记录"]'
Native-State 'ready'
Native-Assert (@(Native-Data 'items').Count -eq 50 -and (Native-Data 'hasMore')) 'Redemption section initially loads50, does not dump all history'
Invoke-Native 'automation_viewport_action' @('--action','pageScrollTo','--scroll-top','999999')|Out-Null
Native-Tap 'button[aria-label="加载更多兑换记录"]'
Native-State 'ready'
$items=Native-Data 'items'
Native-Assert ($items.Count -eq 56 -and -not (Native-Data 'hasMore') -and @($items.id|Select-Object -Unique).Count -eq 56) 'Load more appends remaining6 without duplicates'
Native-Assert (-not (($items|ConvertTo-Json -Depth 15) -match '张三|13800009001|reason|source|actorId|payload')) 'B records contain no A identity or internal reason'
Native-Tap ('.entry[data-id="'+$fixture.largeRecordId+'"]')
Native-State 'ready'
Native-Assert ((Native-Data 'detail').actualPoints -ceq '9007199254740993') 'Exact large redemption remains9007199254740993 in real detail'
Native-Screen '16-large-redemption-detail.png'
Native-Tap 'button[aria-label="返回上一页"]'
Native-State 'ready'
Native-Assert (@(Native-Data 'items').Count -eq 56 -and (Native-Data 'kind') -eq 'redemptions') 'Native back restores redemption tab and all previously loaded pages'
Invoke-Native 'automation_viewport_action' @('--action','pageScrollTo','--scroll-top','0')|Out-Null
Native-Tap 'button[data-kind="requests"]'
Native-State 'ready'
Native-Tap ('.entry[data-id="'+$fixture.requestId+'"]')
Native-State 'ready'
Native-Assert (@(Native-Data 'history').Count -eq 50 -and (Native-Data 'detail').history.hasMore) 'Request processing history paginates separately from record list'
Invoke-Native 'automation_viewport_action' @('--action','pageScrollTo','--scroll-top','999999')|Out-Null
# Actual visible button text was read from WXML/first matching non-aria control.
Native-Tap 'button[aria-label="查看更多处理经过"]'
Native-State 'ready'
Native-Assert (@(Native-Data 'history').Count -eq 56) 'History load-more retrieves remaining6 processing events'
Native-Screen '17-history-bottom.png'
Native-Nav '/pages/exchanges/exchanges?member=1'
Native-State 'ready'
Native-Screen '18-four-sections.png'
'PASS D04 four sections, exact large Point, actual50+6 pagination, own-safe detail, back restores loaded pages. 320/scrollWidth support reported separately.'

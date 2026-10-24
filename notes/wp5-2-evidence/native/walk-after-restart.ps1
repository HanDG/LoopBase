. (Join-Path $PSScriptRoot 'tools.ps1')
$NativeProject=$NativeProjects.customer
Native-Nav '/pages/member/member?scene=clinic-a'
Native-Pick 1
Native-Tap 'button[aria-label="重新登录核对"]'
Native-Page 'pages/member-home/member-home'
Native-State 'ready'
Native-Assert ((Native-Data 'balance') -ceq '9007199254741038' -and (Native-Data 'activeRequest').pending -ceq '5') 'Restart with new B session preserves exact balance/request'
Native-Screen '22-final-large-home.png'
Native-Tap 'button[aria-label="兑换申请"]'
Native-State 'ready'
Native-Assert ((Native-Data 'detail').redeemed -ceq '55' -and @(Native-Data 'history').Count -eq 50) 'New session reads persisted request and real history after restart'
Native-Screen '20-restarted-request-history.png'
$NativeProject=$NativeProjects.owner
Native-Nav '/pages/index/index?loggedOut=1'
Native-Tap '.sim-item[data-id="sim-owner52"]'
Native-Page 'pages/workbench/workbench'
Native-State 'ready'
Native-Assert ((Native-Data 'exchangeCount') -ceq '2') 'New owner session reads same two current pending applications'
Native-Nav '/pages/exchanges/exchanges?redemptionId=3'
Native-State 'ready'
Native-Assert ((Native-Data 'detail').actualPoints -ceq '20' -and (Native-Data 'detail').originalPoints -ceq '50' -and (Native-Data 'detail').request.state -eq 'ENDED' -and (Native-Data 'balance') -ceq '40') 'Restart retains original50, corrected20, ended request and A balance40'
Native-Screen '21-restarted-correction-history.png'
'PASS D06 new legitimate sessions re-read exact persisted business facts; full-row snapshot compared separately.'

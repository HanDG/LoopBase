param([switch]$ResumeAfterCancel,[switch]$ResumeAfterCorrection)
. (Join-Path $PSScriptRoot 'tools.ps1')
if(-not $ResumeAfterCancel -and -not $ResumeAfterCorrection){
$NativeProject=$NativeProjects.customer
Native-Nav '/pages/member-home/member-home?scene=clinic-a'
Native-State 'ready'
Native-Tap 'button[aria-label="兑换申请"]'
Native-State 'ready'
Confirm-Tap 'button[aria-label="取消未兑现部分"]'
Native-Assert ((Native-Data 'detail').state -eq 'ENDED') 'A cancels remainder after actual30, preserving history'
Native-Nav '/pages/notices/notices?member=1&scene=clinic-a'
Native-State 'ready'
$items=Native-Data 'items'
Native-Assert ($items[0].noticeType -eq 'CANCEL' -and $items[0].content.pending -ceq '0' -and $items[0].content.balance -ceq '70') 'Cancellation message does not pretend to refund Point'
Native-Tap ('.notice-row[data-id="'+$items[0].id+'"]')
Native-State 'ready'
Native-Screen '05-cancelled-remainder-notice.png'
}
$NativeProject=$NativeProjects.owner
if(-not $ResumeAfterCorrection){
Native-Nav '/pages/exchanges/exchanges?redemptionId=1'
Native-State 'ready'
Native-Tap 'button[aria-label="更正兑现数量"]'
Native-Input 'input[aria-label="本次兑换 Point"]' '20'
Native-Input 'textarea[aria-label="兑现更正原因"]' '内部王五消费888元，不得进入客户通知'
Confirm-Tap 'button[aria-label="保存兑换操作"]'
Native-Assert ((Native-Data 'balance') -ceq '80' -and (Native-Data 'detail').request.state -eq 'ENDED') 'Correction30to20 adds10 without reopening ended request'
}
Native-Nav '/pages/exchanges/exchanges?patientId=1&action=redeem'
Native-State 'ready'
Native-Input 'input[aria-label="本次兑换 Point"]' '10'
Confirm-Tap 'button[aria-label="保存兑换操作"]'
Native-Assert ((Native-Data 'balance') -ceq '70' -and $null -eq (Native-Data 'detail').request) 'Unlinked actual10 creates no application'
$NativeProject=$NativeProjects.customer
Native-Nav '/pages/notices/notices?member=1&scene=clinic-a'
Native-State 'ready'
$items=Native-Data 'items'
Native-Assert ($items[0].noticeType -eq 'REDEEM' -and !$items[0].content.requestId -and $items[0].content.balance -ceq '70') 'Unlinked redemption produces own balance notice'
$correction=@($items|Where-Object{$_.noticeType -eq 'REDEEM_CORRECT'})[0]
Native-Assert ($correction.content.delta -ceq '10' -and $correction.content.requestState -eq 'ENDED') 'Correction is a net change, not a new reward'
Native-Tap ('.notice-row[data-id="'+$correction.id+'"]')
Native-State 'ready'
Native-Screen '06-correction-net-delta.png'
Native-Nav '/pages/member-home/member-home?scene=clinic-a'
Native-State 'ready'
Native-Tap 'button[aria-label="兑换申请"]'
Native-State 'ready'
Native-Input 'input[aria-label="本次兑换 Point"]' '60'
Confirm-Tap 'button[aria-label="保存兑换操作"]'
Native-Assert ((Native-Data 'detail').id -ceq '2') 'New request has its own identity'
$NativeProject=$NativeProjects.owner
Native-Nav '/pages/exchanges/exchanges?redemptionId=1'
Native-State 'ready'
Native-Tap 'button[aria-label="更正兑现数量"]'
Native-Input 'input[aria-label="本次兑换 Point"]' '40'
Native-Input 'textarea[aria-label="兑现更正原因"]' '核对原实际数，旧申请不重开'
Confirm-Tap 'button[aria-label="保存兑换操作"]'
Native-Assert ((Native-Data 'balance') -ceq '50' -and (Native-Data 'detail').request.id -ceq '1' -and (Native-Data 'detail').request.state -eq 'ENDED') 'Old correction cannot reopen request1 or alter request2 quantity'
$NativeProject=$NativeProjects.customer
Native-Nav '/pages/notices/notices?member=1&scene=clinic-a'
Native-State 'ready'
$latest=(Native-Data 'items')[0]
Native-Assert ($latest.content.delta -ceq '-20' -and $latest.content.requestId -ceq '1' -and $latest.content.activeRequestId -ceq '2' -and $latest.content.activePending -ceq '60' -and $latest.content.insufficient) 'Notice clearly separates old ended request1 from insufficient current request2'
Native-Tap ('.notice-row[data-id="'+$latest.id+'"]')
Native-State 'ready'
Native-Screen '07-old-correction-current-insufficient.png'
'PASS D03 native cancellation, unlinked redemption, net correction, old history and independent new request.'

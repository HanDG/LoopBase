. (Join-Path $PSScriptRoot 'tools.ps1')
$NativeProject=$NativeProjects.owner
Native-Assert ((Native-Data 'view') -eq 'redemption' -and (Native-Data 'detail').actualPoints -ceq '30' -and (Native-Data 'detail').request.id -ceq '4') 'Resume only after already saved open correction, do not replay earlier writes'
$text=Invoke-Native 'automation_element_action' @('--action','text','--selector','button')
Native-Assert (($text|ConvertTo-Json -Compress) -match '查看对应申请') 'First actual button is the observed request link'
Native-Tap 'button'
Native-State 'ready'
Confirm-Tap 'button[aria-label="取消未兑现部分"]'
Native-Assert ((Native-Data 'detail').endedByRole -eq 'OWNER' -and (Native-Data 'detail').redeemed -ceq '30') 'Owner communicated cancellation ends only remainder and preserves actual30'
Native-Screen '07-owner-ended-history.png'
'PASS D02/D03 resumed final navigation/cancellation; previous saved writes not replayed.'

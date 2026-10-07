param(
    [string]$Project = 'D:\Project\LoopBase',
    [string]$Selector = 'input',
    [string]$CapturedMetrics
)
$ErrorActionPreference = 'Stop'

if ($CapturedMetrics) {
    $metrics = Get-Content -LiteralPath $CapturedMetrics -Raw | ConvertFrom-Json
} else {
    $cli = 'C:/Program Files (x86)/Tencent/微信web开发者工具/wechatide.cmd'
    function Read-Element($action, $name) {
        $arguments = @('-c', 'Codex', 'automation_element_action', '--project', $Project,
            '--selector', $Selector, '--action', $action)
        if ($name) { $arguments += @('--name', $name) }
        $raw = (& $cli @arguments) -join "`n"
        $start = $raw.IndexOf('{')
        if ($start -lt 0) { throw 'No structured DevTools response' }
        $response = $raw.Substring($start) | ConvertFrom-Json
        if (!$response.ok) { throw $response.message }
        return $response.result
    }
    $size = Read-Element 'size' ''
    if (!$size.success) { throw 'Cannot read input dimensions' }
    $metrics = [pscustomobject]@{
        selector = $Selector
        height = $size.height
        paddingTop = [double]((Read-Element 'style' 'padding-top') -replace 'px$', '')
        paddingBottom = [double]((Read-Element 'style' 'padding-bottom') -replace 'px$', '')
        fontSize = [double]((Read-Element 'style' 'font-size') -replace 'px$', '')
        lineHeight = Read-Element 'style' 'line-height'
    }
}

# A box smaller than its text line necessarily clips; this checks rendered geometry,
# not a particular CSS height value. Borders only reduce the available space further.
$availableUpperBound = $metrics.height - $metrics.paddingTop - $metrics.paddingBottom
# ponytail: normal line-height uses a conservative 1.4em estimate; measure native
# text line boxes if custom fonts or unusual line metrics are introduced.
$textLine = if ($metrics.lineHeight -eq 'normal') {
    1.4 * $metrics.fontSize
} else {
    [double]($metrics.lineHeight -replace 'px$', '')
}
if ($metrics.fontSize -le 0 -or $availableUpperBound -lt $textLine) {
    throw "INPUT_CLIPS: selector=$($metrics.selector), box=$($metrics.height), padding=$($metrics.paddingTop)/$($metrics.paddingBottom), textLine=$textLine, availableMax=$availableUpperBound"
}
"INPUT_VISIBLE_HEIGHT_PASS: selector=$($metrics.selector), box=$($metrics.height), padding=$($metrics.paddingTop)/$($metrics.paddingBottom), textLine=$textLine, availableMax=$availableUpperBound"

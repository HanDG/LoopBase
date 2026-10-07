param([Parameter(Mandatory)][datetime]$StartedUtc)
$ErrorActionPreference = 'Stop'
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$classRoot = Join-Path $repoRoot 'backend/target/test-classes'
$reportRoot = Join-Path $repoRoot 'backend/target/surefire-reports'
$javap = 'D:/Software/Development/JDK/jdk-17.0.2/bin/javap.exe'
$expected = 0

foreach ($classFile in Get-ChildItem $classRoot -Recurse -File -Filter '*IT.class') {
    if ($classFile.Name.Contains('$')) { continue }
    $className = $classFile.FullName.Substring($classRoot.Length + 1).Replace('\', '.') -replace '\.class$', ''
    $classDescription = & $javap -classpath $classRoot $className
    if ($LASTEXITCODE -ne 0) { throw "Cannot inspect class: $className" }
    $declaration = ($classDescription | Select-Object -First 2) -join ' '
    if ($declaration -match '\b(abstract|interface)\b') { continue }
    $expected++
    $report = Get-Item -LiteralPath (Join-Path $reportRoot "TEST-$className.xml")
    if ($report.LastWriteTimeUtc -lt $StartedUtc.ToUniversalTime()) { throw "Stale report: $className" }
    $suite = ([xml](Get-Content $report.FullName -Raw)).testsuite
    if ([int]$suite.tests -le 0 -or [int]$suite.skipped -ge [int]$suite.tests) {
        throw "Missing executed tests: $className"
    }
    if ([int]$suite.failures -ne 0 -or [int]$suite.errors -ne 0) { throw "Failed tests: $className" }
    "${className}: tests=$($suite.tests), skipped=$($suite.skipped)"
}
if ($expected -eq 0) { throw 'No concrete integration classes found' }

$total = 0
$skipped = 0
foreach ($report in Get-ChildItem $reportRoot -File -Filter 'TEST-*.xml') {
    if ($report.LastWriteTimeUtc -lt $StartedUtc.ToUniversalTime()) { throw "Stale report: $($report.Name)" }
    $suite = ([xml](Get-Content $report.FullName -Raw)).testsuite
    if ([int]$suite.failures -ne 0 -or [int]$suite.errors -ne 0) { throw "Failed report: $($report.Name)" }
    $total += [int]$suite.tests
    $skipped += [int]$suite.skipped
}
if ($total -le 0) { throw 'No tests executed' }
"WINDOWS_PG_GATE_PASS: concrete_IT=$expected, tests=$total, skipped=$skipped"

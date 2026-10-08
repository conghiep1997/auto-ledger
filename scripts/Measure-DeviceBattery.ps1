param(
    [string]$Serial,
    [ValidateRange(10,43200)][int]$DurationSeconds = 60,
    [ValidateSet('idle','capture','review','export','custom')][string]$Scenario = 'idle',
    [string]$OutputDirectory = 'app/build/reports/device-battery',
    [string]$Adb = "$env:LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe"
)
$ErrorActionPreference = 'Stop'
if (-not (Test-Path -LiteralPath $Adb)) { throw 'ADB not found. Provide -Adb.' }
$arguments = @()
if ($Serial) { $arguments = @('-s',$Serial) }
$deviceState = & $Adb @arguments get-state
if ($LASTEXITCODE -ne 0 -or $deviceState -ne 'device') { throw 'Select one online device with -Serial.' }
New-Item -ItemType Directory -Force -Path $OutputDirectory | Out-Null
$resolved = (Resolve-Path -LiteralPath $OutputDirectory).Path
$metadata = [ordered]@{
    startedUtc = [DateTime]::UtcNow.ToString('o')
    durationSeconds = $DurationSeconds
    scenario = $Scenario
    serial = $Serial
    model = (& $Adb @arguments shell getprop ro.product.model).Trim()
    emulator = (& $Adb @arguments shell getprop ro.kernel.qemu).Trim() -eq '1'
    package = 'com.hipeteam.autoledger'
    note = 'Read-only snapshots. No batterystats reset, source enabling, wake lock or power setting changes. Charging/OEM/workload differences prevent direct energy attribution.'
}
function Write-Snapshot([string]$Phase) {
    foreach ($service in @('battery','cpuinfo','meminfo','batterystats')) {
        $serviceArguments = @('shell','dumpsys',$service)
        if ($service -in @('meminfo','batterystats')) { $serviceArguments += 'com.hipeteam.autoledger' }
        $capture = & $Adb @arguments @serviceArguments
        if ($LASTEXITCODE -ne 0) { throw "ADB $service failed." }
        $capture | Set-Content -LiteralPath (Join-Path $resolved "$Phase-$service.txt") -Encoding UTF8
    }
}
Write-Snapshot 'before'
Write-Host 'Keep the intended workload and power conditions unchanged until collection finishes.'
$remaining = $DurationSeconds
while ($remaining -gt 0) {
    $interval = [Math]::Min(30,$remaining)
    Start-Sleep -Seconds $interval
    $remaining -= $interval
    Write-Host "Remaining: $remaining seconds"
}
Write-Snapshot 'after'
$metadata.finishedUtc = [DateTime]::UtcNow.ToString('o')
$metadata | ConvertTo-Json | Set-Content -LiteralPath (Join-Path $resolved 'metadata.json') -Encoding UTF8
Write-Host "Saved local diagnostics to $resolved. Treat CPU/battery snapshots as observations, not a measured savings percentage."

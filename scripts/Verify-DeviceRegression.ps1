param(
    [string]$Serial = 'emulator-5554',
    [string]$Adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe",
    [switch]$ProcessRecoveryOnly
)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path $PSScriptRoot -Parent
$reportDirectory = Join-Path $projectRoot 'app/build/reports/device-acceptance'
New-Item -ItemType Directory -Force -Path $reportDirectory | Out-Null
$runner = 'com.hipeteam.autoledger.debug.test/androidx.test.runner.AndroidJUnitRunner'
$processClass = 'com.hipeteam.autoledger.InterruptedRestoreProcessTest'

function Invoke-Instrumentation([string[]]$RunnerArguments, [string]$ReportName) {
    # Windows PowerShell treats native stderr as an error even for harmless emulator logs.
    # Capture both streams and judge success by the exit code and instrumentation result.
    $previousErrorAction = $ErrorActionPreference
    try {
        $ErrorActionPreference = 'Continue'
        $output = & $Adb -s $Serial shell am instrument -w -r @RunnerArguments $runner 2>&1
        $instrumentationExitCode = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $previousErrorAction
    }
    $output | Set-Content -Encoding UTF8 (Join-Path $reportDirectory $ReportName)
    if ($instrumentationExitCode -ne 0 -or ($output -join "`n") -notmatch 'OK \(\d+ tests?\)') {
        throw "Instrumentation failed; see $ReportName"
    }
    $output | Select-String 'OK \(|Time:'
}

if (-not $ProcessRecoveryOnly) {
    Invoke-Instrumentation @('-e', 'notClass', $processClass) 'extended-sources-full-regression-final.txt'
}
# These acceptance steps require distinct app processes and must not run as ordinary suite tests.
Invoke-Instrumentation @('-e', 'class', "$processClass#prepareInterruptedRestore") 'restore-process-prepare.txt'
& $Adb -s $Serial shell am force-stop com.hipeteam.autoledger.debug
if ($LASTEXITCODE -ne 0) { throw 'Could not stop AutoLedger' }
& $Adb -s $Serial shell am start -W -n com.hipeteam.autoledger.debug/com.hipeteam.autoledger.MainActivity
if ($LASTEXITCODE -ne 0) { throw 'Could not relaunch AutoLedger' }
Invoke-Instrumentation @('-e', 'class', "$processClass#assertRecoveryAfterProcessRestart") 'restore-process-assert.txt'

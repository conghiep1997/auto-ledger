param([int]$Port = 5556)

$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path $PSScriptRoot -Parent
$sdkRoot = Join-Path $env:LOCALAPPDATA 'Android\Sdk'
$env:ANDROID_USER_HOME = Join-Path $projectRoot '.android-local'
$env:ANDROID_AVD_HOME = Join-Path $env:ANDROID_USER_HOME 'avd'
$avdName = 'AutoLedger_OnePlus12_API36'
$avdPath = Join-Path $env:ANDROID_AVD_HOME "$avdName.avd"
$imagePath = Join-Path $sdkRoot 'system-images\android-36\google_apis\x86_64'
if (-not (Test-Path (Join-Path $imagePath 'system.img'))) {
    throw 'Install system-images;android-36;google_apis;x86_64 in the Android SDK first.'
}
if (-not (Test-Path (Join-Path $avdPath 'config.ini'))) {
    New-Item -ItemType Directory -Force -Path $env:ANDROID_AVD_HOME | Out-Null
    $toolsRoot = Join-Path $sdkRoot 'cmdline-tools\latest'
    'no' | & java "-Dcom.android.sdkmanager.toolsdir=$toolsRoot" -classpath (Join-Path $toolsRoot 'lib\avdmanager-classpath.jar') com.android.sdklib.tool.AvdManagerCli create avd --name $avdName --package 'system-images;android-36;google_apis;x86_64' --device pixel_7_pro --path $avdPath
    if ($LASTEXITCODE -ne 0) { throw 'AVD creation failed.' }
    $configPath = Join-Path $avdPath 'config.ini'
    $config = [IO.File]::ReadAllText($configPath)
    # Approximate logical width: 411 dp. The real phone's saved density/font scale may differ.
    $overrides = @{
        'hw.lcd.width' = '1440'; 'hw.lcd.height' = '3168'; 'hw.lcd.density' = '560'
        'hw.ramSize' = '4096'; 'hw.cpu.ncore' = '4'; 'hw.gpu.enabled' = 'yes'
        'hw.gpu.mode' = 'auto'; 'skin.name' = '1440x3168'; 'showDeviceFrame' = 'no'
        'disk.dataPartition.size' = '8G'; 'avd.ini.displayname' = 'OnePlus 12 layout - Android 16 (Google)'
    }
    foreach ($entry in $overrides.GetEnumerator()) {
        $pattern = '(?m)^' + [regex]::Escape($entry.Key) + '=.*$'
        $line = $entry.Key + '=' + $entry.Value
        if ([regex]::IsMatch($config,$pattern)) { $config = [regex]::Replace($config,$pattern,$line) }
        else { $config += "`n$line" }
    }
    [IO.File]::WriteAllText($configPath,$config)
}
$logDir = Join-Path $projectRoot 'app\build\reports\verification'
New-Item -ItemType Directory -Force -Path $logDir | Out-Null
$emulator = Join-Path $sdkRoot 'emulator\emulator.exe'
$process = Start-Process -FilePath $emulator -ArgumentList @('-avd',$avdName,'-port',$Port,'-no-window','-no-audio','-no-boot-anim','-no-snapshot-save') -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $logDir 'oneplus12-emulator.log') -RedirectStandardError (Join-Path $logDir 'oneplus12-emulator-error.log')
Write-Output "Started $avdName; PID=$($process.Id); serial=emulator-$Port"

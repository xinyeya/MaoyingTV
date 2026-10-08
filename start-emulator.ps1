$ErrorActionPreference = 'Stop'
$sdkPath = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
$emulatorPath = Join-Path $sdkPath 'emulator\emulator.exe'
if (-not (Test-Path -LiteralPath $emulatorPath)) { throw 'Android emulator not found' }
$avdRoot = if ($env:ANDROID_AVD_HOME) { $env:ANDROID_AVD_HOME } else { Join-Path $env:USERPROFILE '.android\avd' }
$avdConfig = Join-Path $avdRoot 'MaoyingTV_API28.avd\config.ini'
if (Test-Path -LiteralPath $avdConfig) {
    $configText = [System.IO.File]::ReadAllText($avdConfig)
    if ($configText -match '(?m)^hw\.keyboard=') {
        $configText = $configText -replace '(?m)^hw\.keyboard=[^\r\n]*', 'hw.keyboard=yes'
    } else {
        $configText += "`r`nhw.keyboard=yes`r`n"
    }
    [System.IO.File]::WriteAllText($avdConfig, $configText, [System.Text.UTF8Encoding]::new($false))
}
# Visible window requested for the user's manual testing.
Start-Process -FilePath $emulatorPath -ArgumentList '-avd MaoyingTV_API28 -gpu auto -no-snapshot -port 5556'
Write-Host '模拟器启动后，运行 .\install-emulator.bat 安装 APK。'

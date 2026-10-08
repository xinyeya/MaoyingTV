$ErrorActionPreference = 'Stop'
$sdkPath = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
$adbPath = Join-Path $sdkPath 'platform-tools\adb.exe'
$apkPath = Join-Path $PSScriptRoot 'release\云视听猫影-TV-v0.1.8-test.apk'
if (-not (Test-Path -LiteralPath $apkPath)) { throw '先运行 build-test.ps1 构建 APK' }
& $adbPath -s emulator-5556 install -r $apkPath
if ($LASTEXITCODE -ne 0) { throw '安装失败，请确认模拟器已完全启动' }
Write-Host '安装完成。在模拟器应用列表打开“云视听猫影”。方向键移动，Enter 确定，Esc 返回。'

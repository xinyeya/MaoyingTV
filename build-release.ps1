$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $PSScriptRoot
if (-not (Test-Path -LiteralPath 'signing\keystore.properties')) { throw '缺少正式签名配置，请从签名备份恢复 signing 文件夹，勿重新生成密钥。' }
$env:TEMP = Join-Path $env:SystemDrive 'jtmp'
$env:TMP = $env:TEMP
New-Item -ItemType Directory -Force -Path $env:TEMP | Out-Null
if (-not $env:JAVA_HOME) { $env:JAVA_HOME = 'D:\Program Files\Android\Android Studio\jbr' }
$sdkPath = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
$buildTools = Get-ChildItem -LiteralPath (Join-Path $sdkPath 'build-tools') -Directory | Where-Object { Test-Path -LiteralPath (Join-Path $_.FullName 'apksigner.bat') } | Sort-Object { [version]$_.Name } -Descending | Select-Object -First 1
if (-not $buildTools) { throw '未找到 Android SDK apksigner' }
& .\gradlew.bat assembleRelease lintRelease
if ($LASTEXITCODE -ne 0) { throw 'Release build or lint failed' }
$apk = Join-Path $PSScriptRoot 'app\build\outputs\apk\release\app-release.apk'
& (Join-Path $buildTools.FullName 'apksigner.bat') verify --verbose --print-certs $apk
if ($LASTEXITCODE -ne 0) { throw '正式 APK 签名验证失败' }
$gradleSource = [IO.File]::ReadAllText((Join-Path $PSScriptRoot 'app\build.gradle.kts'))
$versionName = [regex]::Match($gradleSource, 'versionName\s*=\s*"([^"]+)"').Groups[1].Value
if (-not $versionName) { throw '未找到版本号' }
New-Item -ItemType Directory -Force -Path 'release' | Out-Null
$package = Join-Path $PSScriptRoot "release\云视听猫影-TV-v$versionName-release.apk"
Copy-Item -LiteralPath $apk -Destination $package -Force
Copy-Item -LiteralPath $apk -Destination "release\maoying-tv-v$versionName-release" -Force
$stream = [IO.File]::OpenRead($package)
$algorithm = [Security.Cryptography.SHA256]::Create()
try { [BitConverter]::ToString($algorithm.ComputeHash($stream)).Replace('-', '') | Set-Content -LiteralPath "release\v$versionName-release-sha256.txt" }
finally { $stream.Dispose(); $algorithm.Dispose() }
Write-Host "正式 APK：$package"

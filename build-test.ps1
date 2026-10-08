$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $PSScriptRoot
$buildTemp = Join-Path $env:SystemDrive 'jtmp'
New-Item -ItemType Directory -Force -Path $buildTemp | Out-Null
$env:TEMP = $buildTemp
$env:TMP = $buildTemp
if (-not $env:JAVA_HOME) {
    $studioJava = 'D:\Program Files\Android\Android Studio\jbr'
    if (Test-Path -LiteralPath "$studioJava\bin\java.exe") { $env:JAVA_HOME = $studioJava }
}
& .\gradlew.bat assembleDebug lintDebug
if ($LASTEXITCODE -ne 0) { throw 'Build or lint failed' }
New-Item -ItemType Directory -Force -Path '.\release' | Out-Null
Copy-Item -LiteralPath '.\app\build\outputs\apk\debug\app-debug.apk' -Destination '.\release\云视听猫影-TV-v0.1.8-test.apk' -Force
$hashStream = [System.IO.File]::OpenRead((Join-Path $PSScriptRoot 'release\云视听猫影-TV-v0.1.8-test.apk'))
$hashAlgorithm = [System.Security.Cryptography.SHA256]::Create()
try { $apkHash = [System.BitConverter]::ToString($hashAlgorithm.ComputeHash($hashStream)).Replace('-', '') }
finally { $hashStream.Dispose(); $hashAlgorithm.Dispose() }
$apkHash | Set-Content -LiteralPath '.\release\sha256.txt'
Write-Host "测试 APK：$PSScriptRoot\release\云视听猫影-TV-v0.1.8-test.apk"

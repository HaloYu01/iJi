# Build the debug APK, install it on the connected phone and launch the app.
# Use this when Android Studio's own build dies on native tools (aidl / aapt2),
# which happens when a CLI Gradle build is writing app\build at the same time.
#
# Usage:
#   powershell -ExecutionPolicy Bypass -File .\tools\run_app.ps1
#   powershell -ExecutionPolicy Bypass -File .\tools\run_app.ps1 -Serial d385580c
param(
    [string]$Serial = ''
)
$ErrorActionPreference = 'Stop'

$root = Split-Path -Parent $PSScriptRoot
Set-Location $root
if (-not $env:JAVA_HOME) { $env:JAVA_HOME = 'C:\Program Files\Java\jdk-24' }

& .\gradlew.bat :app:assembleDebug --console=plain
if ($LASTEXITCODE -ne 0) { throw 'assembleDebug failed' }

$apk = Join-Path $root 'app\build\outputs\apk\debug\app-debug.apk'
$adb = 'D:\SDK\platform-tools\adb.exe'
if (-not (Test-Path $adb)) { $adb = 'adb' }

$serialArg = if ($Serial) { @('-s', $Serial) } else { @() }
& $adb @serialArg install -r $apk
if ($LASTEXITCODE -ne 0) { throw 'install failed' }
& $adb @serialArg shell am start -n 'com.haloyu.iji/com.iji.app.MainActivity'

# ONLY for a disposable emulator: this clears Notepad's app data and replaces
# the com.zui.vmguest fixture. Never use this to test an emulator with real data.
[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)] [string] $Serial,
    [Parameter(Mandatory = $true)] [switch] $DisposableEmulator,
    [string] $BundletoolJar
)
$ErrorActionPreference = 'Stop'
if (-not $DisposableEmulator -or $Serial -notmatch '^emulator-\d+$') {
    throw 'Specify -DisposableEmulator and a disposable emulator serial such as emulator-5554. This test clears all Notepad data on that emulator.'
}
function Invoke-Adb {
    param([Parameter(ValueFromRemainingArguments = $true)] [string[]] $AdbArgs)
    $output = & adb -s $Serial @AdbArgs 2>&1
    $code = $LASTEXITCODE
    $output | ForEach-Object { Write-Host $_ }
    if ($code -ne 0) { throw "adb failed (exit $code): $($AdbArgs -join ' ')" }
    return ($output -join "`n")
}
function Invoke-Test {
    param([string] $Class, [string[]] $Options = @())
    $output = Invoke-Adb -AdbArgs (@('shell', 'am', 'instrument', '-w', '-r', '-e', 'class', $Class) + $Options + @('com.zui.notes.test/androidx.test.runner.AndroidJUnitRunner'))
    if ($output -notmatch 'OK \(1 test\)') { throw "Instrumentation failed: $Class" }
}
$root = Split-Path -Parent $PSScriptRoot
Push-Location $root
$tempDir = $null
try {
    if ((Invoke-Adb -AdbArgs @('shell', 'getprop', 'ro.kernel.qemu')).Trim() -ne '1') { throw 'The selected device did not identify itself as an Android emulator.' }
    if ($BundletoolJar) {
        $BundletoolJar = (Resolve-Path -LiteralPath $BundletoolJar).Path
        if (-not (Test-Path -LiteralPath $BundletoolJar -PathType Leaf)) { throw 'Bundletool JAR not found.' }
    }
    Write-Host 'WARNING: clearing com.zui.notes on the selected disposable emulator.'
    if ($env:OS -eq 'Windows_NT') {
        & .\gradlew.bat verifyLocalBuild --console=plain
    } else {
        & ./gradlew verifyLocalBuild --console=plain
    }
    if ($LASTEXITCODE -ne 0) { throw 'Gradle build or JVM tests failed.' }
    Invoke-Adb -AdbArgs @('install', '-r', 'app/build/outputs/apk/debug/app-debug.apk') | Out-Null
    Invoke-Adb -AdbArgs @('install', '-r', 'app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk') | Out-Null
    $clearResult = Invoke-Adb -AdbArgs @('shell', 'pm', 'clear', 'com.zui.notes')
    if ($clearResult.Trim() -ne 'Success') { throw "Could not clear test app data: $clearResult" }
    Invoke-Test 'com.zui.notes.NotepadSmokeTest' @('-e', 'stage', 'create')
    Invoke-Adb -AdbArgs @('shell', 'am', 'force-stop', 'com.zui.notes') | Out-Null
    Invoke-Test 'com.zui.notes.NotepadSmokeTest' @('-e', 'stage', 'verify')
    Invoke-Adb -AdbArgs @('shell', 'am', 'force-stop', 'com.zui.notes') | Out-Null
    Invoke-Test 'com.zui.notes.TagBookSmokeTest'
    Invoke-Adb -AdbArgs @('install', '-r', 'vm-smoke-guest/build/outputs/apk/debug/vm-smoke-guest-debug.apk') | Out-Null
    Invoke-Adb -AdbArgs @('shell', 'am', 'force-stop', 'com.zui.notes') | Out-Null
    Invoke-Test 'com.zui.notes.VmLaunchSmokeTest' @('-e', 'cloneInstalled', 'true')
    if ($BundletoolJar) {
        Invoke-Adb -AdbArgs @('uninstall', 'com.zui.vmguest') | Out-Null
        $tempDir = Join-Path ([System.IO.Path]::GetTempPath()) ("notepad-vm-test-" + [guid]::NewGuid().ToString())
        New-Item -ItemType Directory -Path $tempDir | Out-Null
        $key = Join-Path $tempDir 'fixture.keystore'
        $apks = Join-Path $tempDir 'fixture.apks'
        & keytool -genkeypair -keystore $key -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 30 -dname 'CN=VM smoke fixture' -noprompt
        if ($LASTEXITCODE -ne 0) { throw 'Could not create temporary fixture signing key.' }
        & java -jar $BundletoolJar build-apks '--bundle=vm-smoke-guest/build/outputs/bundle/debug/vm-smoke-guest-debug.aab' "--output=$apks" --connected-device "--device-id=$Serial" "--ks=$key" '--ks-pass=pass:android' '--ks-key-alias=androiddebugkey' '--key-pass=pass:android'
        if ($LASTEXITCODE -ne 0) { throw 'Could not build split fixture APKs.' }
        & java -jar $BundletoolJar install-apks "--apks=$apks" "--device-id=$Serial"
        if ($LASTEXITCODE -ne 0) { throw 'Could not install split fixture APKs.' }
        Invoke-Adb -AdbArgs @('shell', 'am', 'force-stop', 'com.zui.notes') | Out-Null
        Invoke-Test 'com.zui.notes.VmLaunchSmokeTest' @('-e', 'cloneInstalled', 'true', '-e', 'requireSplit', 'true')
    } else {
        Write-Warning 'Split-APK test skipped: supply -BundletoolJar to run it.'
    }
    Write-Host 'Selected tests passed. Guest compatibility on real devices remains unverified.'
} finally {
    if ($tempDir -and (Test-Path -LiteralPath $tempDir)) { Remove-Item -LiteralPath $tempDir -Recurse -Force }
    Pop-Location
}

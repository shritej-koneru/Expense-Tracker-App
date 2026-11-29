# Signs the release APK with your own key. The first run creates the key.
# You type the password into the Java tools yourself; it is never stored or passed as text.
#
# Build first:  .\gradlew.bat assembleRelease
# Then run:     .\sign-release.ps1
param(
    # Kept outside the project so it cannot be committed by accident.
    [string]$Keystore = (Join-Path $HOME 'keys\expense-tracker-release.jks')
)
$ErrorActionPreference = 'Stop'

$studioJava = 'C:\Program Files\Android\Android Studio\jbr'
if (Test-Path $studioJava) { $env:JAVA_HOME = $studioJava }
if (-not $env:JAVA_HOME) { throw 'Set JAVA_HOME to a JDK, or install Android Studio.' }
$keytool = Join-Path $env:JAVA_HOME 'bin\keytool.exe'

$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
$buildTools = Get-ChildItem (Join-Path $sdk 'build-tools') -Directory |
    Sort-Object { [version]$_.Name } | Select-Object -Last 1
$apksigner = Join-Path $buildTools.FullName 'apksigner.bat'

$unsigned = Join-Path $PSScriptRoot 'app\build\outputs\apk\release\app-release-unsigned.apk'
if (-not (Test-Path $unsigned)) { throw "Build first: .\gradlew.bat assembleRelease" }
$gradle = Get-Content (Join-Path $PSScriptRoot 'app\build.gradle.kts') -Raw
if ($gradle -notmatch 'versionName = "([^"]+)"') { throw 'versionName not found.' }
$version = $Matches[1]
$outDir = Join-Path $PSScriptRoot 'dist'
$signed = Join-Path $outDir "ExpenseTracker-$version.apk"

if (-not (Test-Path $Keystore)) {
    Write-Host "No key yet. Creating $Keystore" -ForegroundColor Cyan
    Write-Host 'Choose a strong password (6 or more characters) and save it in a password manager.'
    New-Item -ItemType Directory -Force (Split-Path $Keystore) | Out-Null
    & $keytool -genkeypair -keystore $Keystore -alias expense-tracker -keyalg RSA -keysize 4096 `
        -validity 10000 -dname 'CN=Expense Tracker'
    if ($LASTEXITCODE -ne 0) { throw 'The key was not created.' }
}

New-Item -ItemType Directory -Force $outDir | Out-Null
Write-Host 'Signing. Enter your key password.' -ForegroundColor Cyan
& $apksigner sign --ks $Keystore --ks-key-alias expense-tracker --out $signed $unsigned
if ($LASTEXITCODE -ne 0) { throw 'Signing failed. Check the password and try again.' }

& $apksigner verify --print-certs $signed
if ($LASTEXITCODE -ne 0) { throw 'The signed APK did not pass verification.' }

Write-Host "`nSigned APK: $signed" -ForegroundColor Green
Write-Host "Now back up $Keystore and its password somewhere safe, off this PC." -ForegroundColor Yellow
Write-Host 'Without them you cannot publish updates that install over this version.' -ForegroundColor Yellow

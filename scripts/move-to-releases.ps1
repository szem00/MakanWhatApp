<#
.SYNOPSIS
Moves a phone from a debug build to the published releases, keeping its data.

.DESCRIPTION
Android only updates an app when the new APK is signed with the installed one's key, or carries
proof that the old key handed over to the new one. This adds that proof to a published APK. Install
the result once with "adb install -r". The phone then takes ordinary releases from inside the app.

It needs the release key, so it asks for that keystore's password. The result is only for your own
phone, so don't publish it.

.EXAMPLE
.\scripts\move-to-releases.ps1 -Apk MakanWhat-0.6.2.apk
#>
param(
    [Parameter(Mandatory)] [string] $Apk,
    [string] $ReleaseKeystore = "$env:USERPROFILE\keys\makanwhat-release.jks",
    [string] $DebugKeystore = "$env:USERPROFILE\.android\debug.keystore",
    # Defaults to the newest one in the Android SDK.
    [string] $BuildTools
)

$ErrorActionPreference = 'Stop'

$Apk = (Resolve-Path $Apk).Path
if (-not $BuildTools) {
    $sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { "$env:LOCALAPPDATA\Android\Sdk" }
    $BuildTools = Get-ChildItem "$sdk\build-tools\*\apksigner.bat" -ErrorAction SilentlyContinue |
        Sort-Object { [version]($_.Directory.Name -replace '-.*') } |
        Select-Object -Last 1 -ExpandProperty DirectoryName
    if (-not $BuildTools) { throw "There are no build tools in $sdk. Install them, or say where they are with -BuildTools." }
}
if (-not $env:JAVA_HOME) { $env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr' }

function Invoke-ApkSigner {
    $output = & "$env:JAVA_HOME\bin\java.exe" --enable-native-access=ALL-UNNAMED -jar "$BuildTools\lib\apksigner.jar" @args
    if ($LASTEXITCODE -ne 0) { throw "apksigner $($args[0]) failed. $output" }
    $output
}

function Get-SignerDigest([string] $Path) {
    Invoke-ApkSigner verify --print-certs $Path |
        Select-String 'certificate SHA-256 digest: (\w+)' |
        ForEach-Object { $_.Matches[0].Groups[1].Value }
}

$asked = -not $env:RELEASE_STORE_PASSWORD
if ($asked) {
    $typed = Read-Host 'Password for the release keystore' -AsSecureString
    $env:RELEASE_STORE_PASSWORD = [Net.NetworkCredential]::new('', $typed).Password
}

$result = [IO.Path]::ChangeExtension($Apk, $null) + 'from-debug.apk'
$proof = New-TemporaryFile
$debugKey = '--ks', $DebugKeystore, '--ks-pass', 'pass:android', '--ks-key-alias', 'androiddebugkey'
$releaseKey = '--ks', $ReleaseKeystore, '--ks-pass', 'env:RELEASE_STORE_PASSWORD', '--ks-key-alias', 'makanwhat'
try {
    # The debug key hands over the app's data and the permission AndroidX declares for it. Android
    # refuses the install without both. The next ordinary release drops the debug key altogether.
    Invoke-ApkSigner rotate --out $proof.FullName `
        --old-signer @debugKey --set-installed-data true --set-permission true --set-shared-uid false `
        --set-rollback false --set-auth false `
        --new-signer @releaseKey
    Invoke-ApkSigner sign @debugKey --next-signer @releaseKey --lineage $proof.FullName `
        --v4-signing-enabled false --out $result $Apk
} finally {
    Remove-Item $proof
    if ($asked) { Remove-Item Env:RELEASE_STORE_PASSWORD }
}

if ((Get-SignerDigest $result) -notcontains (Get-SignerDigest $Apk)) {
    Remove-Item $result
    throw "$ReleaseKeystore isn't the key that signed $Apk, so the phone still couldn't take releases."
}

"Made $result"
'Install it with:'
"adb install -r `"$result`""

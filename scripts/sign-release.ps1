#requires -Version 7.2
<#
  Sign an already built APK with an existing external keystore.
  With no password file, apksigner prompts interactively.
#>
param(
    [Parameter(Mandatory)] [string] $KeyStore,
    [string] $PasswordFile,
    [string] $Alias = 'ramreturn',
    [string] $AndroidSdk = $env:ANDROID_HOME,
    [string] $JavaHome = $env:JAVA_HOME
)
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
$root = (Resolve-Path "$PSScriptRoot/..").Path
if (!$AndroidSdk) { $AndroidSdk = "$root/.local/android-sdk" }
if (!$JavaHome) {
    $localJdk = Get-ChildItem "$root/.local/jdk-21*" -Directory -ErrorAction SilentlyContinue |
        Select-Object -First 1
    if ($localJdk) { $JavaHome = $localJdk.FullName }
}
$exe = if ($IsWindows) { 'java.exe' } else { 'java' }
$java = if ($JavaHome) { (Resolve-Path "$JavaHome/bin/$exe").Path } else { (Get-Command java).Source }
$signer = (Resolve-Path "$AndroidSdk/build-tools/36.0.0/lib/apksigner.jar").Path
$outDir = "$root/app/build/outputs/apk/release"
$metadata = Get-Content -LiteralPath "$outDir/output-metadata.json" -Raw | ConvertFrom-Json
if ($metadata.elements.Count -ne 1 -or $metadata.applicationId -ne 'dev.local.ramreturn') {
    throw 'Expected one Freeze release APK.'
}
$apk = (Resolve-Path "$outDir/app-release-unsigned.apk").Path
$outFile = "$outDir/Freeze-$($metadata.elements[0].versionName).apk"
$options = @('sign', '--ks', (Resolve-Path -LiteralPath $KeyStore).Path, '--ks-key-alias', $Alias)
if ($PasswordFile) {
    $options += @('--ks-pass', "file:$((Resolve-Path -LiteralPath $PasswordFile).Path)")
}
& $java -jar $signer @options --v4-signing-enabled false --out $outFile $apk
if ($LASTEXITCODE) { throw 'Signing failed.' }
& $java -jar $signer verify --print-certs $outFile
if ($LASTEXITCODE) { throw 'Signature verification failed.' }
Get-FileHash -LiteralPath $outFile -Algorithm SHA256

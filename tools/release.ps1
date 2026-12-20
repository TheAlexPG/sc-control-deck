# Puts everything a GitHub release needs into build\release and signs it.
#   .\tools\release.ps1 -Key C:\path\to\update.pem
# Build first: gradlew :app:assembleRelease :web:deck, then desktop\build.ps1.
# Programs that are already out install an update only when update.txt is signed with this key.
param([Parameter(Mandatory)][string]$Key)
$ErrorActionPreference = "Stop"
$root = Split-Path $PSScriptRoot
$exe = "$root\desktop\target\release\control-deck-link.exe"
$out = "$root\build\release"
$apk = "$root\app\build\outputs\apk\release\app-release.apk"
$version = (Get-Item $exe).VersionInfo.FileVersion
New-Item -ItemType Directory -Force $out | Out-Null
Get-ChildItem $out -File | Remove-Item
Copy-Item $exe "$out\control-deck-link.exe"
Copy-Item $apk "$out\control-deck-$version.apk"
$hash = { param($name) (Get-FileHash "$out\$name" -Algorithm SHA256).Hash.ToLower() }
# No BOM and no CR: the program compares these bytes with the signature.
$write = { param($name, $text) [IO.File]::WriteAllText("$((Resolve-Path $out).Path)\$name", $text, (New-Object Text.UTF8Encoding $false)) }
& $write "update.txt" "control-deck-link`nversion $version`nsha256 $(& $hash 'control-deck-link.exe')`n"
$openssl = (Get-Command openssl.exe -ErrorAction SilentlyContinue).Source
if (-not $openssl) { $openssl = "$env:ProgramFiles\Git\usr\bin\openssl.exe" }
& $openssl pkeyutl -sign -rawin -inkey $Key -in "$out\update.txt" -out "$out\update.txt.sig"
if ($LASTEXITCODE -ne 0) { throw "signing failed" }
# The key must be the one that the program knows.
$known = [regex]::Match((Get-Content "$root\desktop\src\update.rs" -Raw), 'const KEY: &str = "(\w+)"').Groups[1].Value
$der = "$out\key.der"
& $openssl pkey -in $Key -pubout -outform DER -out $der
$bytes = [IO.File]::ReadAllBytes((Resolve-Path $der)); Remove-Item $der
if ((($bytes[-32..-1] | ForEach-Object { $_.ToString("x2") }) -join "") -ne $known) { throw "this is not the key in update.rs" }
& $write "SHA256SUMS" ((@("control-deck-$version.apk", "control-deck-link.exe", "update.txt") | ForEach-Object { "$(& $hash $_)  $_`n" }) -join "")
Get-ChildItem $out | Select-Object Name, Length

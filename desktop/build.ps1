# Tests and builds control-deck-link.exe. Build the Android release first, so that it goes inside.
#   .\build.ps1            tests and release build
#   .\build.ps1 -TestOnly  tests only
param([switch]$TestOnly)
$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot

# Load the Visual C++ environment. Without it, a MinGW compiler on PATH would be picked up for the
# Windows resources and then fail to link.
$vswhere = "${env:ProgramFiles(x86)}\Microsoft Visual Studio\Installer\vswhere.exe"
if (Test-Path $vswhere) {
    $vcvars = "$(& $vswhere -latest -products * -property installationPath)\VC\Auxiliary\Build\vcvars64.bat"
    cmd /c "`"$vcvars`" >nul 2>&1 && set" | ForEach-Object {
        $name, $value = $_ -split '=', 2
        if ($name -match '^\w+$') { Set-Item "env:$name" $value }
    }
    $cl = (Get-Command cl.exe -ErrorAction SilentlyContinue).Source
    if ($cl) { $env:CC_x86_64_pc_windows_msvc = $cl; $env:CXX_x86_64_pc_windows_msvc = $cl }
}

# cargo and node report progress on stderr, which must not count as a failure. Exit codes are checked instead.
$ErrorActionPreference = "Continue"
if (Get-Command node -ErrorAction SilentlyContinue) {
    node --test (Get-ChildItem tests\*.mjs).FullName
    if ($LASTEXITCODE -ne 0) { exit 1 }
}
cargo test
if ($LASTEXITCODE -ne 0) { exit 1 }
if ($TestOnly) { exit 0 }
# Panic messages carry source paths. Keep the builder's home folder and checkout out of the program.
$cargoHome = if ($env:CARGO_HOME) { $env:CARGO_HOME } else { "$env:USERPROFILE\.cargo" }
$env:CARGO_ENCODED_RUSTFLAGS = @(
    "--remap-path-prefix=$env:USERPROFILE=home"
    "--remap-path-prefix=$cargoHome=cargo"
    "--remap-path-prefix=$(Split-Path $PSScriptRoot)=control-deck"
) -join [char]0x1f
cargo build --release
if ($LASTEXITCODE -ne 0) { exit 1 }
$exe = Get-Item "target\release\control-deck-link.exe"
"{0} ({1:n1} MB)" -f $exe.FullName, ($exe.Length / 1MB)

$ErrorActionPreference = "Stop"
$sketchDir = $PSScriptRoot
$outDir = Join-Path $sketchDir "build"
$assetsDir = Resolve-Path (Join-Path $sketchDir "..\..\android\app\src\main\assets\firmware") -ErrorAction SilentlyContinue
if (-not $assetsDir) {
    $assetsTarget = Join-Path $sketchDir "..\..\android\app\src\main\assets\firmware"
    New-Item -ItemType Directory -Force -Path $assetsTarget | Out-Null
    $assetsDir = Resolve-Path $assetsTarget
}

arduino-cli compile --fqbn arduino:avr:uno --output-dir $outDir $sketchDir
$hexFile = Get-ChildItem $outDir -Filter "*.ino.hex" | Select-Object -First 1
if (-not $hexFile) { throw "Compiled .hex not found!" }

Copy-Item $hexFile.FullName (Join-Path $assetsDir "maus_145_bridge.hex") -Force
Write-Output ("Firmware HEX ready for Android app: " + (Join-Path $assetsDir "maus_145_bridge.hex"))

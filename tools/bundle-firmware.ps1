# Compiles the robot firmware and puts it inside the app, so Settings > Robot firmware can
# update robots over Bluetooth. Run before building a release:  .\tools\bundle-firmware.ps1
$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$out = Join-Path $root "build\firmware"
arduino-cli compile --fqbn esp32:esp32:esp32c3:CDCOnBoot=cdc --output-dir $out (Join-Path $root "firmware\KuttyBot")
if ($LASTEXITCODE -ne 0) { throw "firmware compile failed" }
$assets = Join-Path $root "app\src\main\assets\firmware"
New-Item -ItemType Directory -Force $assets | Out-Null
Copy-Item (Join-Path $out "KuttyBot.ino.bin") (Join-Path $assets "kuttybot.bin") -Force
$m = Select-String -Path (Join-Path $root "firmware\KuttyBot\KuttyBot.ino") -Pattern '#define FW_VERSION "([^"]+)"'
$v = $m.Matches[0].Groups[1].Value
Set-Content -Path (Join-Path $assets "version.txt") -Value $v -NoNewline -Encoding ascii
Write-Host "Bundled firmware $v into the app"

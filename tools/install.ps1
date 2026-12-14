param(
    [string]$Mods = (Join-Path $env:APPDATA "PrismLauncher\instances\OneClient 1.8.9\minecraft\mods"),
    [string]$Jar = "SpeedTelly-1.7.13+oneclient.13.jar",
    [int]$Minutes = 90
)

$ErrorActionPreference = "Stop"
$built = Join-Path (Split-Path -Parent $PSScriptRoot) "dist\$Jar"
if (-not (Test-Path $built)) { throw "Build missing: $built" }
$target = Join-Path $Mods $Jar
$log = Join-Path $env:TEMP "speed-telly-install.log"
$deadline = (Get-Date).AddMinutes($Minutes)

# The running game holds the loaded jar open, so the swap waits for it to exit.
# Every other Speed Telly jar goes before the new one is copied: two builds in
# the folder at once is a duplicate mod id, and the loader refuses the game.
while ((Get-Date) -lt $deadline) {
    $running = Get-Process javaw, java -ErrorAction SilentlyContinue |
            Where-Object { $_.MainWindowTitle -like "Minecraft*" }
    if ($running) { Start-Sleep -Seconds 4; continue }
    $stale = Get-ChildItem $Mods -File -Filter "SpeedTelly-*.jar" | Where-Object { $_.FullName -ne $target }
    $blocked = $false
    foreach ($file in $stale) {
        try { Remove-Item $file.FullName -ErrorAction Stop }
        catch { $blocked = $true; break }
    }
    if ($blocked) { Start-Sleep -Seconds 4; continue }
    Copy-Item $built $target -Force
    $line = "installed $Jar at $(Get-Date -Format o)"
    Add-Content -Path $log -Value $line
    $line
    exit 0
}
"timed out waiting for Minecraft to close" | Add-Content -Path $log
"timed out waiting for Minecraft to close"
exit 1

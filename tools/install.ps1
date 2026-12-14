param(
    [string]$Mods = (Join-Path $env:APPDATA "PrismLauncher\instances\OneClient 1.8.9\minecraft\mods"),
    [string]$Jar = "SpeedTelly-1.7.13+oneclient.13.jar",
    [string]$Target = "oneclient.13.jar",
    [string]$Previous = "oneclient.12.jar",
    [int]$Minutes = 90
)

$ErrorActionPreference = "Stop"
$built = Join-Path (Split-Path -Parent $PSScriptRoot) "dist\$Jar"
if (-not (Test-Path $built)) { throw "Build missing: $built" }
$target = Join-Path $Mods $Target
$previous = Join-Path $Mods $Previous
$deadline = (Get-Date).AddMinutes($Minutes)

# The running game holds the loaded jar open, so the swap waits for it to exit.
# The old jar goes first: if that delete fails nothing has changed yet, and the
# copy that follows cannot leave two Speed Telly jars in the folder.
while ((Get-Date) -lt $deadline) {
    $running = Get-Process javaw, java -ErrorAction SilentlyContinue |
            Where-Object { $_.MainWindowTitle -like "Minecraft*" }
    if ($running) { Start-Sleep -Seconds 4; continue }
    if (Test-Path $previous) {
        try { Remove-Item $previous -ErrorAction Stop } catch { Start-Sleep -Seconds 4; continue }
    }
    Copy-Item $built $target -Force
    "installed $Target at $(Get-Date -Format o)"
    exit 0
}
"timed out waiting for Minecraft to close"
exit 1

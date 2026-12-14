param(
    [string]$Version = "0.15.0"
)

$ErrorActionPreference = "Stop"
$Target = Join-Path $PSScriptRoot "lib"
New-Item -ItemType Directory -Force $Target | Out-Null
$Name = "tiny-remapper-$Version-fat.jar"
$Url = "https://maven.fabricmc.net/net/fabricmc/tiny-remapper/$Version/$Name"
$Output = Join-Path $Target $Name
Write-Host "Downloading $Url"
Invoke-WebRequest -Uri $Url -OutFile $Output
Write-Host "Saved $Output"

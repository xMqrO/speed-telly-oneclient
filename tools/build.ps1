param(
    [string]$Version = "1.7.13+oneclient.11",
    [string]$InstanceDir = (Join-Path $env:APPDATA "PrismLauncher\instances\OneClient 1.8.9"),
    [string]$LibrariesDir = (Join-Path $env:APPDATA "PrismLauncher\libraries"),
    [string]$ForgeBinKey = "1.8.9-11.15.1.2318-1.8.9",
    [string]$RemapperJar = ""
)

$ErrorActionPreference = "Stop"
$Root = Split-Path -Parent $PSScriptRoot
$Jdk = if ($env:JAVA8_HOME) { $env:JAVA8_HOME } else { "C:\Program Files\Eclipse Adoptium\jdk-8.0.504.1-hotspot" }
$Javac = Join-Path $Jdk "bin\javac.exe"
$Java = Join-Path $Jdk "bin\java.exe"
$Jar = Join-Path $Jdk "bin\jar.exe"
$Libs = $LibrariesDir
$ForgeBin = Join-Path $env:USERPROFILE ".gradle\caches\minecraft\net\minecraftforge\forge\$ForgeBinKey\stable\20\forgeBin-$ForgeBinKey.jar"
$Runtime = Join-Path $InstanceDir "minecraft\.fabric\remappedJars\minecraft-1.8.9-0.20.1\client-intermediary.jar"
$Lwjgl = Join-Path $Libs "org\lwjgl\lwjgl\lwjgl\2.9.4+legacyfabric.15\lwjgl-2.9.4+legacyfabric.15.jar"
$LwjglUtil = Join-Path $Libs "org\lwjgl\lwjgl\lwjgl_util\2.9.4+legacyfabric.15\lwjgl_util-2.9.4+legacyfabric.15.jar"
$Gson = Join-Path $Libs "com\google\code\gson\gson\2.10.1\gson-2.10.1.jar"
$Guava = Join-Path $Libs "com\google\guava\guava\17.0\guava-17.0.jar"
$Netty = Join-Path $Libs "io\netty\netty-all\4.0.23.Final\netty-all-4.0.23.Final.jar"
$Loader = Join-Path $Libs "net\fabricmc\fabric-loader\0.20.1\fabric-loader-0.20.1.jar"
$Log4j = Join-Path $Libs "org\apache\logging\log4j\log4j-api\2.19.0\log4j-api-2.19.0.jar"
$Jna = Join-Path $Libs "net\java\dev\jna\jna\5.17.0\jna-5.17.0.jar"
$JnaPlatform = Join-Path $Libs "net\java\dev\jna\jna-platform\5.17.0\jna-platform-5.17.0.jar"
$Mixin = Join-Path $Libs "net\fabricmc\sponge-mixin\0.17.5+mixin.0.8.7\sponge-mixin-0.17.5+mixin.0.8.7.jar"
$Remapper = if ($RemapperJar) { $RemapperJar } else { Join-Path $Root "tools\lib\tiny-remapper-0.15.0-fat.jar" }
$Mappings = Join-Path $Root "mappings\mcp-calamus.tiny"
$Out = Join-Path $Root "out"

foreach ($required in @($Javac, $ForgeBin, $Runtime, $Remapper, $Mappings)) {
    if (-not (Test-Path $required)) { throw "Missing required file: $required" }
}

$MainClasspath = @($ForgeBin, $Lwjgl, $LwjglUtil, $Gson, $Guava, $Netty, $Loader, $Log4j, $Jna, $JnaPlatform)
$MixinClasspath = @($Runtime, (Join-Path $Out "main-intermediary.jar"), $Lwjgl, $Mixin, $Loader)

function Invoke-Native {
    param([string]$Exe, [string[]]$Arguments, [string]$Label)
    & $Exe @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$Label failed with exit code $LASTEXITCODE" }
}

Write-Host "[1/7] Compiling main sources"
New-Item -ItemType Directory -Force (Join-Path $Out "main-mcp") | Out-Null
Remove-Item -Recurse -Force (Join-Path $Out "main-mcp") -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force (Join-Path $Out "main-mcp") | Out-Null
$MainFiles = @(Get-ChildItem -Recurse (Join-Path $Root "src\main\java") -Filter *.java | ForEach-Object { $_.FullName })
Invoke-Native $Javac (@("-encoding", "UTF-8", "-source", "8", "-target", "8", "-cp", ($MainClasspath -join ";"), "-d", (Join-Path $Out "main-mcp")) + $MainFiles) "main javac"

Write-Host "[2/7] Remapping main sources to intermediary"
Remove-Item -Force (Join-Path $Out "main-intermediary.jar") -ErrorAction SilentlyContinue
Invoke-Native $Jar @("cf", (Join-Path $Out "main-mcp.jar"), "-C", (Join-Path $Out "main-mcp"), ".") "main jar"
Invoke-Native $Java (@("-jar", $Remapper, (Join-Path $Out "main-mcp.jar"), (Join-Path $Out "main-intermediary.jar"), $Mappings, "named", "intermediary") + $MainClasspath) "tiny-remapper"

Write-Host "[3/7] Compiling mixins"
Remove-Item -Recurse -Force (Join-Path $Out "mixin") -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force (Join-Path $Out "mixin") | Out-Null
$MixinFiles = @(Get-ChildItem -Recurse (Join-Path $Root "src\mixin\java") -Filter *.java | ForEach-Object { $_.FullName })
Invoke-Native $Javac (@("-encoding", "UTF-8", "-source", "8", "-target", "8", "-proc:none", "-cp", ($MixinClasspath -join ";"), "-d", (Join-Path $Out "mixin")) + $MixinFiles) "mixin javac"

Write-Host "[4/7] Packaging"
$Build = Join-Path $Out "build"
Remove-Item -Recurse -Force $Build -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force $Build | Out-Null
Push-Location $Build
Invoke-Native $Jar @("xf", (Join-Path $Out "main-intermediary.jar")) "extract main"
Pop-Location
Copy-Item -Recurse -Force (Join-Path $Out "mixin\*") $Build
Copy-Item -Recurse -Force (Join-Path $Root "src\main\resources\*") $Build
Remove-Item -Force (Join-Path $Build "mcmod.info") -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force (Join-Path $Build "META-INF") | Out-Null
Copy-Item -Force (Join-Path $Root "LICENSE") (Join-Path $Build "META-INF\LICENSE")
Copy-Item -Force (Join-Path $Root "NOTICE") (Join-Path $Build "META-INF\NOTICE")
New-Item -ItemType Directory -Force (Join-Path $Root "dist") | Out-Null
$OutputJar = Join-Path $Root "dist\SpeedTelly-$Version.jar"
Invoke-Native $Jar @("cf", $OutputJar, "-C", $Build, ".") "package jar"

Write-Host "[5/7] Compiling verifier"
New-Item -ItemType Directory -Force (Join-Path $Root "tools\out") | Out-Null
Invoke-Native $Javac @("-encoding", "UTF-8", "-cp", $Remapper, "-d", (Join-Path $Root "tools\out"), (Join-Path $Root "tools\VerifyTool.java")) "verifier javac"

Write-Host "[6/7] Verifying links and mixin targets"
$VerifyClasspath = "$(Join-Path $Root 'tools\out');$Remapper"
Invoke-Native $Java @("-cp", $VerifyClasspath, "VerifyTool", $Runtime, $OutputJar) "link verification"

Write-Host "[7/7] Hashing"
$Hash = (Get-FileHash $OutputJar -Algorithm SHA256).Hash.ToLower()
$HashFile = Join-Path $Root "dist\SHA256.txt"
Set-Content -Path $HashFile -Value "$Hash  SpeedTelly-$Version.jar" -Encoding ASCII
Write-Host "Built $OutputJar"
Write-Host "SHA-256 $Hash"

param([string]$CacheDir = "$env:USERPROFILE\Zomboid")
$ErrorActionPreference = 'Stop'
$source = Join-Path $PSScriptRoot 'Contents\mods\OptionalClientMods'
$destination = Join-Path $CacheDir 'mods\OptionalClientMods'
New-Item -ItemType Directory -Force -Path $destination, (Join-Path $CacheDir 'Lua') | Out-Null
Copy-Item -Path (Join-Path $source '*') -Destination $destination -Recurse -Force
$policy = Join-Path $CacheDir 'mods\OptionalClientModsPolicy'
New-Item -ItemType Directory -Force -Path $policy | Out-Null
Copy-Item -Path (Join-Path $PSScriptRoot 'Contents\mods\OptionalClientModsPolicy\*') -Destination $policy -Recurse -Force
$settings = Join-Path $CacheDir 'Lua\OptionalClientMods.properties'
if (!(Test-Path -LiteralPath $settings)) {
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'OptionalClientMods.properties.example') -Destination $settings
}
$built = Join-Path $source '42\media\java\client\OptionalClientMods.jar'
$installed = Join-Path $destination '42\media\java\client\OptionalClientMods.jar'
if ((Get-FileHash -LiteralPath $built).Hash -ne (Get-FileHash -LiteralPath $installed).Hash) { throw 'Installed JAR differs' }
Write-Output "Installed: $destination"
Write-Output "Settings: $settings"
Write-Output 'Enable OptionalClientMods and ZombieBuddy in the main menu, approve the Java mod, then restart the game.'

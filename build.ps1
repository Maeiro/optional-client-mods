param(
    [string]$ZombieBuddyJar = $env:ZOMBIE_BUDDY_JAR
)
$ErrorActionPreference = 'Stop'
if ([string]::IsNullOrWhiteSpace($ZombieBuddyJar) -or !(Test-Path -LiteralPath $ZombieBuddyJar -PathType Leaf)) {
    throw 'Pass -ZombieBuddyJar with the path to your installed ZombieBuddy.jar, or set ZOMBIE_BUDDY_JAR.'
}
$classes = Join-Path $PSScriptRoot 'build\classes'
$parser = Join-Path $PSScriptRoot 'lib\luaj-jse-3.0.1.jar'
if ((Get-FileHash -LiteralPath $parser -Algorithm SHA256).Hash -ne '9B1F0A3E8F68427C6D74C2BF00AE0E6DBFCE35994D3001FED4CEF6ECDA50BE55') {
    throw 'Pinned Lua parser checksum mismatch'
}
$parserClasses = Join-Path $PSScriptRoot 'build\parser'
$jarPath = Join-Path $PSScriptRoot 'Contents\mods\OptionalClientMods\42\media\java\client\OptionalClientMods.jar'
New-Item -ItemType Directory -Force -Path $classes, (Split-Path $jarPath) | Out-Null
$sources = @(Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot 'src') -Recurse -Filter '*.java' | ForEach-Object FullName)
& javac --release 17 -encoding UTF-8 -cp "$ZombieBuddyJar;$parser" -d $classes @sources
if ($LASTEXITCODE -ne 0) { throw 'Java compilation failed' }
New-Item -ItemType Directory -Force -Path $parserClasses | Out-Null
Push-Location $parserClasses
try { & jar --extract --file $parser }
finally { Pop-Location }
if ($LASTEXITCODE -ne 0) { throw 'Parser unpack failed' }
& jar --create --file $jarPath -C $classes maeiro -C $parserClasses org/luaj/vm2 -C (Join-Path $PSScriptRoot 'resources') . -C (Join-Path $PSScriptRoot 'lib') LUAJ-LICENSE.txt
if ($LASTEXITCODE -ne 0) { throw 'JAR packaging failed' }
Get-FileHash -LiteralPath $jarPath -Algorithm SHA256

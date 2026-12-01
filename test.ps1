param([string]$CleanHotBar = $env:CLEAN_HOT_BAR_PATH)
$ErrorActionPreference = 'Stop'
$classes = Join-Path $PSScriptRoot 'build\classes'
$parser = Join-Path $PSScriptRoot 'lib\luaj-jse-3.0.1.jar'
$testClasspath = "$classes;$parser"
$tests = Join-Path $PSScriptRoot 'build\tests'
New-Item -ItemType Directory -Force -Path $tests | Out-Null
& javac --release 17 -encoding UTF-8 -cp $testClasspath -d $tests (Join-Path $PSScriptRoot 'tests\LuaAnalysisTest.java')
if ($LASTEXITCODE -ne 0) { throw 'AST test compilation failed' }
& java -cp "$testClasspath;$tests;$(Join-Path $PSScriptRoot 'resources')" LuaAnalysisTest
if ($LASTEXITCODE -ne 0) { throw 'AST tests failed' }

if ([string]::IsNullOrWhiteSpace($CleanHotBar)) {
    Write-Output 'AST tests passed. Use -CleanHotBar to also run installed-mod and simulated-runtime tests.'
    return
}
& javac --release 17 -encoding UTF-8 -cp $testClasspath -d $tests (Join-Path $PSScriptRoot 'tests\LoaderTest.java')
if ($LASTEXITCODE -ne 0) { throw 'Test compilation failed' }
& java -cp "$testClasspath;$tests;$(Join-Path $PSScriptRoot 'resources')" LoaderTest $CleanHotBar
if ($LASTEXITCODE -ne 0) { throw 'Tests failed' }
$runtime = Join-Path $PSScriptRoot 'build\runtime-tests'
New-Item -ItemType Directory -Force -Path $runtime | Out-Null
$runtimeSources = @(Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot 'tests\runtime') -Recurse -Filter '*.java' | ForEach-Object FullName)
& javac --release 17 -encoding UTF-8 -cp $testClasspath -d $runtime @runtimeSources
if ($LASTEXITCODE -ne 0) { throw 'Runtime test compilation failed' }
& java -cp "$runtime;$testClasspath;$(Join-Path $PSScriptRoot 'resources')" RuntimeTest $CleanHotBar
if ($LASTEXITCODE -ne 0) { throw 'Runtime tests failed' }
$workshop = Split-Path (Split-Path (Split-Path $CleanHotBar))
& javac --release 17 -encoding UTF-8 -cp $testClasspath -d $tests (Join-Path $PSScriptRoot 'tests\ModReviewTest.java')
if ($LASTEXITCODE -ne 0) { throw 'Mod review test compilation failed' }
& java -cp "$testClasspath;$tests;$(Join-Path $PSScriptRoot 'resources')" ModReviewTest $workshop
if ($LASTEXITCODE -ne 0) { throw 'Mod review tests failed' }

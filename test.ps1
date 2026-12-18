#requires -Version 7.0
param([string]$Jdk = $env:JAVA_HOME)
$ErrorActionPreference = 'Stop'
if (!$Jdk) {
    $cacheFile = Join-Path $PSScriptRoot 'toolcache.local'
    $cache = if (Test-Path -LiteralPath $cacheFile -PathType Leaf) {
        (Get-Content -LiteralPath $cacheFile -Raw).Trim()
    } else { Join-Path $PSScriptRoot 'build-tools-local' }
    $Jdk = Join-Path $cache 'jdk\jdk-17.0.21.1+2'
}
Push-Location -LiteralPath $PSScriptRoot
try {
    $dest = 'out\test-' + [Guid]::NewGuid().ToString('N').Substring(0,10)
    New-Item -ItemType Directory -Path $dest | Out-Null
    $app='app\src\main\java\dev\ben\island'
    $suite=@('LayoutTest','IslandClockTest','PanelPolicyTest','RingGeometryTest','IslandRotationTest','MergedLayoutTest','PillWidthTest','OverlayRecoveryTest','ScenePolicyTest','HomeDetectorTest','NoticePreviewTest')
    $sources=$suite | ForEach-Object { "tests\$_.java" }
    & "$Jdk\bin\javac.exe" -encoding UTF-8 -d $dest "$app\LayoutModel.java" "$app\IslandClock.java" "$app\PanelPolicy.java" "$app\RingGeometry.java" "$app\IslandRotation.java" "$app\MergedLayout.java" "$app\PillWidth.java" "$app\OverlayRecovery.java" "$app\ScenePolicy.java" "$app\HomeDetector.java" "$app\NoticePreview.java" @sources
    if($LASTEXITCODE -ne 0){ throw 'Failed to compile tests' }
    foreach($test in $suite){
        & "$Jdk\bin\java.exe" -ea -cp $dest "dev.ben.island.$test"
        if($LASTEXITCODE -ne 0){ throw "$test failed" }
        Write-Host "$test OK"
    }
} finally { Pop-Location }

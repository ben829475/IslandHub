#requires -Version 7.0
<#
  Run with pwsh -File .\build.ps1 on Windows, with JDK 17 and Android SDK 35.
  Keep private\ backed up locally. Its key is required to sign future updates.
#>
param(
    [string] $Jdk = $env:JAVA_HOME,
    [string] $Sdk = $env:ANDROID_HOME,
    [string] $BuildToolsVersion = '35.0.0'
)
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest

function Invoke-IslandBuildTool([string] $Program, [string[]] $Arguments) {
    & $Program @Arguments
    if ($LASTEXITCODE -ne 0) {
        throw "$([IO.Path]::GetFileName($Program)) failed with exit code $LASTEXITCODE."
    }
}

# Resolve only the existing JDK, Android platform and Google build tools in the
# optional local cache. SDK inputs are read-only. All outputs stay in IslandHub.
$cacheFile = Join-Path $PSScriptRoot 'toolcache.local'
$cache = if (Test-Path -LiteralPath $cacheFile -PathType Leaf) {
    (Get-Content -LiteralPath $cacheFile -Raw).Trim()
} else { Join-Path $PSScriptRoot 'build-tools-local' }
if (!$Jdk) { $Jdk = Join-Path $cache 'jdk\jdk-17.0.21.1+2' }
if (!$Sdk) { $Sdk = $env:ANDROID_SDK_ROOT }
if ($Sdk) {
    $tools = Join-Path $Sdk "build-tools\$BuildToolsVersion"
    $platform = Join-Path $Sdk 'platforms\android-35\android.jar'
} else {
    $tools = Join-Path $cache 'build\android-15'
    $platform = Join-Path $cache 'platform\android-35\android.jar'
}
$java = Join-Path $Jdk 'bin\java.exe'
$javac = Join-Path $Jdk 'bin\javac.exe'
$jar = Join-Path $Jdk 'bin\jar.exe'
$keytool = Join-Path $Jdk 'bin\keytool.exe'
$aapt2 = Join-Path $tools 'aapt2.exe'
$aapt = Join-Path $tools 'aapt.exe'
$zipalign = Join-Path $tools 'zipalign.exe'
$d8 = Join-Path $tools 'lib\d8.jar'
$apksigner = Join-Path $tools 'lib\apksigner.jar'
$lambdas = Join-Path $tools 'core-lambda-stubs.jar'
foreach ($inputFile in @($java, $javac, $jar, $keytool, $aapt2, $aapt,
                         $zipalign, $d8, $apksigner, $lambdas, $platform)) {
    if (!(Test-Path -LiteralPath $inputFile -PathType Leaf)) {
        throw "Missing $inputFile. Set JAVA_HOME and ANDROID_HOME or pass -Jdk and -Sdk."
    }
}

Push-Location -LiteralPath $PSScriptRoot
try {
    # Short, relative paths keep native command lines compatible with Unicode project roots.
    $run = 'out\' + (Get-Date -Format 'yyyyMMdd-HHmmss') + '-' + [guid]::NewGuid().ToString('N').Substring(0,8)
    foreach ($dir in @('generated','classes','dex','tmp')) {
        [void][IO.Directory]::CreateDirectory((Join-Path $PSScriptRoot "$run\$dir"))
    }
    $tmp = Join-Path $PSScriptRoot "$run\tmp"
    $vm = @("-Djava.io.tmpdir=$tmp", '-Dfile.encoding=UTF-8', '-XX:-UsePerfData')
    $jdkOpts = @($vm | ForEach-Object { "-J$_" })
    $source = 'app\src\main'
    $apk = 'IslandHub-1.8.apk'
    Write-Host "Building in $run"
    Invoke-IslandBuildTool $aapt2 @('compile','--dir',"$source\res",'-o',"$run\res.zip")
    Invoke-IslandBuildTool $aapt2 @('link','-o',"$run\unsigned.apk",'-I',
        (Resolve-Path -LiteralPath $platform -Relative),'--manifest',"$source\AndroidManifest.xml",
        '--java',"$run\generated",'-A',"$source\assets",'-0','arsc',"$run\res.zip")

    $sources = @(Get-ChildItem -LiteralPath "$source\java","$run\generated" -Recurse -File -Filter '*.java' |
        Sort-Object FullName | ForEach-Object { Resolve-Path -LiteralPath $_.FullName -Relative })
    Invoke-IslandBuildTool $javac ($jdkOpts + @('-encoding','UTF-8','-source','8','-target','8',
        '-bootclasspath',"$platform;$lambdas",'-classpath',"$run\classes",'-proc:none','-g:none',
        '-d',"$run\classes") + $sources)
    Invoke-IslandBuildTool $jar ($jdkOpts + @('--create','--file',"$run\classes.jar",'-C',"$run\classes",'.'))
    Invoke-IslandBuildTool $java ($vm + @('-cp',$d8,'com.android.tools.r8.D8','--release',
        '--min-api','29','--lib',$platform,'--output',"$run\dex","$run\classes.jar"))

    $dexFiles = @(Get-ChildItem -LiteralPath "$run\dex" -Filter 'classes*.dex' -File)
    if (!$dexFiles.Count) { throw 'D8 did not produce any DEX files.' }
    $zip = [IO.Compression.ZipFile]::Open((Join-Path $PSScriptRoot "$run\unsigned.apk"), 'Update')
    try {
        foreach ($dex in $dexFiles) {
            [void][IO.Compression.ZipFileExtensions]::CreateEntryFromFile(
                $zip, $dex.FullName, $dex.Name, [IO.Compression.CompressionLevel]::Optimal)
        }
    } finally {
        $zip.Dispose()
    }
    Invoke-IslandBuildTool $zipalign @('4',"$run\unsigned.apk","$run\aligned.apk")

    $secrets = Join-Path $PSScriptRoot 'private'
    [void][IO.Directory]::CreateDirectory($secrets)
    $keyFile = Join-Path $secrets 'islandhub.p12'
    $passwordFile = Join-Path $secrets 'islandhub.pass'
    if ((Test-Path -LiteralPath $keyFile) -ne (Test-Path -LiteralPath $passwordFile)) {
        throw 'Incomplete signing files. Restore the missing file in private before rebuilding.'
    }
    if (!(Test-Path -LiteralPath $keyFile)) {
        # Every invocation uses file-based passwords. No secrets in command arguments or logs.
        $bytes = [byte[]]::new(32)
        $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
        try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
        $stream = [IO.File]::Open($passwordFile, [IO.FileMode]::CreateNew, [IO.FileAccess]::Write)
        try {
            $token = [Text.Encoding]::ASCII.GetBytes([Convert]::ToBase64String($bytes))
            $stream.Write($token, 0, $token.Length)
        } finally {
            $stream.Dispose()
            [Array]::Clear($bytes, 0, $bytes.Length)
            [Array]::Clear($token, 0, $token.Length)
        }
        Invoke-IslandBuildTool $keytool ($jdkOpts + @('-genkeypair','-noprompt','-alias','islandhub',
            '-keyalg','RSA','-keysize','3072','-validity','10950','-dname','CN=IslandHub',
            '-storetype','PKCS12','-keystore',$keyFile,'-storepass:file',$passwordFile,
            '-keypass:file',$passwordFile))
    }
    Invoke-IslandBuildTool $java ($vm + @('-jar',$apksigner,'sign','--ks',$keyFile,
        '--ks-key-alias','islandhub','--ks-pass',"file:$passwordFile",
        '--v4-signing-enabled','false','--out',"$run\$apk","$run\aligned.apk"))
    Invoke-IslandBuildTool $java ($vm + @('-jar',$apksigner,'verify','--verbose','--print-certs',"$run\$apk"))
    Invoke-IslandBuildTool $zipalign @('-c','4',"$run\$apk")
    Write-Host 'ZIP alignment verified.'
    $badging = Invoke-IslandBuildTool $aapt @('dump','badging',"$run\$apk")
    $badging | Where-Object { $_ -match '^(package|sdkVersion|targetSdkVersion|application-label|launchable-activity|uses-permission):' }
    if (!($badging -match "^package: name='dev.ben.island'") -or
        !($badging -match "^launchable-activity: name='dev.ben.island.Home'")) {
        throw 'Unexpected package or launcher activity.'
    }
    Copy-Item -LiteralPath "$run\$apk" -Destination (Join-Path $PSScriptRoot $apk) -Force
    $hash = Get-FileHash -Algorithm SHA256 -LiteralPath $apk
    Write-Host $hash.Path
    Write-Host "SHA256 $($hash.Hash)"
} finally {
    Pop-Location
}

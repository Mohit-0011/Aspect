param([switch]$Unsigned)

$ErrorActionPreference = 'Stop'

$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } elseif ($env:ANDROID_SDK_ROOT) { $env:ANDROID_SDK_ROOT } else { 'C:\Android\Sdk' }
$bt = "$sdk\build-tools\34.0.0"
$androidJar = "$sdk\platforms\android-34\android.jar"
$aapt2 = "$bt\aapt2.exe"
$d8 = "$bt\d8.bat"
$zipalign = "$bt\zipalign.exe"
$apksigner = "$bt\apksigner.bat"

$build = "$root\build"
$gen = "$build\gen"
$classes = "$build\classes"
$dexDir = "$build\dex"
$testClasses = "$build\test-classes"
$out = "$root\out"
$ks = "$root\aspect.jks"

if (-not $Unsigned -and -not (Test-Path $ks)) {
    throw "Missing keystore at $ks"
}
if (-not $Unsigned -and [string]::IsNullOrWhiteSpace($env:ASPECT_KS_PASS)) {
    throw "Set ASPECT_KS_PASS environment variable to the keystore password."
}

Write-Host '[1/6] Running CoreUnitTests...'
Remove-Item $testClasses -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force -Path $testClasses, $out | Out-Null
$pureSrc = @(
    "$root\src\app\aspect\local\Clip.java",
    "$root\src\app\aspect\local\FeedStore.java",
    "$root\src\app\aspect\local\PlaybackStats.java",
    "$root\src\app\aspect\local\CodecSelector.java",
    "$root\src\app\aspect\local\Spring.java",
    "$root\src\app\aspect\local\SubtitleParser.java",
    "$root\tests\CoreUnitTests.java"
)
& javac -encoding UTF-8 --release 11 -cp $androidJar -d $testClasses $pureSrc
if ($LASTEXITCODE -ne 0) { throw "Unit test compile failed" }
& java -cp "$testClasses;$androidJar" CoreUnitTests
if ($LASTEXITCODE -ne 0) { throw "CoreUnitTests failed" }

Write-Host '[2/6] Compiling resources with aapt2...'
Remove-Item $build\res.zip, $build\base.apk, $build\aligned.apk, $build\classes.jar, $gen, $classes, $dexDir -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force -Path $gen, $classes, $dexDir | Out-Null
& $aapt2 compile --dir "$root\res" -o "$build\res.zip"
if ($LASTEXITCODE -ne 0) { throw "aapt2 compile failed" }
& $aapt2 link -I $androidJar --manifest "$root\AndroidManifest.xml" --java $gen -o "$build\base.apk" "$build\res.zip"
if ($LASTEXITCODE -ne 0) { throw "aapt2 link failed" }

Write-Host '[3/6] Compiling Java sources...'
$srcFiles = Get-ChildItem -Path "$root\src", $gen -Filter '*.java' -Recurse | ForEach-Object { $_.FullName }
& javac -encoding UTF-8 --release 11 -Xlint:deprecation -cp $androidJar -d $classes $srcFiles
if ($LASTEXITCODE -ne 0) { throw "javac failed" }

Write-Host '[4/6] Dexing with d8...'
& jar cf "$build\classes.jar" -C $classes .
if ($LASTEXITCODE -ne 0) { throw "jar failed" }
& $d8 --min-api 26 --lib $androidJar --output $dexDir "$build\classes.jar"
if ($LASTEXITCODE -ne 0) { throw "d8 failed" }

Write-Host '[5/6] Packaging classes.dex, assets & zipalign...'
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [System.IO.Compression.ZipFile]::Open("$build\base.apk", [System.IO.Compression.ZipArchiveMode]::Update)
$existing = $zip.GetEntry('classes.dex')
if ($existing) { $existing.Delete() }
[System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip, "$dexDir\classes.dex", 'classes.dex', [System.IO.Compression.CompressionLevel]::Optimal) | Out-Null
Get-ChildItem -Path "$root\assets\samples" -Filter '*.mp4' -File | ForEach-Object {
    $entryName = "assets/samples/$($_.Name)"
    $old = $zip.GetEntry($entryName)
    if ($old) { $old.Delete() }
    [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip, $_.FullName, $entryName, [System.IO.Compression.CompressionLevel]::NoCompression) | Out-Null
}
$zip.Dispose()

& $zipalign -f -p 4 "$build\base.apk" "$build\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw "zipalign failed" }

if ($Unsigned) {
    Copy-Item -LiteralPath "$build\aligned.apk" -Destination "$out\Aspect-unsigned.apk" -Force
    Write-Host '[6/6] Created out\Aspect-unsigned.apk for verification or signing by a distributor.'
    return
}

Write-Host '[6/6] Signing APK with apksigner...'
$finalApk = "$out\Aspect.apk"
& $apksigner sign --ks $ks --ks-key-alias aspect --ks-pass env:ASPECT_KS_PASS --key-pass env:ASPECT_KS_PASS --out $finalApk "$build\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw "apksigner failed" }
& $apksigner verify --print-certs $finalApk
if ($LASTEXITCODE -ne 0) { throw "apksigner verify failed" }

$sizeMB = [Math]::Round((Get-Item $finalApk).Length / 1MB, 2)
Write-Host "BUILD SUCCESS: $finalApk ($sizeMB MB)"

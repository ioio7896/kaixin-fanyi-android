param([switch]$ReplayOnly)
$ErrorActionPreference='Stop'
$tools="$env:ANDROID_HOME\build-tools\36.0.0"
$jar="$env:ANDROID_HOME\platforms\android-36\android.jar"
$dir=if ($ReplayOnly) {'.cxx/replay-test'} else {'.cxx/device-test'}
New-Item -ItemType Directory -Force $dir | Out-Null
New-Item -ItemType Directory -Force "$dir/assets" | Out-Null
if (!$ReplayOnly) {Copy-Item sensevoice-int8.tar.bz2,zipformer-zh-en-int8.zip "$dir/assets" -Force}
foreach ($i in 0..3) {
    $wav=".cxx/zipformer/$i.wav"
    if (Test-Path $wav) {Copy-Item $wav "$dir/assets" -Force}
}
javac --release 8 -encoding UTF-8 -cp $jar -d $dir scripts/device-test/Verify.java
if ($LASTEXITCODE) {throw 'javac'}
& "$tools\d8.bat" --min-api 28 --lib $jar --output $dir "$dir/com/localtranslate/hymt2/devicetest/Verify.class"
if ($LASTEXITCODE) {throw 'd8'}
& "$tools\aapt.exe" package -f -0 bz2 -0 zip -A "$dir/assets" -M scripts/device-test/AndroidManifest.xml -I $jar -F "$dir/test.apk"
Push-Location $dir
try {
 & "$tools\aapt.exe" add test.apk classes.dex
 & "$tools\apksigner.bat" sign --ks "$HOME\.android\debug.keystore" test.apk
 adb install -r test.apk
} finally {Pop-Location}

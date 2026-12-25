$ErrorActionPreference='Stop'
$remote='/data/local/tmp/hy2verify'
$tools="$env:ANDROID_HOME\build-tools\36.0.0"
$lib=(Get-ChildItem app/build/intermediates/cxx/RelWithDebInfo -Recurse -Filter libhymt2_dot.so | Sort-Object LastWriteTime -Descending | Select-Object -First 1).DirectoryName
New-Item -ItemType Directory -Force .cxx | Out-Null
javac --release 8 -encoding UTF-8 -d .cxx scripts/NativeLlamaEngine.java
$classes=(Get-ChildItem .cxx/com/localtranslate/hymt2/*.class).FullName
& "$tools\d8.bat" --min-api 28 --output .cxx @classes
adb shell mkdir -p $remote
adb shell "if [ -e $remote/classes.dex ]; then chmod 644 $remote/classes.dex; fi"
adb push .cxx/classes.dex scripts/cases.tsv $remote/
adb push "$lib/libc++_shared.so" "$remote/libc++_shared.so"
foreach($name in 'libhymt2_dot.so','libhymt2_android.so'){
 & "$env:ANDROID_HOME\ndk\27.2.12479018\toolchains\llvm\prebuilt\windows-x86_64\bin\llvm-strip.exe" -o ".cxx/$name" "$lib/$name"
 adb push ".cxx/$name" $remote/
}
adb shell chmod 444 $remote/classes.dex

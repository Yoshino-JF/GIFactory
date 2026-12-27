#requires -Version 7.3
param([string]$Sdk=$env:ANDROID_HOME)
$ErrorActionPreference='Stop'
$PSNativeCommandUseErrorActionPreference=$true
Set-Location $PSScriptRoot
$bt="$Sdk/build-tools/37.0.0"
$jar="$Sdk/platforms/android-37.0/android.jar"
function Get-Dependency($name,$url,$hash) {
 if (!(Test-Path $name)) {curl.exe -fsSL "https://repo.maven.apache.org/maven2/$url" -o $name}
 if ((Get-FileHash $name).Hash -ne $hash) {throw "Unexpected file: $name"}
}
Get-Dependency kit.aar com/antonkarpenko/ffmpeg-kit-min/3.0.1/ffmpeg-kit-min-3.0.1.aar 46415DD0CF2301B369F152CB0EBB741D0A2BCB7775D2D85E64C31238653474A3
Get-Dependency kotlin.jar org/jetbrains/kotlin/kotlin-stdlib/1.8.22/kotlin-stdlib-1.8.22.jar 03A5C3965CC37051128E64E46748E394B6BD4C97FA81C6DE6FC72BFD44E3421B
tar -xf kit.aar classes.jar LICENSES jni
New-Item -Force -ItemType Directory out/classes,out/assets,out/lib | Out-Null
Copy-Item LICENSES out/assets -Recurse -Force
Copy-Item jni/* out/lib -Recurse -Force
& "$bt/aapt.exe" package -f -M manifest/AndroidManifest.xml -S res -A out/assets -I $jar -F out/raw.apk
javac --release 11 -encoding UTF-8 -classpath "$jar;classes.jar;kotlin.jar" -d out/classes src/Main.java
jar cf out/app.jar -C out/classes .
& "$bt/d8.bat" --min-api 29 --lib $jar --output out out/app.jar classes.jar kotlin.jar
Push-Location out
try {
 $files=Get-ChildItem lib -Recurse -Filter *.so | ForEach-Object {[IO.Path]::GetRelativePath($PWD.Path,$_.FullName).Replace('\','/')}
 & "$bt/aapt.exe" add raw.apk classes.dex @files | Out-Null
 & "$bt/zipalign.exe" -f -P 16 4 raw.apk aligned.apk
} finally {Pop-Location}
if (!(Test-Path test.jks)) {keytool -genkeypair -keystore test.jks -alias clipgif -keyalg RSA -validity 9000 -dname "CN=ClipGif Local Test" -storepass android -keypass android}
& "$bt/apksigner.bat" sign --ks test.jks --ks-pass pass:android --out GIFactory.apk out/aligned.apk
& "$bt/apksigner.bat" verify --verbose GIFactory.apk

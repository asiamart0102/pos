$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$root = (Resolve-Path ..\.build).Path
$env:JAVA_HOME = (Get-ChildItem "$root\jdk" -Directory)[0].FullName
$bin = "$env:JAVA_HOME\bin"
$tools = "$root\tools\android-15"
$api = "$root\sdk\android-35\android.jar"
$sdk = (Get-ChildItem "$root\android\libs\iminPrinter*.jar")[0].FullName
$out = "$root\run-$([guid]::NewGuid().ToString('N'))"
New-Item -ItemType Directory "$out\classes" | Out-Null
function Invoke-BuildStep($path) {
  & $path @args
  if ($LASTEXITCODE -ne 0) { throw "Failed $path" }
}
Invoke-BuildStep "$bin\javac.exe" -encoding UTF-8 -source 8 -target 8 -classpath $sdk -bootclasspath "$api;$tools\core-lambda-stubs.jar" -d "$out\classes" (Get-ChildItem src\*.java).FullName
Invoke-BuildStep "$bin\jar.exe" cf "$out\code.jar" -C "$out\classes" .
Invoke-BuildStep "$bin\java.exe" -cp "$tools\lib\d8.jar" com.android.tools.r8.D8 --min-api 23 --lib $api --output $out "$out\code.jar" $sdk
New-Item -ItemType Directory "$out\res\drawable-xxxhdpi" | Out-Null
Copy-Item ui\AsiaMinimart.png "$out\res\drawable-xxxhdpi\logo.png"
New-Item -ItemType Directory "$out\res\drawable-nodpi" | Out-Null
Copy-Item ui\AsiaShop.webp "$out\res\drawable-nodpi\shopfront.webp"
Invoke-BuildStep "$tools\aapt2.exe" compile --dir "$out\res" -o "$out\res.zip"
Invoke-BuildStep "$tools\aapt2.exe" link -I $api --manifest AndroidManifest.xml -o "$out\raw.apk" "$out\res.zip"
Invoke-BuildStep "$bin\jar.exe" uf "$out\raw.apk" -C $out classes.dex
Invoke-BuildStep "$tools\zipalign.exe" -f 4 "$out\raw.apk" "$out\aligned.apk"
$key = "$root\register.jks"
$secret = "$root\key.txt"
if (!(Test-Path $key)) {
  [IO.File]::WriteAllText($secret, [guid]::NewGuid().ToString("N"))
  Invoke-BuildStep "$bin\keytool.exe" -genkeypair -keystore $key "-storepass:file" $secret -alias minimart -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=Asia Minimart"
}
Invoke-BuildStep "$bin\java.exe" -jar "$tools\lib\apksigner.jar" sign --ks $key --ks-pass "file:$secret" --out AsiaMinimart.apk "$out\aligned.apk"
Invoke-BuildStep "$bin\java.exe" -jar "$tools\lib\apksigner.jar" verify --verbose AsiaMinimart.apk


$ErrorActionPreference='Stop'
Push-Location (Resolve-Path "$PSScriptRoot\..\..")
try {
    $ErrorActionPreference='Stop'
    $bin=(Get-ChildItem .build\jdk -Directory)[0].FullName+'\bin'
    $cp=".build\android-all-14-robolectric-10818077.jar;.build\robo\*;.build\android\libs\*"
    & "$bin\javac.exe" -proc:none -encoding UTF-8 -cp $cp -d .build\jtests (Get-ChildItem minimart/src/*.java).FullName minimart/native-test/NativeTest.java
    if($LASTEXITCODE -ne 0){exit 1}
    & "$bin\java.exe" -Xmx700m "-Drobolectric.offline=true" "-Drobolectric.usePreinstrumentedJars=false" "-Drobolectric.dependency.dir=$pwd\.build" -cp ".build\jtests;$cp" org.junit.runner.JUnitCore sg.asiaminimart.pos.NativeTest
    if($LASTEXITCODE -ne 0){throw 'Native UI tests failed'}
} finally {
    Pop-Location
}

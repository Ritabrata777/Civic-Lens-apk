param([switch]$Offline, [string]$Keystore, [string]$Alias="civiclens")
$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot
function Invoke-Checked([string]$program, [string[]]$parameters) {
    & $program @parameters
    if ($LASTEXITCODE -ne 0) { throw "$program failed with exit code $LASTEXITCODE" }
}
if (!$env:ANDROID_HOME -or !$env:JAVA_HOME) { throw "Set ANDROID_HOME and JAVA_HOME" }
$env:Path="$env:JAVA_HOME\bin;$env:Path"
$tools="$env:ANDROID_HOME\build-tools\36.0.0"
$android="$env:ANDROID_HOME\platforms\android-36\android.jar"
$ndk="$env:ANDROID_HOME\ndk\28.2.13676358\toolchains\llvm\prebuilt\windows-x86_64\bin"
$env:CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$ndk\aarch64-linux-android26-clang.cmd"
$options=@("--locked")
if ($Offline) { $options+="--offline" }
Invoke-Checked cargo (@("test")+$options)
Invoke-Checked cargo (@("build","--release","--target","aarch64-linux-android")+$options)

$work="out\$(New-Guid)"
$lib="$work\lib\arm64-v8a"
New-Item -Force -ItemType Directory -Path $lib,"$work\classes","$work\res\drawable-nodpi" | Out-Null
Copy-Item "target\aarch64-linux-android\release\libciviclens.so" $lib
Copy-Item "assets\logo.png" "$work\res\drawable-nodpi\icon.png"
Invoke-Checked "$tools\aapt2.exe" @("compile","--dir","$work\res","-o","$work\res.zip")
Invoke-Checked "$tools\aapt2.exe" @("link","-I",$android,"--manifest","AndroidManifest.xml","-o","$work\base.apk","$work\res.zip")
Invoke-Checked javac (@("--release","8","-encoding","UTF-8","-cp",$android,"-d","$work\classes")+(Get-ChildItem java\*.java).FullName)
Invoke-Checked jar @("cf","$work\code.jar","-C","$work\classes",".")
Invoke-Checked java @("-cp","$tools\lib\d8.jar","com.android.tools.r8.D8","--release","--min-api","26","--lib",$android,"--output",$work,"$work\code.jar")
Invoke-Checked jar @("uf","$work\base.apk","-C",$work,"classes.dex","-C",$work,"lib")
Invoke-Checked "$tools\zipalign.exe" @("-P","16","-f","4","$work\base.apk","$work\aligned.apk")

$signer="$tools\lib\apksigner.jar"
$signOptions=@()
if (!$Keystore) {
    $Keystore="out\debug.keystore"
    $Alias="androiddebugkey"
    if (!(Test-Path $Keystore)) {
        Invoke-Checked keytool @("-genkeypair","-keystore",$Keystore,"-alias",$Alias,"-keyalg","RSA","-keysize","2048","-validity","10000","-storepass","android","-keypass","android","-dname","CN=Android Debug,O=Android,C=US")
    }
    $signOptions=@("--ks-pass","pass:android")
}
$apk="out\CivicLens.apk"
Invoke-Checked java (@("-jar",$signer,"sign","--ks",$Keystore,"--ks-key-alias",$Alias)+$signOptions+@("--out",$apk,"$work\aligned.apk"))
Invoke-Checked java @("-jar",$signer,"verify","--verbose",$apk)
Invoke-Checked "$tools\zipalign.exe" @("-c","-P","16","4",$apk)
Get-FileHash $apk

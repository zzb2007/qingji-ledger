param(
    [string]$KeystorePath = $env:QINGJI_KEYSTORE_PATH,
    [string]$KeyAlias = $(if ($env:QINGJI_KEY_ALIAS) { $env:QINGJI_KEY_ALIAS } else { 'qingji' }),
    [string]$KeystorePass = $env:QINGJI_KS_PASS,
    [string]$KeyPass = $env:QINGJI_KEY_PASS
)

$ErrorActionPreference = 'Stop'

$projectRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
$workspaceRoot = Split-Path -Parent $projectRoot
$toolchainRoot = Join-Path $workspaceRoot '.android-toolchain'

$jdkHome = Join-Path $toolchainRoot 'jdk-17'
$sdkHome = Join-Path $toolchainRoot 'android-sdk'
$buildTools = Join-Path $sdkHome 'build-tools\35.0.0'
$platformJar = Join-Path $sdkHome 'platforms\android-35\android.jar'
$keystore = if ($KeystorePath) { $KeystorePath } else { Join-Path $toolchainRoot 'qingji-debug.jks' }
$outputApk = Join-Path $workspaceRoot '轻记账-1.8.1.apk'

if (-not $KeystorePass) {
    throw "请通过参数 -KeystorePass 或环境变量 QINGJI_KS_PASS 提供签名密钥库口令。"
}
$effectiveKeyPass = if ($KeyPass) { $KeyPass } else { $KeystorePass }

$env:JAVA_HOME = $jdkHome
$env:PATH = "$(Join-Path $jdkHome 'bin');$buildTools;$env:PATH"

$aapt2 = Join-Path $buildTools 'aapt2.exe'
$javac = Join-Path $jdkHome 'bin\javac.exe'
$d8 = Join-Path $buildTools 'd8.bat'
$zipalign = Join-Path $buildTools 'zipalign.exe'
$apksigner = Join-Path $buildTools 'apksigner.bat'

if (-not (Test-Path $aapt2)) { throw "Missing aapt2: $aapt2" }
if (-not (Test-Path $platformJar)) { throw "Missing android.jar: $platformJar" }
if (-not (Test-Path $keystore)) { throw "Missing keystore: $keystore" }

# 使用纯 ASCII 临时目录执行编译，避免部分 Android 工具链对中文路径兼容性问题
$work = Join-Path $env:TEMP 'qingji-ledger-build'
if (Test-Path $work) { Remove-Item -Recurse -Force $work }
New-Item -ItemType Directory -Force -Path $work | Out-Null

$srcCopy = Join-Path $work 'src'
Copy-Item -Recurse -Force (Join-Path $projectRoot 'app\src\main') $srcCopy
$asciiAndroidJar = Join-Path $work 'android.jar'
$asciiKeystore = Join-Path $work 'qingji-debug.jks'
Copy-Item -Force $platformJar $asciiAndroidJar
Copy-Item -Force $keystore $asciiKeystore

$resZip = Join-Path $work 'res.zip'
$genDir = Join-Path $work 'gen'
$classesDir = Join-Path $work 'classes'
$dexDir = Join-Path $work 'dex'
$unsignedApk = Join-Path $work 'unsigned.apk'
$alignedApk = Join-Path $work 'aligned.apk'
$signedApk = Join-Path $work 'signed.apk'
New-Item -ItemType Directory -Force -Path $genDir, $classesDir, $dexDir | Out-Null

Write-Output '[1/6] aapt2 compile...'
& $aapt2 compile --dir (Join-Path $srcCopy 'res') -o $resZip
if ($LASTEXITCODE -ne 0) { throw "aapt2 compile failed ($LASTEXITCODE)" }

Write-Output '[2/6] aapt2 link...'
& $aapt2 link `
    -o $unsignedApk `
    --manifest (Join-Path $srcCopy 'AndroidManifest.xml') `
    -I $asciiAndroidJar `
    --java $genDir `
    -R $resZip `
    --auto-add-overlay `
    --min-sdk-version 26 `
    --target-sdk-version 35 `
    --version-code 10 `
    --version-name '1.8.1'
if ($LASTEXITCODE -ne 0) { throw "aapt2 link failed ($LASTEXITCODE)" }

Write-Output '[3/6] javac compile...'
$javaFiles = @(Get-ChildItem -Path $genDir -Filter '*.java' -Recurse | ForEach-Object { $_.FullName }) +
             @(Get-ChildItem -Path (Join-Path $srcCopy 'java') -Filter '*.java' -Recurse | ForEach-Object { $_.FullName })
& $javac --release 11 -encoding UTF-8 -cp $asciiAndroidJar -d $classesDir $javaFiles
if ($LASTEXITCODE -ne 0) { throw "javac failed ($LASTEXITCODE)" }

Write-Output '[4/6] d8 dex...'
$classFiles = Get-ChildItem -Path $classesDir -Filter '*.class' -Recurse | ForEach-Object { $_.FullName }
& $d8 --min-api 26 --lib $asciiAndroidJar --output $dexDir $classFiles
if ($LASTEXITCODE -ne 0) { throw "d8 failed ($LASTEXITCODE)" }

Write-Output '[5/6] package classes.dex & zipalign...'
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [System.IO.Compression.ZipFile]::Open($unsignedApk, [System.IO.Compression.ZipArchiveMode]::Update)
$dexEntry = $zip.CreateEntry('classes.dex', [System.IO.Compression.CompressionLevel]::Optimal)
$inStream = [System.IO.File]::OpenRead((Join-Path $dexDir 'classes.dex'))
$outStream = $dexEntry.Open()
$inStream.CopyTo($outStream)
$outStream.Dispose()
$inStream.Dispose()
$zip.Dispose()

& $zipalign -f -p 4 $unsignedApk $alignedApk
if ($LASTEXITCODE -ne 0) { throw "zipalign failed ($LASTEXITCODE)" }

Write-Output '[6/6] apksigner sign...'
& $apksigner sign `
    --ks $asciiKeystore `
    --ks-key-alias $KeyAlias `
    --ks-pass "pass:$KeystorePass" `
    --key-pass "pass:$effectiveKeyPass" `
    --out $signedApk `
    $alignedApk
if ($LASTEXITCODE -ne 0) { throw "apksigner sign failed ($LASTEXITCODE)" }

Copy-Item -Force $signedApk $outputApk
Write-Output "Build succeeded: $outputApk"

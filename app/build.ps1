# ============================================================
#  HTML Offline Compiler / HTML 离线编译 —— 构建脚本
#
#  用法（在仓库根目录执行）：
#    pwsh -File app/build.ps1 `
#         -Jdk        "C:\path\to\jdk-17" `
#         -BuildTools "C:\path\to\android-sdk\build-tools\34.0.0" `
#         -AndroidJar "C:\path\to\android-sdk\platforms\android-33\android.jar" `
#         -Keystore   "C:\path\to\release.keystore" `
#         -Alias      "release" `
#         -StorePass  "你的store密码" `
#         -KeyPass    "你的key密码"
#
#  也可以全部走环境变量，避免密码写进命令行历史：
#    JAVA_HOME / ANDROID_BUILD_TOOLS / ANDROID_JAR / APK_KEYSTORE /
#    APK_KS_ALIAS / APK_STORE_PASS / APK_KEY_PASS
#
#  产出：
#    app/assets/template.apk   运行时模板（未签名，构建时自动生成）
#    dist/<OutName>            主安装包
# ============================================================

param(
    [string]$Jdk        = $env:JAVA_HOME,
    [string]$BuildTools = $env:ANDROID_BUILD_TOOLS,
    [string]$AndroidJar = $env:ANDROID_JAR,
    [string]$Keystore   = $env:APK_KEYSTORE,
    [string]$Alias      = $(if ($env:APK_KS_ALIAS) { $env:APK_KS_ALIAS } else { 'release' }),
    [string]$StorePass  = $env:APK_STORE_PASS,
    [string]$KeyPass    = $env:APK_KEY_PASS,
    [string]$OutName    = 'html-offline-compiler-1.0.0.apk'
)

$ErrorActionPreference = 'Stop'

$root = Split-Path $PSScriptRoot -Parent

# ---------- 参数自检 ----------
if (-not $Jdk -or -not (Test-Path (Join-Path $Jdk 'bin\javac.exe'))) {
    throw 'JDK 无效。请用 -Jdk 传入 JDK 17 目录，或设置 JAVA_HOME。'
}
if (-not $BuildTools -or -not (Test-Path (Join-Path $BuildTools 'aapt2.exe'))) {
    throw 'build-tools 无效。请用 -BuildTools 传入包含 aapt2.exe 的目录，或设置 ANDROID_BUILD_TOOLS。'
}
if (-not $AndroidJar -or -not (Test-Path $AndroidJar)) {
    throw 'android.jar 无效。请用 -AndroidJar 传入平台 jar，或设置 ANDROID_JAR。'
}
if (-not $Keystore) { $Keystore = Join-Path $root 'keystore\release.keystore' }
if (-not (Test-Path $Keystore)) {
    throw "找不到签名文件：$Keystore`n请用 -Keystore 指定，或先生成：`n  keytool -genkeypair -v -keystore release.keystore -alias release -keyalg RSA -keysize 2048 -validity 10000"
}
if (-not $StorePass -or -not $KeyPass) {
    throw '缺少签名密码。请用 -StorePass / -KeyPass 传入，或设置 APK_STORE_PASS / APK_KEY_PASS。'
}

$env:JAVA_HOME = $Jdk
$env:PATH = "$Jdk\bin;$env:PATH"

function Normalize-Apk([string]$path) {
    # aapt2 在 Windows 上会把 assets 子目录写成反斜杠，这里统一改成 /
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $zip = [System.IO.Compression.ZipFile]::Open($path, 'Update')
    $needFix = @($zip.Entries | Where-Object { $_.FullName.Contains('\') })
    if ($needFix.Count -gt 0) {
        $tmp = "$path.tmp"
        if (Test-Path $tmp) { Remove-Item $tmp -Force }
        $out = [System.IO.Compression.ZipFile]::Open($tmp, 'Create')
        foreach ($e in $zip.Entries) {
            $name = $e.FullName.Replace('\', '/')
            # resources.arsc 等原本不压缩的条目必须保持 STORED，否则 Android 11+ 拒绝安装
            $stored = ($e.CompressedLength -eq $e.Length) -and ($e.Length -gt 0)
            $mode = if ($stored) { 'NoCompression' } else { 'Optimal' }
            $entry = $out.CreateEntry($name, $mode)
            if ($e.Length -gt 0) {
                $src = $e.Open(); $dst = $entry.Open()
                $src.CopyTo($dst); $dst.Dispose(); $src.Dispose()
            }
        }
        $out.Dispose()
        $zip.Dispose()
        Move-Item $tmp $path -Force
    } else {
        $zip.Dispose()
    }
}

function Add-ZipFile([string]$zipPath, [string]$filePath, [string]$entryName) {
    $zip = [System.IO.Compression.ZipFile]::Open($zipPath, 'Update')
    $old = $zip.Entries | Where-Object { $_.FullName -eq $entryName }
    if ($old) { $old.Delete() }
    [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile(
        $zip, $filePath, $entryName, 'Optimal') | Out-Null
    $zip.Dispose()
}

function Build-Apk([string]$ProjRoot, [string]$Name) {
    $build = "$root\build\$Name"
    if (Test-Path $build) { Remove-Item $build -Recurse -Force }
    New-Item -ItemType Directory -Force -Path "$build\classes", "$build\dex", "$build\gen" | Out-Null

    Write-Host "[$Name] 1/6 编译资源"
    & "$BuildTools\aapt2.exe" compile --dir "$ProjRoot\res" -o "$build\res.zip"
    if ($LASTEXITCODE -ne 0) { throw 'aapt2 compile 失败' }

    Write-Host "[$Name] 2/6 链接资源"
    $linkArgs = @('link', '-o', "$build\base.apk", '-I', $AndroidJar,
        '--manifest', "$ProjRoot\AndroidManifest.xml", '-R', "$build\res.zip",
        '--java', "$build\gen", '--auto-add-overlay')
    if (Test-Path "$ProjRoot\assets") {
        $linkArgs += @('-A', "$ProjRoot\assets")
    }
    & "$BuildTools\aapt2.exe" @linkArgs
    if ($LASTEXITCODE -ne 0) { throw 'aapt2 link 失败' }

    Write-Host "[$Name] 3/6 编译 Java"
    $sources = @(Get-ChildItem -Path "$ProjRoot\src", "$build\gen" -Recurse -Filter *.java |
        Select-Object -ExpandProperty FullName)
    & "$Jdk\bin\javac.exe" -encoding UTF-8 -nowarn -source 8 -target 8 `
        -classpath $AndroidJar -d "$build\classes" $sources
    if ($LASTEXITCODE -ne 0) { throw 'javac 失败' }

    Write-Host "[$Name] 4/6 转 dex"
    $classes = @(Get-ChildItem -Path "$build\classes" -Recurse -Filter *.class |
        Select-Object -ExpandProperty FullName)
    & "$BuildTools\d8.bat" --release --lib $AndroidJar --min-api 21 --output "$build\dex" $classes
    if ($LASTEXITCODE -ne 0) { throw 'd8 失败' }

    Write-Host "[$Name] 5/6 打包"
    Copy-Item "$build\base.apk" "$build\unsigned.apk" -Force
    Add-ZipFile "$build\unsigned.apk" "$build\dex\classes.dex" 'classes.dex'
    Normalize-Apk "$build\unsigned.apk"

    return "$build\unsigned.apk"
}

function Sign-Apk([string]$src, [string]$outFile) {
    $dir = Split-Path $src -Parent
    & "$BuildTools\zipalign.exe" -f 4 $src "$dir\aligned.apk"
    if ($LASTEXITCODE -ne 0) { throw 'zipalign 失败' }
    if (Test-Path $outFile) { Remove-Item $outFile -Force }
    & "$BuildTools\apksigner.bat" sign --ks $Keystore --ks-pass "pass:$StorePass" `
        --key-pass "pass:$KeyPass" --ks-key-alias $Alias --min-sdk-version 21 `
        --out $outFile "$dir\aligned.apk"
    if ($LASTEXITCODE -ne 0) { throw 'apksigner 失败' }
}

# 1) 运行时模板（未签名，塞进主体 assets）
Write-Host '[template] 构建运行时模板'
$tpl = Build-Apk "$root\app\template" 'template'
Copy-Item $tpl "$root\app\assets\template.apk" -Force
Write-Host "[template] 完成（未签名）$root\app\assets\template.apk"

# 2) 主体
Write-Host '[app] 构建主体'
$app = Build-Apk "$root\app" 'app'
$dist = "$root\dist"
New-Item -ItemType Directory -Force -Path $dist | Out-Null
$outFile = Join-Path $dist $OutName
Sign-Apk $app $outFile
$size = [math]::Round((Get-Item $outFile).Length / 1MB, 2)
Write-Host "[app] 完成 $outFile $size MB"

& "$Jdk\bin\java.exe" -jar "$BuildTools\lib\apksigner.jar" verify --print-certs $outFile |
    Select-String -Pattern 'certificate DN|certificate SHA-256'
& "$Jdk\bin\java.exe" -jar "$BuildTools\lib\apksigner.jar" verify $outFile | Out-Null
Write-Host '构建结束'
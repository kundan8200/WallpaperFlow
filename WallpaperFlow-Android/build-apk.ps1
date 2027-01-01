# Build a signed, installable WallpaperFlow.apk directly using Android SDK tools (no Gradle/Android Studio needed!)
$ErrorActionPreference = "Stop"
$ProgressPreference = "SilentlyContinue"

function Download-FileFast([string]$Url, [string]$OutPath) {
    if (Test-Path $OutPath) { Remove-Item $OutPath -Force -ErrorAction SilentlyContinue }
    $curl = Get-Command curl.exe -ErrorAction SilentlyContinue
    if ($curl) {
        & $curl.Source -fL --retry 3 --connect-timeout 20 -sS -o $OutPath $Url
        if ($LASTEXITCODE -ne 0) {
            throw "curl failed downloading $Url (exit $LASTEXITCODE)"
        }
    } else {
        Invoke-WebRequest -Uri $Url -OutFile $OutPath -UseBasicParsing
    }
}

$RootDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$AppDir = Join-Path $RootDir "app\src\main"
$ResDir = Join-Path $AppDir "res"
$JavaDir = Join-Path $AppDir "java"
$Manifest = Join-Path $AppDir "AndroidManifest.xml"
$CacheRoot = Join-Path $env:LOCALAPPDATA "WallpaperFlowBuild"
$BuildDir = Join-Path $CacheRoot "build"
$ToolsDir = Join-Path $CacheRoot "tools"
$OutApk = Join-Path $RootDir "WallpaperFlow.apk"

# 1. Locate or download portable OpenJDK 17
function Ensure-Jdk {
    $existing = Get-Command javac.exe -ErrorAction SilentlyContinue
    if ($existing) {
        $binDir = Split-Path -Parent $existing.Source
        return (Split-Path -Parent $binDir)
    }

    $localJdkRoot = Join-Path $ToolsDir "jdk17"
    $found = Get-ChildItem -Path $localJdkRoot -Filter "javac.exe" -Recurse -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($found) {
        return (Split-Path -Parent (Split-Path -Parent $found.FullName))
    }

    Write-Host "Downloading portable OpenJDK 17 (Microsoft Build)..." -ForegroundColor Cyan
    New-Item -ItemType Directory -Force -Path $localJdkRoot | Out-Null
    $zipPath = Join-Path $ToolsDir "jdk17.zip"
    $jdkUrl = "https://aka.ms/download-jdk/microsoft-jdk-17-windows-x64.zip"
    Download-FileFast -Url $jdkUrl -OutPath $zipPath
    Write-Host "Extracting OpenJDK 17..." -ForegroundColor Cyan
    Expand-Archive -Path $zipPath -DestinationPath $localJdkRoot -Force
    Remove-Item $zipPath -Force -ErrorAction SilentlyContinue

    $found = Get-ChildItem -Path $localJdkRoot -Filter "javac.exe" -Recurse | Select-Object -First 1
    if (-not $found) { throw "Failed to locate javac.exe after extracting OpenJDK 17." }
    return (Split-Path -Parent (Split-Path -Parent $found.FullName))
}

# 2. Locate or download Android SDK command-line tools + platform-34 + build-tools 34.0.0
function Ensure-AndroidSdk([string]$JdkHome) {
    $sdkCandidates = @(
        $env:ANDROID_HOME,
        $env:ANDROID_SDK_ROOT,
        "$env:LOCALAPPDATA\Android\Sdk",
        (Join-Path $ToolsDir "android-sdk")
    ) | Where-Object { $_ -and (Test-Path $_) }

    $sdkRoot = Join-Path $ToolsDir "android-sdk"
    foreach ($cand in $sdkCandidates) {
        if ((Test-Path (Join-Path $cand "platforms\android-34\android.jar")) -and
            (Test-Path (Join-Path $cand "build-tools\34.0.0\aapt2.exe"))) {
            return $cand
        }
    }

    $cmdlineLatest = Join-Path $sdkRoot "cmdline-tools\latest"
    $sdkManager = Join-Path $cmdlineLatest "bin\sdkmanager.bat"
    if (-not (Test-Path $sdkManager)) {
        Write-Host "Downloading Android SDK command-line tools..." -ForegroundColor Cyan
        New-Item -ItemType Directory -Force -Path (Join-Path $sdkRoot "cmdline-tools") | Out-Null
        $zipPath = Join-Path $ToolsDir "cmdline-tools.zip"
        $sdkUrl = "https://dl.google.com/android/repository/commandlinetools-win-11076708_latest.zip"
        Download-FileFast -Url $sdkUrl -OutPath $zipPath
        Write-Host "Extracting Android SDK command-line tools..." -ForegroundColor Cyan
        $tempExtract = Join-Path $ToolsDir "cmdline-temp"
        if (Test-Path $tempExtract) { Remove-Item $tempExtract -Recurse -Force }
        Expand-Archive -Path $zipPath -DestinationPath $tempExtract -Force
        Remove-Item $zipPath -Force -ErrorAction SilentlyContinue
        if (Test-Path $cmdlineLatest) { Remove-Item $cmdlineLatest -Recurse -Force }
        Move-Item (Join-Path $tempExtract "cmdline-tools") $cmdlineLatest
        Remove-Item $tempExtract -Recurse -Force -ErrorAction SilentlyContinue
    }

    $env:JAVA_HOME = $JdkHome
    $env:PATH = "$JdkHome\bin;$env:PATH"
    $env:ANDROID_HOME = $sdkRoot

    Write-Host "Installing Android API 34 platform & build-tools 34.0.0..." -ForegroundColor Cyan
    $yesFile = Join-Path $ToolsDir "yes.txt"
    $yesLines = 1..30 | ForEach-Object { "y" }
    Set-Content -Path $yesFile -Value $yesLines -Encoding ASCII
    cmd.exe /c "`"$sdkManager`" --sdk_root=`"$sdkRoot`" --licenses < `"$yesFile`"" | Out-Null
    & $sdkManager "--sdk_root=$sdkRoot" "platforms;android-34" "build-tools;34.0.0" | Out-Host
    if ($LASTEXITCODE -ne 0) {
        throw "sdkmanager failed with exit code $LASTEXITCODE"
    }
    return $sdkRoot
}

# 3. Generate crisp launcher PNG icons matching the Windows app
function Generate-LauncherIcons {
    Add-Type -AssemblyName System.Drawing
    $densities = @(
        @{ Name = "mipmap-mdpi"; Size = 48 },
        @{ Name = "mipmap-hdpi"; Size = 72 },
        @{ Name = "mipmap-xhdpi"; Size = 96 },
        @{ Name = "mipmap-xxhdpi"; Size = 144 },
        @{ Name = "mipmap-xxxhdpi"; Size = 192 }
    )

    foreach ($d in $densities) {
        $dir = Join-Path $ResDir $d.Name
        New-Item -ItemType Directory -Force -Path $dir | Out-Null
        $Size = [int]$d.Size
        $bmp = New-Object System.Drawing.Bitmap($Size, $Size)
        $g = [System.Drawing.Graphics]::FromImage($bmp)
        $g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
        $g.Clear([System.Drawing.Color]::Transparent)

        $pad = [Math]::Max(1.0, $Size * 0.04)
        $rect = New-Object System.Drawing.RectangleF($pad, $pad, ($Size - $pad * 2), ($Size - $pad * 2))
        $r = $Size * 0.24
        $diam = $r * 2

        $path = New-Object System.Drawing.Drawing2D.GraphicsPath
        $path.AddArc($rect.X, $rect.Y, $diam, $diam, 180, 90)
        $path.AddArc(($rect.Right - $diam), $rect.Y, $diam, $diam, 270, 90)
        $path.AddArc(($rect.Right - $diam), ($rect.Bottom - $diam), $diam, $diam, 0, 90)
        $path.AddArc($rect.X, ($rect.Bottom - $diam), $diam, $diam, 90, 90)
        $path.CloseFigure()

        $bgBrush = New-Object System.Drawing.Drawing2D.LinearGradientBrush(
            $rect,
            [System.Drawing.Color]::FromArgb(14, 10, 34),
            [System.Drawing.Color]::FromArgb(168, 85, 247),
            [System.Drawing.Drawing2D.LinearGradientMode]::ForwardDiagonal
        )
        $g.FillPath($bgBrush, $path)
        $g.SetClip($path)

        # YUME glowing anime moon / halo
        $sunSize = $Size * 0.44
        $sunRect = New-Object System.Drawing.RectangleF(($Size * 0.28), ($Size * 0.16), $sunSize, $sunSize)
        $sunBrush = New-Object System.Drawing.Drawing2D.LinearGradientBrush(
            $sunRect,
            [System.Drawing.Color]::FromArgb(255, 248, 220),
            [System.Drawing.Color]::FromArgb(236, 72, 153),
            [System.Drawing.Drawing2D.LinearGradientMode]::Vertical
        )
        $g.FillEllipse($sunBrush, $sunRect)

        # 2D anime Mt. Fuji silhouette
        $farPts = [System.Drawing.PointF[]]@(
            (New-Object System.Drawing.PointF(-4, $Size)),
            (New-Object System.Drawing.PointF(($Size * 0.34), ($Size * 0.56))),
            (New-Object System.Drawing.PointF(($Size * 0.50), ($Size * 0.44))),
            (New-Object System.Drawing.PointF(($Size * 0.66), ($Size * 0.56))),
            (New-Object System.Drawing.PointF(($Size + 4), $Size))
        )
        $farBrush = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(255, 11, 8, 24))
        $g.FillPolygon($farBrush, $farPts)

        # Snow cap highlight
        $snowPts = [System.Drawing.PointF[]]@(
            (New-Object System.Drawing.PointF(($Size * 0.40), ($Size * 0.53))),
            (New-Object System.Drawing.PointF(($Size * 0.46), ($Size * 0.46))),
            (New-Object System.Drawing.PointF(($Size * 0.54), ($Size * 0.46))),
            (New-Object System.Drawing.PointF(($Size * 0.60), ($Size * 0.53))),
            (New-Object System.Drawing.PointF(($Size * 0.53), ($Size * 0.56))),
            (New-Object System.Drawing.PointF(($Size * 0.47), ($Size * 0.51)))
        )
        $nearBrush = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(255, 255, 240, 252))
        $g.FillPolygon($nearBrush, $snowPts)

        # Subtle neon headphone arc framing the moon
        $arcPen = New-Object System.Drawing.Pen([System.Drawing.Color]::FromArgb(230, 75, 232, 255), [Math]::Max(2.0, $Size * 0.045))
        $arcPen.StartCap = [System.Drawing.Drawing2D.LineCap]::Round
        $arcPen.EndCap = [System.Drawing.Drawing2D.LineCap]::Round
        $g.DrawArc($arcPen, ($Size * 0.22), ($Size * 0.14), ($Size * 0.56), ($Size * 0.56), 195, 150)
        $arcPen.Dispose()

        # Sakura pink sparkle dots / petals
        $petalBrush = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(255, 255, 195, 230))
        $g.FillEllipse($petalBrush, ($Size * 0.14), ($Size * 0.26), ($Size * 0.08), ($Size * 0.05))
        $g.FillEllipse($petalBrush, ($Size * 0.76), ($Size * 0.28), ($Size * 0.09), ($Size * 0.05))
        $g.FillEllipse($petalBrush, ($Size * 0.20), ($Size * 0.72), ($Size * 0.07), ($Size * 0.04))
        $petalBrush.Dispose()

        $g.ResetClip()
        $borderPen = New-Object System.Drawing.Pen([System.Drawing.Color]::FromArgb(255, 236, 72, 153), [Math]::Max(2.0, $Size * 0.055))
        $g.DrawPath($borderPen, $path)

        $outFile = Join-Path $dir "ic_launcher.png"
        $bmp.Save($outFile, [System.Drawing.Imaging.ImageFormat]::Png)

        $borderPen.Dispose()
        $nearBrush.Dispose()
        $farBrush.Dispose()
        $sunBrush.Dispose()
        $bgBrush.Dispose()
        $path.Dispose()
        $g.Dispose()
        $bmp.Dispose()
    }
}

$JdkHome = Ensure-Jdk
$SdkRoot = Ensure-AndroidSdk -JdkHome $JdkHome

$env:JAVA_HOME = $JdkHome
$env:PATH = "$JdkHome\bin;$env:PATH"

$Javac = Join-Path $JdkHome "bin\javac.exe"
$Keytool = Join-Path $JdkHome "bin\keytool.exe"
$AndroidJar = Join-Path $SdkRoot "platforms\android-34\android.jar"
$BuildTools = Join-Path $SdkRoot "build-tools\34.0.0"
$Aapt2 = Join-Path $BuildTools "aapt2.exe"
$D8 = Join-Path $BuildTools "d8.bat"
$ZipAlign = Join-Path $BuildTools "zipalign.exe"
$ApkSigner = Join-Path $BuildTools "apksigner.bat"

Write-Host "Generating Android launcher icons..." -ForegroundColor Cyan
Generate-LauncherIcons

if (Test-Path $BuildDir) { Remove-Item $BuildDir -Recurse -Force }
$CompiledRes = Join-Path $BuildDir "res.zip"
$GenDir = Join-Path $BuildDir "gen"
$ClassesDir = Join-Path $BuildDir "classes"
$DexDir = Join-Path $BuildDir "dex"
New-Item -ItemType Directory -Force -Path $GenDir, $ClassesDir, $DexDir | Out-Null

Write-Host "Compiling resources (aapt2)..." -ForegroundColor Cyan
& $Aapt2 compile --dir $ResDir -o $CompiledRes
if ($LASTEXITCODE -ne 0) { throw "aapt2 compile failed" }

$UnalignedApk = Join-Path $BuildDir "unaligned.apk"
& $Aapt2 link -I $AndroidJar --manifest $Manifest --java $GenDir -o $UnalignedApk $CompiledRes
if ($LASTEXITCODE -ne 0) { throw "aapt2 link failed" }

Write-Host "Compiling Java sources (javac)..." -ForegroundColor Cyan
$JavaFiles = @(Get-ChildItem -Path $JavaDir -Filter "*.java" -Recurse | ForEach-Object { '"' + ($_.FullName -replace '\\','/') + '"' })
$GenFiles = @(Get-ChildItem -Path $GenDir -Filter "*.java" -Recurse | ForEach-Object { '"' + ($_.FullName -replace '\\','/') + '"' })
$SrcListFile = Join-Path $BuildDir "sources.txt"
Set-Content -Path $SrcListFile -Value ($JavaFiles + $GenFiles) -Encoding ASCII
& $Javac -encoding UTF-8 -source 1.8 -target 1.8 -classpath $AndroidJar -d $ClassesDir "@$SrcListFile"
if ($LASTEXITCODE -ne 0) { throw "javac failed" }

Write-Host "Converting bytecode to DEX (d8)..." -ForegroundColor Cyan
$JarExe = Join-Path $JdkHome "bin\jar.exe"
$ClassesJar = Join-Path $BuildDir "classes.jar"
& $JarExe cf $ClassesJar -C $ClassesDir .
if ($LASTEXITCODE -ne 0) { throw "jar failed" }
& $D8 --lib $AndroidJar --min-api 26 --output $DexDir $ClassesJar
if ($LASTEXITCODE -ne 0) { throw "d8 failed" }

Write-Host "Packaging classes.dex into APK..." -ForegroundColor Cyan
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [System.IO.Compression.ZipFile]::Open($UnalignedApk, [System.IO.Compression.ZipArchiveMode]::Update)
[System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip, (Join-Path $DexDir "classes.dex"), "classes.dex", [System.IO.Compression.CompressionLevel]::Optimal) | Out-Null
$zip.Dispose()

Write-Host "Aligning APK (zipalign)..." -ForegroundColor Cyan
$AlignedApk = Join-Path $BuildDir "aligned.apk"
& $ZipAlign -f -p 4 $UnalignedApk $AlignedApk
if ($LASTEXITCODE -ne 0) { throw "zipalign failed" }

# Create a local signing keystore in build cache if not present
$Keystore = Join-Path $CacheRoot "wallpaperflow.keystore"
if (-not (Test-Path $Keystore)) {
    Write-Host "Generating signing keystore..." -ForegroundColor Cyan
    & $Keytool -genkeypair -v -keystore $Keystore -storepass android -keypass android -alias wallpaperflow -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=WallpaperFlow, O=Personal, C=IN"
    if ($LASTEXITCODE -ne 0) { throw "keytool failed" }
}

Write-Host "Signing APK (apksigner)..." -ForegroundColor Cyan
& $ApkSigner sign --ks $Keystore --ks-pass pass:android --key-pass pass:android --ks-key-alias wallpaperflow --out $OutApk $AlignedApk
if ($LASTEXITCODE -ne 0) { throw "apksigner failed" }

Write-Host "Verifying APK signature..." -ForegroundColor Cyan
& $ApkSigner verify --print-certs $OutApk
if ($LASTEXITCODE -ne 0) { throw "apksigner verify failed" }

$info = Get-Item $OutApk
Write-Host ""
Write-Host "SUCCESS! Ready to send to your phone:" -ForegroundColor Green
Write-Host ("  APK:  {0}" -f $OutApk) -ForegroundColor Green
Write-Host ("  Size: {0:N1} KB" -f ($info.Length / 1024)) -ForegroundColor Green

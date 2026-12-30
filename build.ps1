# Build WallpaperFlow.exe using the built-in Windows .NET Framework C# compiler
$ErrorActionPreference = "Stop"

$ScriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$SrcDir = Join-Path $ScriptDir "src"
$OutExe = Join-Path $ScriptDir "WallpaperFlow.exe"
$IconPath = Join-Path $ScriptDir "app.ico"

# Locate built-in csc.exe (64-bit preferred)
$CscCandidates = @(
    "C:\Windows\Microsoft.NET\Framework64\v4.0.30319\csc.exe",
    "C:\Windows\Microsoft.NET\Framework\v4.0.30319\csc.exe"
)
$CscPath = $CscCandidates | Where-Object { Test-Path $_ } | Select-Object -First 1
if (-not $CscPath) {
    throw "Could not find .NET Framework C# compiler (csc.exe)."
}

# Generate multi-resolution app.ico using System.Drawing
Add-Type -AssemblyName System.Drawing

function New-IconPngBytes([int]$Size) {
    $bmp = New-Object System.Drawing.Bitmap($Size, $Size)
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
    $g.Clear([System.Drawing.Color]::Transparent)

    $pad = [Math]::Max(1.0, $Size * 0.04)
    $rect = New-Object System.Drawing.RectangleF($pad, $pad, ($Size - $pad * 2), ($Size - $pad * 2))
    $r = $Size * 0.24
    $d = $r * 2

    $path = New-Object System.Drawing.Drawing2D.GraphicsPath
    $path.AddArc($rect.X, $rect.Y, $d, $d, 180, 90)
    $path.AddArc(($rect.Right - $d), $rect.Y, $d, $d, 270, 90)
    $path.AddArc(($rect.Right - $d), ($rect.Bottom - $d), $d, $d, 0, 90)
    $path.AddArc($rect.X, ($rect.Bottom - $d), $d, $d, 90, 90)
    $path.CloseFigure()

    $bgBrush = New-Object System.Drawing.Drawing2D.LinearGradientBrush(
        $rect,
        [System.Drawing.Color]::FromArgb(26, 14, 58),
        [System.Drawing.Color]::FromArgb(255, 79, 163),
        [System.Drawing.Drawing2D.LinearGradientMode]::Vertical
    )
    $g.FillPath($bgBrush, $path)
    $g.SetClip($path)

    $sunSize = $Size * 0.42
    $sunRect = New-Object System.Drawing.RectangleF(($Size * 0.29), ($Size * 0.20), $sunSize, $sunSize)
    $sunBrush = New-Object System.Drawing.Drawing2D.LinearGradientBrush(
        $sunRect,
        [System.Drawing.Color]::FromArgb(255, 245, 190),
        [System.Drawing.Color]::FromArgb(255, 130, 185),
        [System.Drawing.Drawing2D.LinearGradientMode]::Vertical
    )
    $g.FillEllipse($sunBrush, $sunRect)

    $farPts = [System.Drawing.PointF[]]@(
        (New-Object System.Drawing.PointF(-4, $Size)),
        (New-Object System.Drawing.PointF(($Size * 0.36), ($Size * 0.50))),
        (New-Object System.Drawing.PointF(($Size * 0.50), ($Size * 0.45))),
        (New-Object System.Drawing.PointF(($Size * 0.64), ($Size * 0.50))),
        (New-Object System.Drawing.PointF(($Size + 4), $Size))
    )
    $farBrush = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(255, 22, 16, 48))
    $g.FillPolygon($farBrush, $farPts)

    $snowPts = [System.Drawing.PointF[]]@(
        (New-Object System.Drawing.PointF(($Size * 0.37), ($Size * 0.56))),
        (New-Object System.Drawing.PointF(($Size * 0.45), ($Size * 0.47))),
        (New-Object System.Drawing.PointF(($Size * 0.55), ($Size * 0.47))),
        (New-Object System.Drawing.PointF(($Size * 0.63), ($Size * 0.56))),
        (New-Object System.Drawing.PointF(($Size * 0.53), ($Size * 0.59))),
        (New-Object System.Drawing.PointF(($Size * 0.47), ($Size * 0.54)))
    )
    $nearBrush = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(255, 255, 240, 252))
    $g.FillPolygon($nearBrush, $snowPts)

    $petalBrush = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(255, 255, 195, 230))
    $g.FillEllipse($petalBrush, ($Size * 0.16), ($Size * 0.24), ($Size * 0.08), ($Size * 0.05))
    $g.FillEllipse($petalBrush, ($Size * 0.74), ($Size * 0.30), ($Size * 0.09), ($Size * 0.05))
    $g.FillEllipse($petalBrush, ($Size * 0.20), ($Size * 0.70), ($Size * 0.07), ($Size * 0.04))
    $petalBrush.Dispose()

    $g.ResetClip()
    $borderPen = New-Object System.Drawing.Pen([System.Drawing.Color]::FromArgb(255, 255, 120, 190), [Math]::Max(2.0, $Size * 0.055))
    $g.DrawPath($borderPen, $path)

    $ms = New-Object System.IO.MemoryStream
    $bmp.Save($ms, [System.Drawing.Imaging.ImageFormat]::Png)
    $bytes = $ms.ToArray()

    $ms.Dispose()
    $borderPen.Dispose()
    $nearBrush.Dispose()
    $farBrush.Dispose()
    $sunBrush.Dispose()
    $bgBrush.Dispose()
    $path.Dispose()
    $g.Dispose()
    $bmp.Dispose()
    return ,$bytes
}

$sizes = @(16, 32, 48, 64, 256)
$images = @()
foreach ($sz in $sizes) {
    $images += ,@{ Size = $sz; Data = (New-IconPngBytes -Size $sz) }
}

$fs = New-Object System.IO.FileStream($IconPath, [System.IO.FileMode]::Create)
$bw = New-Object System.IO.BinaryWriter($fs)
$bw.Write([UInt16]0)             # Reserved
$bw.Write([UInt16]1)             # Type: icon
$bw.Write([UInt16]$images.Count) # Count

$offset = 6 + (16 * $images.Count)
foreach ($entry in $images) {
    $s = [int]$entry.Size
    if ($s -ge 256) {
        $b = [byte]0
    } else {
        $b = [byte]$s
    }
    $bw.Write($b)                     # Width
    $bw.Write($b)                     # Height
    $bw.Write([byte]0)                # Color palette
    $bw.Write([byte]0)                # Reserved
    $bw.Write([UInt16]1)              # Color planes
    $bw.Write([UInt16]32)             # Bits per pixel
    $bw.Write([UInt32]$entry.Data.Length)
    $bw.Write([UInt32]$offset)
    $offset += $entry.Data.Length
}
foreach ($entry in $images) {
    $bw.Write($entry.Data)
}
$bw.Close()
$fs.Close()

# Collect all C# source files
$Sources = Get-ChildItem -Path $SrcDir -Filter "*.cs" | ForEach-Object { $_.FullName }

# Stop running instance before overwriting EXE (if any)
Get-Process -Name "WallpaperFlow" -ErrorAction SilentlyContinue | Stop-Process -Force -ErrorAction SilentlyContinue

Write-Host "Compiling WallpaperFlow.exe..." -ForegroundColor Cyan
$ArgsList = @(
    "/nologo",
    "/target:winexe",
    "/optimize+",
    "/platform:anycpu",
    "/out:$OutExe",
    "/win32icon:$IconPath",
    "/r:System.dll",
    "/r:System.Core.dll",
    "/r:System.Drawing.dll",
    "/r:System.Windows.Forms.dll",
    "/r:System.Web.Extensions.dll",
    "/r:C:\Windows\Microsoft.NET\Framework64\v4.0.30319\WPF\PresentationCore.dll",
    "/r:C:\Windows\Microsoft.NET\Framework64\v4.0.30319\WPF\WindowsBase.dll"
) + $Sources

& $CscPath $ArgsList
if ($LASTEXITCODE -ne 0) {
    throw "Compilation failed with exit code $LASTEXITCODE"
}

Write-Host "Build succeeded: $OutExe" -ForegroundColor Green
$fileInfo = Get-Item $OutExe
Write-Host ("Size: {0:N1} KB" -f ($fileInfo.Length / 1024))

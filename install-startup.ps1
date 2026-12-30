# Enable WallpaperFlow to start automatically in the background when Windows starts
$ErrorActionPreference = "Stop"
$ScriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$ExePath = Join-Path $ScriptDir "WallpaperFlow.exe"

if (-not (Test-Path $ExePath)) {
    throw "WallpaperFlow.exe not found. Run .\build.ps1 first."
}

$RunKey = "HKCU:\Software\Microsoft\Windows\CurrentVersion\Run"
$Command = "`"$ExePath`" --background"
Set-ItemProperty -Path $RunKey -Name "WallpaperFlow" -Value $Command

Write-Host "Enabled Windows auto-start for WallpaperFlow:" -ForegroundColor Green
Write-Host "  $Command"

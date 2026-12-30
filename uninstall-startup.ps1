# Remove WallpaperFlow from Windows startup
$ErrorActionPreference = "Stop"
$RunKey = "HKCU:\Software\Microsoft\Windows\CurrentVersion\Run"

if (Get-ItemProperty -Path $RunKey -Name "WallpaperFlow" -ErrorAction SilentlyContinue) {
    Remove-ItemProperty -Path $RunKey -Name "WallpaperFlow" -ErrorAction SilentlyContinue
    Write-Host "Removed WallpaperFlow from Windows startup." -ForegroundColor Yellow
} else {
    Write-Host "WallpaperFlow is not currently registered for Windows startup." -ForegroundColor Gray
}

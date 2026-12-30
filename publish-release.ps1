# Helper script to publish WallpaperFlow.exe and WallpaperFlow.apk to a GitHub Release
param(
    [Parameter(Mandatory = $true)]
    [string]$Tag,
    [string]$Notes = "Release $Tag"
)

$ErrorActionPreference = "Stop"
$RootDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$ExePath = Join-Path $RootDir "WallpaperFlow.exe"
$ApkPath = Join-Path $RootDir "WallpaperFlow-Android\WallpaperFlow.apk"
$ManifestPath = Join-Path $RootDir "update-manifest.json"

if (-not (Test-Path $ExePath)) { throw "Missing $ExePath — run .\build.ps1 first." }
if (-not (Test-Path $ApkPath)) { throw "Missing $ApkPath — run .\WallpaperFlow-Android\build-apk.ps1 first." }

$gh = Get-Command gh.exe -ErrorAction SilentlyContinue
if (-not $gh) {
    Write-Host "GitHub CLI (gh) is not installed." -ForegroundColor Yellow
    Write-Host "You can install it with:  winget install --id GitHub.cli" -ForegroundColor Cyan
    Write-Host "Or upload these files manually to GitHub Releases ($Tag):" -ForegroundColor Cyan
    Write-Host "  1. $ExePath"
    Write-Host "  2. $ApkPath"
    Write-Host "  3. $ManifestPath"
    exit 1
}

Write-Host "Publishing GitHub Release $Tag..." -ForegroundColor Cyan
& $gh.Source release create $Tag $ExePath $ApkPath $ManifestPath --title "WallpaperFlow $Tag" --notes $Notes
if ($LASTEXITCODE -ne 0) { throw "gh release create failed." }
Write-Host "Release $Tag published successfully!" -ForegroundColor Green

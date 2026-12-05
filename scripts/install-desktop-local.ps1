param(
    [switch]$LaunchAfterInstall = $true
)

$ErrorActionPreference = "Stop"
$repoRoot = Split-Path -Parent $PSScriptRoot
$sourceDir = Join-Path $repoRoot "desktop\build\compose\binaries\main\app\Otium Desktop"

if (-not (Test-Path (Join-Path $sourceDir "Otium Desktop.exe"))) {
    Write-Host "Building Otium Desktop.exe..." -ForegroundColor Cyan
    Push-Location $repoRoot
    .\gradlew.bat :desktop:createDistributable --no-daemon
    Pop-Location
}

$installDir = Join-Path $env:LOCALAPPDATA "Otium Desktop"
Write-Host "Installing to $installDir ..." -ForegroundColor Cyan

if (Test-Path $installDir) {
    Get-Process -Name "Otium Desktop" -ErrorAction SilentlyContinue | Stop-Process -Force -ErrorAction SilentlyContinue
    Start-Sleep -Milliseconds 400
    Remove-Item $installDir -Recurse -Force
}

New-Item -ItemType Directory -Force -Path $installDir | Out-Null
Copy-Item -Path "$sourceDir\*" -Destination $installDir -Recurse -Force

$exePath = Join-Path $installDir "Otium Desktop.exe"

# Create Desktop & Start Menu shortcuts
$shell = New-Object -ComObject WScript.Shell
$desktopShortcut = Join-Path ([Environment]::GetFolderPath("Desktop")) "Otium Desktop.lnk"
$startMenuDir = Join-Path ([Environment]::GetFolderPath("Programs")) "Otium"
New-Item -ItemType Directory -Force -Path $startMenuDir | Out-Null
$startShortcut = Join-Path $startMenuDir "Otium Desktop.lnk"

foreach ($lnkPath in @($desktopShortcut, $startShortcut)) {
    $lnk = $shell.CreateShortcut($lnkPath)
    $lnk.TargetPath = $exePath
    $lnk.WorkingDirectory = $installDir
    $lnk.Description = "Otium Desktop Document Reader"
    $lnk.Save()
}

Write-Host "Installed successfully! Shortcuts added to Desktop and Start Menu." -ForegroundColor Green

if ($LaunchAfterInstall) {
    Start-Process -FilePath $exePath
}

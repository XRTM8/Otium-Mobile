param(
    [int]$ComponentLimit = 200,
    [int]$ScreenLimit = 250
)

$ErrorActionPreference = "Stop"
$repoRoot = Split-Path -Parent $PSScriptRoot
$targets = @("app/src/main", "desktop/src/main")

$violations = @()

foreach ($t in $targets) {
    $root = Join-Path $repoRoot $t
    if (-not (Test-Path $root)) { continue }
    Get-ChildItem -Path $root -Recurse -Filter "*.kt" | ForEach-Object {
        $rel = $_.FullName.Substring($repoRoot.Length + 1).Replace('\', '/')
        $lines = (Get-Content -Path $_.FullName | Measure-Object -Line).Lines
        if ($rel -match '/components/' -and $lines -gt $ComponentLimit) {
            $violations += [pscustomobject]@{ File = $rel; Lines = $lines; Limit = $ComponentLimit; Kind = "component" }
        } elseif ($rel -match 'Screen\.kt$' -and $lines -gt $ScreenLimit) {
            $violations += [pscustomobject]@{ File = $rel; Lines = $lines; Limit = $ScreenLimit; Kind = "screen" }
        }
    }
}

$violations = $violations | Sort-Object Lines -Descending
if ($violations.Count -eq 0) {
    Write-Host "OK: All UI screens and components are within limits (components <= $ComponentLimit, screens <= $ScreenLimit)." -ForegroundColor Green
    exit 0
}

Write-Host "Found $($violations.Count) UI files above ARCHITECTURE.md soft limits:" -ForegroundColor Yellow
$violations | Format-Table -AutoSize
exit 0

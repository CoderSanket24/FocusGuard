# FocusGuard UI Reconnaissance Script
# Dumps live window hierarchy from connected Android device via ADB and identifies candidate View IDs

param(
    [string]$OutputFile = "tools/reconnaissance/live_dump.xml"
)

Write-Host "=== FocusGuard ADB UI Reconnaissance ===" -ForegroundColor Cyan

# 1. Check for connected devices
$devices = adb devices | Select-String -Pattern "\bdevice\b"
if (-not $devices) {
    Write-Host "[!] No active Android device or emulator detected via ADB." -ForegroundColor Yellow
    Write-Host "    Please connect your phone with USB Debugging enabled, or start an emulator."
    exit 1
}

Write-Host "[+] Connected device detected." -ForegroundColor Green

# 2. Extract current foreground package and activity
Write-Host "[*] Inspecting foreground activity..." -ForegroundColor Cyan
$currentFocus = adb shell "dumpsys window | grep -E 'mCurrentFocus|mFocusedApp'"
Write-Host "    Current Focus: $currentFocus"

# 3. Dump UI hierarchy
Write-Host "[*] Capturing UI Automator dump to device..." -ForegroundColor Cyan
adb shell uiautomator dump /data/local/tmp/window_dump.xml

# Ensure output directory exists
$dir = [System.IO.Path]::GetDirectoryName($OutputFile)
if ($dir -and -not (Test-Path $dir)) {
    New-Item -ItemType Directory -Path $dir -Force | Out-Null
}

# 4. Pull dump to local machine
Write-Host "[*] Pulling dump to $OutputFile..." -ForegroundColor Cyan
adb pull /data/local/tmp/window_dump.xml $OutputFile

if (Test-Path $OutputFile) {
    Write-Host "[+] UI Hierarchy captured successfully to $OutputFile" -ForegroundColor Green
    
    # 5. Extract and print candidate view IDs
    [xml]$xml = Get-Content $OutputFile
    $nodesWithId = $xml.SelectNodes("//node[@resource-id != '']")
    
    Write-Host "`n[*] Extracted Resource IDs:" -ForegroundColor Yellow
    $uniqueIds = $nodesWithId | ForEach-Object { $_.GetAttribute("resource-id") } | Select-Object -Unique
    
    foreach ($id in $uniqueIds) {
        if ($id -match "(reel|shorts|player|video|feed|shelf|recycler)") {
            Write-Host "  -> [CANDIDATE] $id" -ForegroundColor Magenta
        } else {
            Write-Host "     $id" -ForegroundColor Gray
        }
    }
} else {
    Write-Host "[!] Failed to pull UI hierarchy dump." -ForegroundColor Red
}

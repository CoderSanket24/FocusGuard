# FocusGuard UI Reconnaissance Script
# Dumps live window hierarchy from connected Android device via ADB and identifies candidate View IDs & labels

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

# 3. Dump UI hierarchy (try standard first, fallback to --compressed if video animation prevents idle state)
Write-Host "[*] Capturing UI Automator dump to device..." -ForegroundColor Cyan
adb shell rm -f /data/local/tmp/window_dump.xml | Out-Null
$dumpOut = adb shell uiautomator dump /data/local/tmp/window_dump.xml 2>&1
if ($LASTEXITCODE -ne 0 -or ($dumpOut -match "ERROR")) {
    Write-Host "[!] Standard dump reported busy UI ($dumpOut). Retrying with --compressed..." -ForegroundColor Yellow
    $dumpOut = adb shell uiautomator dump --compressed /data/local/tmp/window_dump.xml 2>&1
    Write-Host "    $dumpOut"
}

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

    [xml]$xml = Get-Content $OutputFile

    # 5. Extract and print candidate view IDs
    $nodesWithId = $xml.SelectNodes("//node[@resource-id != '']")
    Write-Host "`n[*] Extracted Resource IDs:" -ForegroundColor Yellow
    $uniqueIds = $nodesWithId | ForEach-Object { $_.GetAttribute("resource-id") } | Select-Object -Unique

    foreach ($id in $uniqueIds) {
        if ($id -match "(reel|shorts|player|video|feed|shelf|recycler|pager|watch|media|immersive|clip|viewer)") {
            Write-Host "  -> [CANDIDATE] $id" -ForegroundColor Magenta
        } else {
            Write-Host "     $id" -ForegroundColor Gray
        }
    }

    # 6. Extract non-empty content-descriptions (useful for Compose / custom views without resource IDs)
    $nodesWithDesc = $xml.SelectNodes("//node[@content-desc != '']")
    Write-Host "`n[*] Extracted Content Descriptions (Top 30):" -ForegroundColor Yellow
    $uniqueDescs = $nodesWithDesc | ForEach-Object { $_.GetAttribute("content-desc") } | Select-Object -Unique -First 30
    foreach ($desc in $uniqueDescs) {
        Write-Host "     `"$desc`"" -ForegroundColor DarkCyan
    }
} else {
    Write-Host "[!] Failed to pull UI hierarchy dump. Tip: pause the video on screen for 1 second and re-run." -ForegroundColor Red
}

param(
    [ValidateSet("major", "minor", "patch", "build")]
    [string]$Part = "patch",
    [string]$Channel = "",
    [switch]$DryRun
)

$ErrorActionPreference = "Stop"
$propsPath = Join-Path $PSScriptRoot "..\version.properties"
if (-not (Test-Path $propsPath)) {
    throw "version.properties not found at $propsPath"
}

$map = [ordered]@{}
Get-Content $propsPath | ForEach-Object {
    if ($_ -match '^\s*([A-Z_]+)\s*=\s*(.*)\s*$') {
        $map[$matches[1]] = $matches[2]
    }
}

$major = [int]$map["MAJOR"]
$minor = [int]$map["MINOR"]
$patch = [int]$map["PATCH"]
$build = [int]$map["BUILD"] + 1

switch ($Part) {
    "major" { $major++; $minor = 0; $patch = 0 }
    "minor" { $minor++; $patch = 0 }
    "patch" { $patch++ }
    "build" { }
}

$versionName = if ($Channel) { "$major.$minor.$patch-$Channel" } else { "$major.$minor.$patch" }
Write-Host "Next version: $versionName (versionCode=$build)"

if (-not $DryRun) {
    $content = @(
        "# Single source of truth for iRemindMe versioning.",
        "# Updated via scripts/bump-version.ps1 or manually before release tags.",
        "MAJOR=$major",
        "MINOR=$minor",
        "PATCH=$patch",
        "BUILD=$build",
        "CHANNEL=$Channel"
    ) -join "`n"
    Set-Content -Path $propsPath -Value ($content + "`n") -Encoding UTF8 -NoNewline
    Write-Host "Updated $propsPath"
}

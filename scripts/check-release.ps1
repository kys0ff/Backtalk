$ErrorActionPreference = "Stop"

Write-Host "=== iRemindMe Release Verification ==="
if (-not $env:JAVA_HOME) { $env:JAVA_HOME = "D:\Android\jbr" }
if (-not $env:ANDROID_HOME) { $env:ANDROID_HOME = "D:\AndroidSDK" }

$status = git status --porcelain
if ($status) {
    Write-Warning "Working tree has uncommitted changes:"
    Write-Host $status
}

$secretHits = git ls-files | Where-Object { $_ -match '\.(jks|keystore|p12|pfx)$|google-services\.json$' }
if ($secretHits) {
    throw "ERROR: Potential secret/keystore files tracked in git: $($secretHits -join ', ')"
}

Write-Host "Running Gradle build + unit tests + release R8 + lintVital..."
& .\gradlew.bat assembleGithubDebug testGithubDebugUnitTest compileGithubDebugAndroidTestKotlin assembleGithubRelease --no-daemon --console=plain
if ($LASTEXITCODE -ne 0) {
    throw "Gradle verification failed with exit code $LASTEXITCODE"
}

Write-Host "`n=== Generated APKs & SHA-256 ==="
Get-ChildItem "app\build\outputs\apk" -Recurse -Filter *.apk | ForEach-Object {
    $hash = (Get-FileHash $_.FullName -Algorithm SHA256).Hash
    $sizeMb = [math]::Round($_.Length / 1MB, 2)
    Write-Host "$($_.Name) | ${sizeMb} MB | SHA256: $hash"
}
Write-Host "`nRelease verification complete."

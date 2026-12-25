param(
    [long]$Epoch = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds(),
    [string]$Sdk = $(if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { "$env:LOCALAPPDATA\Android\Sdk" }),
    [string]$Keystore = "$env:USERPROFILE\.android\debug.keystore",
    [switch]$Offline
)
$ErrorActionPreference = 'Stop'
Push-Location (Split-Path $PSScriptRoot -Parent)
try {
    $tools = Join-Path $Sdk 'build-tools\36.0.0'
    $output = 'app\build\outputs\apk\release'
    & {
        $parameters = @("-PbuildEpoch=$Epoch",':app:assembleRelease','--max-workers=8')
        if ($Offline) { $parameters += '--offline' }
        & .\gradlew.bat @parameters
        if ($LASTEXITCODE) { throw 'Release build failed' }
        $info = (Get-Content "$output\output-metadata.json" -Raw | ConvertFrom-Json).elements[0]
        $name = "HY2翻译-$($info.versionName).apk"
        $aligned = 'app\build\aligned-cpu.apk'
        & "$tools\zipalign.exe" -f -P 16 64 "$output\$($info.outputFile)" $aligned
        if ($LASTEXITCODE) { throw 'Model alignment failed' }
        & "$tools\apksigner.bat" sign --ks $Keystore --ks-key-alias androiddebugkey --v4-signing-enabled false --alignment-preserved true --out $name $aligned
        if ($LASTEXITCODE) { throw 'Signing failed' }
        & "$tools/apksigner.bat" verify $name
        if ($LASTEXITCODE) { throw 'Signature verification failed' }
        Write-Output "Packaged $name"
        python scripts/archive-source.py $Epoch
        if ($LASTEXITCODE) { throw 'Source archive failed' }
    }
} finally {
    Pop-Location
}

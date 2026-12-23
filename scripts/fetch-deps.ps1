$ErrorActionPreference = 'Stop'

$RepoRoot = Split-Path -Parent $PSScriptRoot

$SingBoxVersion = '1.14.10'
$SingBoxUrl = "https://github.com/SagerNet/sing-box/releases/download/v$SingBoxVersion/sing-box-$SingBoxVersion-android-arm64.tar.gz"
$SingBoxDest = Join-Path $RepoRoot 'app\src\main\jniLibs\arm64-v8a\libsingbox.so'
$SingBoxSha256 = 'E20D40B6E17B0E78FE73FBC9DF48B508E5A6BC83CF648925D01205B507180B17'

$HevVersion = '2.21.0'
$HevUrl = "https://github.com/heiher/hev-socks5-tunnel/releases/download/$HevVersion/hev-socks5-tunnel.aar"
$HevDest = Join-Path $RepoRoot 'app\libs\hev-socks5-tunnel.aar'
$HevSha256 = '1BBDF035CF1185BCFF63A3C8396B4949CFF8CF385023D3F4D16DFF786902AD34'

function Test-Sha256 {
    param(
        [Parameter(Mandatory = $true)][string]$Path,
        [Parameter(Mandatory = $true)][string]$Expected
    )
    if (-not (Test-Path -LiteralPath $Path)) {
        return $false
    }
    $actual = (Get-FileHash -LiteralPath $Path -Algorithm SHA256).Hash.ToUpperInvariant()
    return $actual -eq $Expected.ToUpperInvariant()
}

function Assert-Sha256 {
    param(
        [Parameter(Mandatory = $true)][string]$Path,
        [Parameter(Mandatory = $true)][string]$Expected,
        [Parameter(Mandatory = $true)][string]$Label
    )
    $actual = (Get-FileHash -LiteralPath $Path -Algorithm SHA256).Hash.ToUpperInvariant()
    if ($actual -ne $Expected.ToUpperInvariant()) {
        throw "SHA-256 mismatch for ${Label}: expected $Expected, got $actual"
    }
}

$TempDir = Join-Path ([System.IO.Path]::GetTempPath()) ("dualhop-deps-" + [System.Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $TempDir -Force | Out-Null

try {
    # 1. sing-box (arm64-v8a)
    if (Test-Sha256 -Path $SingBoxDest -Expected $SingBoxSha256) {
        Write-Host "[OK] sing-box v$SingBoxVersion already present and verified: $SingBoxDest"
    } else {
        Write-Host "[DL] Downloading sing-box v$SingBoxVersion..."
        $ArchivePath = Join-Path $TempDir 'sing-box.tar.gz'
        $ExtractDir = Join-Path $TempDir 'sing-box-extract'
        New-Item -ItemType Directory -Path $ExtractDir -Force | Out-Null
        Invoke-WebRequest -Uri $SingBoxUrl -OutFile $ArchivePath -UseBasicParsing
        tar -xzf $ArchivePath -C $ExtractDir
        if ($LASTEXITCODE -ne 0) {
            throw "Failed to extract $ArchivePath (tar exit code $LASTEXITCODE)"
        }
        $Binary = Get-ChildItem -Path $ExtractDir -Recurse -File -Filter 'sing-box' | Select-Object -First 1
        if (-not $Binary) {
            throw "Could not find 'sing-box' binary inside $ArchivePath"
        }
        $SingBoxDir = Split-Path -Parent $SingBoxDest
        New-Item -ItemType Directory -Path $SingBoxDir -Force | Out-Null
        Copy-Item -LiteralPath $Binary.FullName -Destination $SingBoxDest -Force
        Assert-Sha256 -Path $SingBoxDest -Expected $SingBoxSha256 -Label "sing-box v$SingBoxVersion"
        Write-Host "[OK] Verified sing-box v$SingBoxVersion -> $SingBoxDest"
    }

    # 2. hev-socks5-tunnel.aar
    if (Test-Sha256 -Path $HevDest -Expected $HevSha256) {
        Write-Host "[OK] hev-socks5-tunnel $HevVersion already present and verified: $HevDest"
    } else {
        Write-Host "[DL] Downloading hev-socks5-tunnel $HevVersion..."
        $HevDir = Split-Path -Parent $HevDest
        New-Item -ItemType Directory -Path $HevDir -Force | Out-Null
        $HevTmp = Join-Path $TempDir 'hev-socks5-tunnel.aar'
        Invoke-WebRequest -Uri $HevUrl -OutFile $HevTmp -UseBasicParsing
        Assert-Sha256 -Path $HevTmp -Expected $HevSha256 -Label "hev-socks5-tunnel $HevVersion"
        Move-Item -LiteralPath $HevTmp -Destination $HevDest -Force
        Write-Host "[OK] Verified hev-socks5-tunnel $HevVersion -> $HevDest"
    }

    Write-Host 'All native dependencies are ready.'
}
finally {
    if (Test-Path -LiteralPath $TempDir) {
        Remove-Item -LiteralPath $TempDir -Recurse -Force -ErrorAction SilentlyContinue
    }
}

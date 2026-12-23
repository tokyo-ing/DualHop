$ErrorActionPreference = 'Stop'

$RepoRoot = Split-Path -Parent $PSScriptRoot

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
    python "$PSScriptRoot/build-singbox.py"
    if ($LASTEXITCODE -ne 0) { throw "sing-box build failed" }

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

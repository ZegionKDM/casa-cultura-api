<#
.SYNOPSIS
    Empaqueta SIGEC (Casa de la Cultura de Tlaxiaco) en sigec-tlaxiaco-usb.zip
    listo para copiar a una memoria USB y desplegar en Ubuntu Server con Docker.
#>

[CmdletBinding()]
param(
    [string]$OutputZip = "sigec-tlaxiaco-usb.zip"
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

$rootDir = (Resolve-Path -Path $PSScriptRoot).Path
$zipPath = Join-Path $rootDir $OutputZip

Write-Host "==================================================================" -ForegroundColor Cyan
Write-Host "  SIGEC - Empaquetador para Memoria USB (Ubuntu Server + Docker)" -ForegroundColor Cyan
Write-Host "==================================================================" -ForegroundColor Cyan

# Validar archivos esenciales antes de empaquetar
$requiredFiles = @(
    ".env",
    ".env.example",
    "docker-compose.yml",
    "Dockerfile",
    "deploy-ubuntu.sh",
    "MANUAL_DESPLIEGUE_UBUNTU.md",
    "pom.xml",
    "Frontend\Frontend_CasaCultura\Dockerfile",
    "Frontend\Frontend_CasaCultura\nginx.conf",
    "Frontend\Frontend_CasaCultura\package.json"
)

foreach ($rel in $requiredFiles) {
    $full = Join-Path $rootDir $rel
    if (-not (Test-Path -LiteralPath $full)) {
        throw "Falta archivo obligatorio para el despliegue: $rel"
    }
}

# Garantizar saltos de linea LF (sin BOM) en .env y deploy-ubuntu.sh para Ubuntu
foreach ($lfFile in @(".env", ".env.example", "deploy-ubuntu.sh")) {
    $fullPath = Join-Path $rootDir $lfFile
    $text = [System.IO.File]::ReadAllText($fullPath)
    $normalized = $text.Replace("`r`n", "`n").Replace("`r", "`n")
    [System.IO.File]::WriteAllText($fullPath, $normalized, (New-Object System.Text.UTF8Encoding($false)))
}

# Directorios y archivos excluidos (nunca incluir dependencias pesadas ni metadatos locales)
$excludedDirNames = [System.Collections.Generic.HashSet[string]]::new(
    [string[]]@(
        "node_modules",
        "dist",
        "target",
        ".git",
        ".idea",
        ".vscode",
        ".agents",
        "uploads",
        "scratch"
    ),
    [System.StringComparer]::OrdinalIgnoreCase
)

$excludedFileNames = [System.Collections.Generic.HashSet[string]]::new(
    [string[]]@(
        $OutputZip,
        "preparar-usb.ps1",
        "Thumbs.db",
        ".DS_Store",
        "desktop.ini"
    ),
    [System.StringComparer]::OrdinalIgnoreCase
)

$excludedExtensions = [System.Collections.Generic.HashSet[string]]::new(
    [string[]]@(
        ".log",
        ".tmp",
        ".bak",
        ".swp",
        ".iml",
        ".iws",
        ".ipr"
    ),
    [System.StringComparer]::OrdinalIgnoreCase
)

if (Test-Path -LiteralPath $zipPath) {
    Remove-Item -LiteralPath $zipPath -Force
}

Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem

$fileCount = 0
$archive = [System.IO.Compression.ZipFile]::Open($zipPath, [System.IO.Compression.ZipArchiveMode]::Create)

try {
    $stack = New-Object System.Collections.Generic.Stack[System.IO.DirectoryInfo]
    $stack.Push([System.IO.DirectoryInfo]::new($rootDir))

    while ($stack.Count -gt 0) {
        $currentDir = $stack.Pop()

        foreach ($subDir in $currentDir.GetDirectories()) {
            if (-not $excludedDirNames.Contains($subDir.Name)) {
                $stack.Push($subDir)
            }
        }

        foreach ($file in $currentDir.GetFiles()) {
            if ($excludedFileNames.Contains($file.Name)) { continue }
            if ($excludedExtensions.Contains($file.Extension)) { continue }

            $relPath = $file.FullName.Substring($rootDir.Length).TrimStart('\', '/')
            # Usar separador POSIX '/' para extraccion limpia con unzip en Ubuntu
            $entryName = $relPath -replace '\\', '/'

            [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile(
                $archive,
                $file.FullName,
                $entryName,
                [System.IO.Compression.CompressionLevel]::Optimal
            ) | Out-Null
            $fileCount++
        }
    }
}
finally {
    $archive.Dispose()
}

$zipInfo = Get-Item -LiteralPath $zipPath
$sizeMB = [Math]::Round($zipInfo.Length / 1MB, 2)

Write-Host ""
Write-Host "[OK] Paquete generado correctamente:" -ForegroundColor Green
Write-Host "     Archivo  : $($zipInfo.FullName)"
Write-Host "     Archivos : $fileCount"
Write-Host "     Tamano   : $sizeMB MB"
Write-Host ""
Write-Host "Siguiente paso: copia '$OutputZip' a tu memoria USB y sigue MANUAL_DESPLIEGUE_UBUNTU.md." -ForegroundColor Yellow

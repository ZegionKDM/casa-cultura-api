<#
.SYNOPSIS
    Empaqueta una actualizacion segura de SIGEC (Casa de la Cultura de Tlaxiaco)
    en sigec_update.zip lista para descomprimir directamente sobre casa-cultura-api
    en Ubuntu Server sin sobrescribir .env, uploads/ ni la base de datos.
#>

[CmdletBinding()]
param(
    [string]$OutputZip = "sigec_update.zip",
    [switch]$IncludeEnv
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

$rootDir = (Resolve-Path -Path $PSScriptRoot).Path
$zipPath = Join-Path $rootDir $OutputZip

Write-Host "==================================================================" -ForegroundColor Cyan
Write-Host "  SIGEC - Empaquetador de Actualizacion Segura (Ubuntu + Docker)" -ForegroundColor Cyan
Write-Host "==================================================================" -ForegroundColor Cyan

# Validar archivos esenciales antes de empaquetar
$requiredFiles = @(
    ".env.example",
    "docker-compose.yml",
    "Dockerfile",
    "deploy-ubuntu.sh",
    "actualizar_servidor.sh",
    "MANUAL_DESPLIEGUE_UBUNTU.md",
    "pom.xml",
    "Frontend\Frontend_CasaCultura\Dockerfile",
    "Frontend\Frontend_CasaCultura\nginx.conf",
    "Frontend\Frontend_CasaCultura\package.json"
)
if ($IncludeEnv) {
    $requiredFiles = @(".env") + $requiredFiles
}

foreach ($rel in $requiredFiles) {
    $full = Join-Path $rootDir $rel
    if (-not (Test-Path -LiteralPath $full)) {
        throw "Falta archivo obligatorio para el empaquetado: $rel"
    }
}

# Garantizar saltos de linea LF (UTF-8 sin BOM) en scripts y archivos de configuracion para Ubuntu
$lfFiles = @(".env.example", "deploy-ubuntu.sh", "actualizar_servidor.sh", "mvnw")
if ($IncludeEnv) {
    $lfFiles = @(".env") + $lfFiles
}
foreach ($lfFile in $lfFiles) {
    $fullPath = Join-Path $rootDir $lfFile
    if (Test-Path -LiteralPath $fullPath) {
        $text = [System.IO.File]::ReadAllText($fullPath)
        $normalized = $text.Replace("`r`n", "`n").Replace("`r", "`n")
        [System.IO.File]::WriteAllText($fullPath, $normalized, (New-Object System.Text.UTF8Encoding($false)))
    }
}

# Directorios excluidos (produccion, dependencias pesadas, git, agente y temporales)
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
        "scratch",
        "backups",
        "coverage",
        ".vite",
        ".cache",
        "tmp",
        "temp"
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
        ".zip",
        ".tar",
        ".gz",
        ".7z",
        ".rar",
        ".log",
        ".tmp",
        ".temp",
        ".bak",
        ".swp",
        ".swo",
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

            # Excluir .env y cualquier .env.* (excepto .env.example) salvo que se pase -IncludeEnv
            if (-not $IncludeEnv) {
                if ($file.Name -ieq ".env" -or ($file.Name -imatch '^\.env\..+' -and $file.Name -ine ".env.example")) {
                    continue
                }
            }

            $relPath = $file.FullName.Substring($rootDir.Length).TrimStart('\', '/')
            # Usar separador POSIX '/' para extraccion limpia con unzip directamente sobre casa-cultura-api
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

# Auditoria automatica del .zip generado para garantizar que no se filtro ningun archivo prohibido
$forbiddenHits = New-Object System.Collections.Generic.List[string]
$verifyArchive = [System.IO.Compression.ZipFile]::OpenRead($zipPath)
try {
    foreach ($entry in $verifyArchive.Entries) {
        $name = $entry.FullName
        if (-not $IncludeEnv -and ($name -imatch '(^|/)\.env($|\.(?!example$))')) {
            $forbiddenHits.Add($name)
        }
        if ($name -imatch '(^|/)(uploads|node_modules|target|\.git|\.agents|scratch|backups|dist)/') {
            $forbiddenHits.Add($name)
        }
        if ($name -imatch '\.zip$') {
            $forbiddenHits.Add($name)
        }
    }
}
finally {
    $verifyArchive.Dispose()
}

if ($forbiddenHits.Count -gt 0) {
    Remove-Item -LiteralPath $zipPath -Force
    throw "ERROR DE SEGURIDAD: Se detectaron entradas prohibidas en el ZIP: $($forbiddenHits -join ', ')"
}

$zipInfo = Get-Item -LiteralPath $zipPath
$sizeMB = [Math]::Round($zipInfo.Length / 1MB, 2)

Write-Host ""
Write-Host "[OK] Paquete de actualizacion generado y verificado correctamente:" -ForegroundColor Green
Write-Host "     Archivo  : $($zipInfo.FullName)"
Write-Host "     Archivos : $fileCount"
Write-Host "     Tamano   : $sizeMB MB"
Write-Host "     .env     : $(if ($IncludeEnv) { 'INCLUIDO (-IncludeEnv)' } else { 'EXCLUIDO (seguro para produccion)' })"
Write-Host "     uploads/ : EXCLUIDO"
Write-Host ""
Write-Host "En Ubuntu Server (dentro de casa-cultura-api):" -ForegroundColor Yellow
Write-Host "  unzip -o $OutputZip" -ForegroundColor White
Write-Host "  chmod +x actualizar_servidor.sh && ./actualizar_servidor.sh" -ForegroundColor White

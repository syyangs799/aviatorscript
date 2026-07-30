[CmdletBinding()]
param(
  [string]$SourceRef = 'HEAD',
  [string]$OutputRoot,
  [string]$MavenCommand = 'mvn'
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$projectRoot = [System.IO.Path]::GetFullPath((Split-Path -Parent $PSScriptRoot))
$expectedDistRoot = [System.IO.Path]::GetFullPath((Join-Path $projectRoot 'dist'))
if ([string]::IsNullOrWhiteSpace($OutputRoot)) {
  $resolvedOutputRoot = $expectedDistRoot
} elseif ([System.IO.Path]::IsPathRooted($OutputRoot)) {
  $resolvedOutputRoot = [System.IO.Path]::GetFullPath($OutputRoot)
} else {
  $resolvedOutputRoot = [System.IO.Path]::GetFullPath((Join-Path $projectRoot $OutputRoot))
}

function Test-IsWithinPath {
  param([string]$Candidate, [string]$Root)

  $normalizedRoot = $Root.TrimEnd(
      [System.IO.Path]::DirectorySeparatorChar,
      [System.IO.Path]::AltDirectorySeparatorChar)
  $rootPrefix = $normalizedRoot + [System.IO.Path]::DirectorySeparatorChar
  return $Candidate.Equals($normalizedRoot, [System.StringComparison]::OrdinalIgnoreCase) -or
      $Candidate.StartsWith($rootPrefix, [System.StringComparison]::OrdinalIgnoreCase)
}

function New-PortableZip {
  param([string]$SourceDirectory, [string]$DestinationPath)

  Add-Type -AssemblyName System.IO.Compression
  Add-Type -AssemblyName System.IO.Compression.FileSystem

  $sourcePath = [System.IO.Path]::GetFullPath($SourceDirectory).TrimEnd(
      [System.IO.Path]::DirectorySeparatorChar,
      [System.IO.Path]::AltDirectorySeparatorChar)
  $sourceName = Split-Path -Leaf $sourcePath
  $archive = [System.IO.Compression.ZipFile]::Open(
      $DestinationPath,
      [System.IO.Compression.ZipArchiveMode]::Create)
  try {
    foreach ($file in Get-ChildItem -LiteralPath $sourcePath -Recurse -File | Sort-Object FullName) {
      $relativePath = $file.FullName.Substring($sourcePath.Length)
      while ($relativePath.StartsWith('\') -or $relativePath.StartsWith('/')) {
        $relativePath = $relativePath.Substring(1)
      }
      $entryName = "$sourceName/$($relativePath.Replace('\', '/'))"
      [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile(
          $archive,
          $file.FullName,
          $entryName,
          [System.IO.Compression.CompressionLevel]::Optimal) | Out-Null
    }
  } finally {
    $archive.Dispose()
  }
}

function Assert-PortableZipEntries {
  param([string]$ZipPath)

  $archive = [System.IO.Compression.ZipFile]::OpenRead($ZipPath)
  try {
    if ($archive.Entries.Count -eq 0) {
      throw "Offline ZIP is empty: $ZipPath"
    }
    foreach ($entry in $archive.Entries) {
      if ($entry.FullName.Contains('\')) {
        throw "Offline ZIP contains a non-portable entry path: $($entry.FullName)"
      }
    }
  } finally {
    $archive.Dispose()
  }
}

if (-not (Test-IsWithinPath $resolvedOutputRoot $expectedDistRoot)) {
  throw "OutputRoot must be the repository dist directory or its descendant: $expectedDistRoot"
}

function Invoke-Git {
  param([string[]]$GitArguments)

  $output = & git -C $projectRoot @GitArguments
  if ($LASTEXITCODE -ne 0) {
    throw "git failed: git $($GitArguments -join ' ')"
  }
  return $output
}

$dirtyState = @(Invoke-Git -GitArguments @('status', '--porcelain', '--untracked-files=all'))
if ($dirtyState.Count -ne 0) {
  throw "Release build requires a clean Git worktree.`n$($dirtyState -join [Environment]::NewLine)"
}

$sourceCommit = (Invoke-Git -GitArguments @('rev-parse', "$SourceRef^{commit}")).Trim()
$headCommit = (Invoke-Git -GitArguments @('rev-parse', 'HEAD')).Trim()
if ($sourceCommit -ne $headCommit) {
  throw "SourceRef '$SourceRef' must resolve to the current HEAD commit $headCommit"
}

[xml]$pom = Get-Content -Raw -LiteralPath (Join-Path $projectRoot 'pom.xml')
$namespace = New-Object System.Xml.XmlNamespaceManager($pom.NameTable)
$namespace.AddNamespace('m', 'http://maven.apache.org/POM/4.0.0')
$groupId = $pom.SelectSingleNode('/m:project/m:groupId', $namespace).InnerText.Trim()
$artifactId = $pom.SelectSingleNode('/m:project/m:artifactId', $namespace).InnerText.Trim()
$version = $pom.SelectSingleNode('/m:project/m:version', $namespace).InnerText.Trim()
if ($groupId -ne 'io.github.syyangs799' -or $artifactId -ne 'aviator-strict' -or
    $version -ne '5.4.4-strict.1') {
  throw "Unexpected Maven coordinates: ${groupId}:${artifactId}:${version}"
}

& (Join-Path $PSScriptRoot 'verify-strict-release.ps1')
if ($LASTEXITCODE -ne 0) {
  throw 'Release metadata verification failed.'
}

Push-Location $projectRoot
try {
  & $MavenCommand --batch-mode clean verify
  if ($LASTEXITCODE -ne 0) {
    throw "Maven verify failed with exit code $LASTEXITCODE"
  }
} finally {
  Pop-Location
}

$releaseName = 'aviator-strict-5.4.4-strict.1'
$mainJar = Join-Path $projectRoot "target\$releaseName.jar"
if (-not (Test-Path -LiteralPath $mainJar -PathType Leaf)) {
  throw "Missing primary LGPL library artifact: $mainJar"
}

New-Item -ItemType Directory -Force -Path $resolvedOutputRoot | Out-Null
$releaseDir = [System.IO.Path]::GetFullPath((Join-Path $resolvedOutputRoot $releaseName))
$transportZip = [System.IO.Path]::GetFullPath((Join-Path $resolvedOutputRoot "$releaseName-offline.zip"))
if (-not (Test-IsWithinPath $releaseDir $expectedDistRoot) -or
    -not (Test-IsWithinPath $transportZip $expectedDistRoot)) {
  throw 'Resolved release output escaped the repository dist directory.'
}
if (Test-Path -LiteralPath $releaseDir) {
  Remove-Item -LiteralPath $releaseDir -Recurse -Force
}
if (Test-Path -LiteralPath $transportZip) {
  Remove-Item -LiteralPath $transportZip -Force
}

$libDir = New-Item -ItemType Directory -Force -Path (Join-Path $releaseDir 'lib')
$mavenDir = New-Item -ItemType Directory -Force -Path (Join-Path $releaseDir 'maven')
$sourcesDir = New-Item -ItemType Directory -Force -Path (Join-Path $releaseDir 'sources')
$licensesDir = New-Item -ItemType Directory -Force -Path (Join-Path $releaseDir 'licenses')

Copy-Item -LiteralPath $mainJar -Destination (Join-Path $libDir.FullName "$releaseName.jar")
Copy-Item -LiteralPath (Join-Path $projectRoot 'pom.xml') `
    -Destination (Join-Path $mavenDir.FullName "$releaseName.pom")

$sourceArchive = Join-Path $sourcesDir.FullName "$releaseName-source.zip"
& git -c core.autocrlf=false -C $projectRoot archive --format=zip "--prefix=$releaseName-source/" `
    "--output=$sourceArchive" $SourceRef
if ($LASTEXITCODE -ne 0 -or -not (Test-Path -LiteralPath $sourceArchive -PathType Leaf)) {
  throw 'Failed to generate the exact-source archive.'
}

Copy-Item -LiteralPath (Join-Path $projectRoot 'LICENSE-LGPL-2.1.txt') `
    -Destination (Join-Path $licensesDir.FullName 'LGPL-2.1.txt')
Copy-Item -LiteralPath (Join-Path $projectRoot 'licenses.txt') `
    -Destination (Join-Path $licensesDir.FullName 'LGPL-3.0.txt')
Copy-Item -LiteralPath (Join-Path $projectRoot 'LICENSE-GPL-3.0.txt') `
    -Destination (Join-Path $licensesDir.FullName 'GPL-3.0.txt')
foreach ($document in @('NOTICE.txt', 'FORK-CHANGES.md', 'BUILDING.md', 'USAGE.md')) {
  Copy-Item -LiteralPath (Join-Path $projectRoot $document) `
      -Destination (Join-Path $releaseDir $document)
}

$javapCommand = Get-Command javap -ErrorAction Stop
$javapOutput = & $javapCommand.Source -verbose -classpath $mainJar `
    com.googlecode.aviator.AviatorEvaluator 2>&1
if ($LASTEXITCODE -ne 0 -or ($javapOutput -join "`n") -notmatch 'major version:\s+52') {
  throw 'The primary JAR does not contain Java 8 class files (major version 52).'
}

$checksumPath = Join-Path $releaseDir 'SHA256SUMS'
[string[]]$checksumLines = @(
  Get-ChildItem -LiteralPath $releaseDir -Recurse -File |
      Where-Object { $_.FullName -ne $checksumPath } |
      ForEach-Object {
        $relativePath = $_.FullName.Substring($releaseDir.Length)
        while ($relativePath.StartsWith('\') -or $relativePath.StartsWith('/')) {
          $relativePath = $relativePath.Substring(1)
        }
        $relativePath = $relativePath.Replace('\', '/')
        $hash = (Get-FileHash -Algorithm SHA256 -LiteralPath $_.FullName).Hash.ToLowerInvariant()
        "$hash  $relativePath"
      }
)
[System.Array]::Sort($checksumLines, [System.StringComparer]::Ordinal)
[System.IO.File]::WriteAllLines(
    $checksumPath,
    $checksumLines,
    (New-Object System.Text.UTF8Encoding($false)))

foreach ($line in $checksumLines) {
  $parts = $line -split '  ', 2
  $deliveredPath = Join-Path $releaseDir ($parts[1].Replace('/', '\'))
  $actualHash = (Get-FileHash -Algorithm SHA256 -LiteralPath $deliveredPath).Hash.ToLowerInvariant()
  if ($actualHash -ne $parts[0]) {
    throw "Checksum verification failed for $($parts[1])"
  }
}

New-PortableZip -SourceDirectory $releaseDir -DestinationPath $transportZip
Assert-PortableZipEntries -ZipPath $transportZip

$postBuildDirtyState = @(Invoke-Git -GitArguments @('status', '--porcelain', '--untracked-files=all'))
if ($postBuildDirtyState.Count -ne 0) {
  throw "Build changed tracked or unignored files.`n$($postBuildDirtyState -join [Environment]::NewLine)"
}

Write-Output "Release directory: $releaseDir"
Write-Output "Offline ZIP: $transportZip"
Write-Output "Source commit: $sourceCommit"

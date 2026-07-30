Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$projectRoot = Split-Path -Parent $PSScriptRoot
[xml]$pom = Get-Content -Raw (Join-Path $projectRoot 'pom.xml')
$namespace = New-Object System.Xml.XmlNamespaceManager($pom.NameTable)
$namespace.AddNamespace('m', 'http://maven.apache.org/POM/4.0.0')

function Assert-Value {
  param([string]$XPath, [string]$Expected)
  $node = $pom.SelectSingleNode($XPath, $namespace)
  if ($null -eq $node -or $node.InnerText.Trim() -ne $Expected) {
    throw "Expected $XPath to equal '$Expected'"
  }
}

Assert-Value '/m:project/m:groupId' 'io.github.syyangs799'
Assert-Value '/m:project/m:artifactId' 'aviator-strict'
Assert-Value '/m:project/m:version' '5.4.4-strict.1'
Assert-Value '/m:project/m:url' 'https://github.com/syyangs799/aviatorscript'
Assert-Value '/m:project/m:licenses/m:license/m:name' 'GNU Lesser General Public License v2.1 or later'
Assert-Value '/m:project/m:properties/m:maven.compiler.release' '8'
Assert-Value '/m:project/m:scm/m:tag' 'aviator-5.4.4-strict.1'
Assert-Value "/m:project/m:build/m:plugins/m:plugin[m:artifactId='maven-compiler-plugin']/m:version" '3.15.0'
Assert-Value "/m:project/m:build/m:plugins/m:plugin[m:artifactId='maven-surefire-plugin']/m:version" '3.5.6'

$requiredFiles = @(
  'LICENSE-LGPL-2.1.txt',
  'LICENSE-GPL-3.0.txt',
  'licenses.txt',
  'NOTICE.txt',
  'FORK-CHANGES.md',
  'BUILDING.md',
  'USAGE.md',
  'docs/aviator-strict-release.md'
)
foreach ($relativePath in $requiredFiles) {
  if (-not (Test-Path -LiteralPath (Join-Path $projectRoot $relativePath) -PathType Leaf)) {
    throw "Missing release file: $relativePath"
  }
}

$licenseHashes = @{
  'LICENSE-LGPL-2.1.txt' = '20e50fe7aae3e56378ebf0417d9de904f55a0e61e4df315333e632a4d3555d95'
  'LICENSE-GPL-3.0.txt' = '3972dc9744f6499f0f9b2dbf76696f2ae7ad8af9b23dde66d6af86c9dfb36986'
  'licenses.txt' = 'e3a994d82e644b03a792a930f574002658412f62407f5fee083f2555c5f23118'
}
foreach ($relativePath in $licenseHashes.Keys) {
  $actualHash = (Get-FileHash -Algorithm SHA256 `
      -LiteralPath (Join-Path $projectRoot $relativePath)).Hash.ToLowerInvariant()
  if ($actualHash -ne $licenseHashes[$relativePath]) {
    throw "Unexpected SHA-256 for $relativePath"
  }
}

Write-Output 'Strict release metadata verified.'

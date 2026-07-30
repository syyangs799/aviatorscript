# Building Aviator Strict

## Requirements

- A maintained JDK 21 LTS update for release builds
- Apache Maven 3.9.x
- Git and PowerShell 5.1 or newer for offline bundle generation

The source remains Java 8 compatible. Maven Compiler runs with `--release 8`, and the delivered
classes must report class-file major version 52.

## Test And Build

From a clean checkout of the release tag:

```powershell
mvn --batch-mode clean test
mvn --batch-mode clean verify
```

The main library is generated at:

```text
target/aviator-strict-5.4.4-strict.1.jar
```

Verify its bytecode level:

```powershell
javap -verbose -classpath target\aviator-strict-5.4.4-strict.1.jar com.googlecode.aviator.AviatorEvaluator | Select-String 'major version'
```

Expected output:

```text
major version: 52
```

## Offline Bundle

Run the release builder from a clean worktree whose `HEAD` is the requested source reference:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\build-strict-release.ps1 -SourceRef aviator-5.4.4-strict.1 -MavenCommand mvn
```

The generated `dist/` directory is intentionally ignored by Git. Validate every file against
`SHA256SUMS` before redistribution.

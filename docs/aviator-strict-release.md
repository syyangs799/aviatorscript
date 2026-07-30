# Aviator Strict Fork Release Design

## Objective

Publish the strict undefined-variable behavior as a maintainable AviatorScript fork while
preserving the existing semantics for explicit nulls, internal variables, functions, and property
lookup options. The release must be suitable for commercial offline distribution under the
upstream LGPL terms.

## Release Identity

- Upstream base: `aviator-5.4.4` (`ff85a2bc2c48f67334ef2c133b6eb999e5c6f1c4`)
- Fork branch: `release/aviator-5.4.4-strict.1`
- Fork tag: `aviator-5.4.4-strict.1`
- Maven coordinates: `io.github.syyangs799:aviator-strict:5.4.4-strict.1`
- Modifier and notice identity: `syyangs799`
- Public destination: the `origin` fork only

The `upstream` remote is read-only for this workflow. The fork does not push branches or tags to
upstream and does not require an upstream pull request.

## Git Maintenance Model

Keep the fork changes as a small patch stack on top of a stable upstream release tag:

1. One commit for strict lookup behavior, compatibility tests, and performance regression tests.
2. One commit for fork coordinates, build configuration, license material, and release
   documentation.

For a later upstream release, create a new branch from the new upstream tag and cherry-pick the
fork commits. Do not build a commercial release from unreleased `upstream/master` commits.

## Java And Maven Build

- Use a maintained JDK 21 LTS update for release builds and tests.
- Produce Java 8-compatible bytecode with `maven.compiler.release=8`.
- Pin Maven Compiler and Surefire plugin versions that support the JDK 21 build.
- Keep the strict lookup implementation independent of JDK 21-specific APIs.
- Add JVM module-opening arguments only when a reproduced test or runtime path requires them.

The JDK 21 test run is the primary release gate. A JDK 8 run verifies that the produced artifact
and core behavior remain compatible with class file version 52.

## LGPL Distribution

Preserve all upstream copyright and license headers. Identify the fork as
`LGPL-2.1-or-later`, include the complete LGPL 2.1, LGPL 3.0, and GPL 3.0 license texts, and state
the fork changes, affected files, and dates in a prominent notice. GPL 3.0 accompanies LGPL 3.0
because LGPL 3.0 incorporates and supplements the GPL 3.0 terms.

Every offline binary distribution must include the exact corresponding fork source. The source
archive is generated from the release tag and includes source files, tests, `pom.xml`, build
instructions, license files, and change notices.

The proprietary application may remain under its own license as long as the AviatorScript fork is
kept as a separate, replaceable JAR. Product license terms must not prohibit replacement of the
LGPL library or reverse engineering needed to debug modifications to that library.

## Release Bundle

Generate, but do not commit, this release directory:

```text
dist/aviator-strict-5.4.4-strict.1/
  lib/aviator-strict-5.4.4-strict.1.jar
  maven/aviator-strict-5.4.4-strict.1.pom
  sources/aviator-strict-5.4.4-strict.1-source.zip
  licenses/LGPL-2.1.txt
  licenses/LGPL-3.0.txt
  licenses/GPL-3.0.txt
  NOTICE.txt
  FORK-CHANGES.md
  BUILDING.md
  USAGE.md
  SHA256SUMS
```

The checksum file covers every delivered binary, source archive, and compliance document.

## Downstream Use

The downstream product must remove or exclude `com.googlecode.aviator:aviator` before adding
`io.github.syyangs799:aviator-strict`. Both artifacts contain the same Java package names and must
not appear on the runtime classpath together.

The offline bundle documents two supported installation paths:

1. Install the supplied JAR and POM into an internal or local Maven repository.
2. Place the supplied JAR directly on the application classpath as a separate library.

The downstream offline installer or image redistributes the `licenses`, `sources`, and notice
materials together with the JAR.

## Verification

- Run focused strict-variable, lambda/function, property, compatibility, and serialization tests.
- Run the full suite with JDK 21 and classify unrelated platform failures explicitly.
- Run core compatibility tests with JDK 8 against the release source.
- Verify the main JAR contains only class file version 52 or earlier.
- Run the existing JMH regression cases for missing values, function fallback, and class lookup.
- Build the release bundle from a clean checkout of the final annotated tag.
- Verify the source archive commit, POM version, JAR metadata, and SHA-256 checksums agree.
- Confirm `.codegraph/`, working files, and unrelated line-ending changes are absent.

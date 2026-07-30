# Using Aviator Strict

## Maven Dependency

Use only the strict fork artifact:

```xml
<dependency>
  <groupId>io.github.syyangs799</groupId>
  <artifactId>aviator-strict</artifactId>
  <version>5.4.4-strict.1</version>
</dependency>
```

Remove or exclude `com.googlecode.aviator:aviator` from all direct and transitive dependencies.
Both artifacts define the same Java packages, so exactly one Aviator implementation may be present
on the runtime classpath.

## Offline Maven Installation

The offline release includes the JAR and its matching POM. From the extracted bundle, run:

```powershell
mvn install:install-file "-Dfile=lib/aviator-strict-5.4.4-strict.1.jar" "-DpomFile=maven/aviator-strict-5.4.4-strict.1.pom"
```

You may install the same files in an internal Maven repository. For a direct classpath deployment,
place `lib/aviator-strict-5.4.4-strict.1.jar` beside the application's other third-party libraries.
Do not shade, merge, or unpack it into a proprietary application JAR. It must remain a separate,
replaceable library.

## Strict Variable Contract

- Accessing an undefined ordinary variable throws `ExpressionRuntimeException`.
- A variable explicitly mapped to `null` evaluates to null.
- Internal variables and function symbols retain their AviatorScript behavior.
- Missing properties continue to follow `Options.NIL_WHEN_PROPERTY_NOT_FOUND`.

## LGPL Redistribution Checklist

When the library is distributed with a commercial or proprietary product:

1. Keep the fork JAR as a separate file that users can replace with a compatible modified build.
2. Redistribute the bundle's `licenses/`, `sources/`, `NOTICE.txt`, `FORK-CHANGES.md`, `BUILDING.md`,
   and `USAGE.md` with the product.
3. Offer the exact corresponding source for the distributed fork version. The supplied source ZIP
   satisfies this when shipped together with the binary.
4. Preserve all upstream and fork copyright, license, and modification notices.
5. Ensure the product EULA does not prohibit reverse engineering that is necessary to debug a
   user's modification of this LGPL library, and does not prevent replacement of the library JAR.
6. Verify `SHA256SUMS` before copying the release into an offline installer or image.

These steps describe this fork's intended distribution model and are not a substitute for legal
advice about a particular product or jurisdiction.

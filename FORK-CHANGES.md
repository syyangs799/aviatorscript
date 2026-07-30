# Aviator Strict Fork Changes

## 5.4.4-strict.1 - 2026-07-31

This release is based on upstream tag `aviator-5.4.4` at commit
`ff85a2bc2c48f67334ef2c133b6eb999e5c6f1c4`.

### Runtime Behavior

- Undefined ordinary top-level variables now throw `ExpressionRuntimeException`.
- Explicitly defined variables whose value is `null` remain valid.
- Reserved internal variables such as `__env__` retain their original semantics.
- Lambda arguments continue to resolve environment values, registered functions,
  `FunctionLoader` results, and `FunctionMissing` without duplicate lookup or getter calls.
- Property lookup keeps the existing `NIL_WHEN_PROPERTY_NOT_FOUND` option behavior and
  distinguishes a missing Map key from an explicitly present null value.
- Lookup priority remains environment value/property, static field, registered function,
  `FunctionMissing`, then a missing-variable error.
- Class-symbol lookup uses a lazy, bounded cache scoped to an expression and the ordered import
  context. Sequential import changes invalidate cached results. Concurrent mutation of imports on
  the same `Env` during evaluation remains unsupported.
- `Map.Entry.key` and `Map.Entry.value` use the public `Map.Entry` interface so the library works
  on JDK 21 without opening `java.util` internals.

### Build And Distribution

- Release builds use JDK 21 and emit Java 8 class files with `--release 8`.
- Maven coordinates are `io.github.syyangs799:aviator-strict:5.4.4-strict.1`.
- The offline bundle includes the exact release source, notices, license texts, and SHA-256
  checksums.
- The fork JAR is distributed as a separate, replaceable LGPL library.

### Modified Runtime And Test Paths

- `src/main/java/com/googlecode/aviator/AviatorEvaluatorInstance.java`
- `src/main/java/com/googlecode/aviator/BaseExpression.java`
- `src/main/java/com/googlecode/aviator/runtime/function/LambdaFunction.java`
- `src/main/java/com/googlecode/aviator/runtime/type/AviatorJavaType.java`
- `src/main/java/com/googlecode/aviator/utils/Env.java`
- `src/main/java/com/googlecode/aviator/utils/Reflector.java`
- `src/test/java/com/googlecode/aviator/AviatorEvaluatorInstanceCompatibleUnitTest.java`
- `src/test/java/com/googlecode/aviator/AviatorEvaluatorInstanceUnitTest.java`
- `src/test/java/com/googlecode/aviator/PerfBenchmark.java`
- `src/test/java/com/googlecode/aviator/runtime/type/AviatorJavaTypeUnitTest.java`
- `src/test/java/com/googlecode/aviator/runtime/type/AviatorNumberUnitTest.java`
- `src/test/java/com/googlecode/aviator/runtime/type/AviatorPatternUnitTest.java`
- `src/test/java/com/googlecode/aviator/scripts/TestScripts.java`
- `src/test/java/com/googlecode/aviator/test/function/FunctionTest.java`
- `src/test/java/com/googlecode/aviator/test/function/GrammarUnitTest.java`
- `src/test/resources/scripts/let4.av`
- `src/test/resources/scripts/recusive_fn.av`
- `src/test/resources/scripts/scope1.av`
- `src/test/resources/scripts/selection_sort.av`

No branch or tag from this fork is pushed to the upstream repository; upstream is used only as the
source of release tags and future updates.

/**
 * Copyright (C) 2010 dennis zhuang (killme2008@gmail.com)
 *
 * This library is free software; you can redistribute it and/or modify it under the terms of the
 * GNU Lesser General Public License as published by the Free Software Foundation; either version
 * 2.1 of the License, or (at your option) any later version.
 *
 * This library is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without
 * even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License along with this program;
 * if not, write to the Free Software Foundation, Inc., 675 Mass Ave, Cambridge, MA 02139, USA.
 *
 **/
/*
 * Modified by syyangs799 on 2026-07-31 for strict undefined-variable lookup and related
 * compatibility and performance behavior.
 */
package com.googlecode.aviator;

import static com.googlecode.aviator.TestUtils.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.PrintStream;
import java.lang.reflect.Field;
import java.math.BigInteger;
import java.math.MathContext;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javax.script.ScriptEngineManager;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;
import org.springframework.util.StringUtils;
import com.googlecode.aviator.AviatorEvaluatorInstance.StringSegments;
import com.googlecode.aviator.exception.CompileExpressionErrorException;
import com.googlecode.aviator.exception.ExpressionRuntimeException;
import com.googlecode.aviator.exception.ExpressionSyntaxErrorException;
import com.googlecode.aviator.exception.FunctionNotFoundException;
import com.googlecode.aviator.exception.NoSuchPropertyException;
import com.googlecode.aviator.exception.TimeoutException;
import com.googlecode.aviator.exception.UnsupportedFeatureException;
import com.googlecode.aviator.lexer.token.OperatorType;
import com.googlecode.aviator.runtime.function.AbstractFunction;
import com.googlecode.aviator.runtime.type.AviatorBoolean;
import com.googlecode.aviator.runtime.type.AviatorFunction;
import com.googlecode.aviator.runtime.type.AviatorJavaType;
import com.googlecode.aviator.runtime.type.AviatorObject;
import com.googlecode.aviator.runtime.type.AviatorRuntimeJavaType;
import com.googlecode.aviator.runtime.type.AviatorString;
import com.googlecode.aviator.utils.Constants;
import com.googlecode.aviator.utils.Env;
import com.googlecode.aviator.utils.Reflector;
import com.googlecode.aviator.utils.TestUtils;


public class AviatorEvaluatorInstanceUnitTest {

  protected AviatorEvaluatorInstance instance;

  public static final class NullPropertyBean {
    private final AtomicInteger getterCalls = new AtomicInteger();

    public Object getValue() {
      this.getterCalls.incrementAndGet();
      return null;
    }
  }

  public static final class ThrowingLengthBean {
    private final Throwable failure;

    public ThrowingLengthBean(final Throwable failure) {
      this.failure = failure;
    }

    public int getLength() throws Throwable {
      throw this.failure;
    }
  }

  public static final class LookupCountingMap extends HashMap<String, Object> {
    private static final long serialVersionUID = 1L;
    private int getCalls;
    private int containsKeyCalls;

    @Override
    public Object get(final Object key) {
      if ("bean".equals(key)) {
        this.getCalls++;
      }
      return super.get(key);
    }

    @Override
    public boolean containsKey(final Object key) {
      if ("bean".equals(key)) {
        this.containsKeyCalls++;
      }
      return super.containsKey(key);
    }
  }

  public static final class ThrowingContainsKeyMap extends HashMap<String, Object> {
    private static final long serialVersionUID = 1L;

    @Override
    public boolean containsKey(final Object key) {
      throw new IllegalStateException("containsKey must not be called");
    }
  }

  public static final class OverriddenValueJavaType extends AviatorJavaType {
    private static final long serialVersionUID = 1L;

    public OverriddenValueJavaType() {
      super("missing");
    }

    @Override
    public Object getValue(final Map<String, Object> env) {
      return 42;
    }
  }

  public static final class NullValueJavaType extends AviatorJavaType {
    private static final long serialVersionUID = 1L;

    public NullValueJavaType(final String name) {
      super(name);
    }

    @Override
    public Object getValue(final Map<String, Object> env) {
      return null;
    }
  }

  public static class ClassLookupTrackingEnv extends Env {
    private static final long serialVersionUID = 1L;
    protected final AtomicInteger nonThrowingLookups = new AtomicInteger();

    @Override
    public Class<?> resolveClassSymbol(final String name) throws ClassNotFoundException {
      this.nonThrowingLookups.incrementAndGet();
      throw new ClassNotFoundException(name);
    }

  }

  public static final class LegacyClassAliasEnv extends Env {
    private static final long serialVersionUID = 1L;

    @Override
    public Class<?> resolveClassSymbol(final String name) throws ClassNotFoundException {
      if ("LegacyMath".equals(name)) {
        return Math.class;
      }
      if ("String".equals(name)) {
        return Integer.class;
      }
      return super.resolveClassSymbol(name);
    }
  }

  public static final class OverloadedClassAliasEnv extends Env {
    private static final long serialVersionUID = 1L;
    private final AtomicInteger singleArgumentLookups = new AtomicInteger();
    private final AtomicInteger checkedLookups = new AtomicInteger();

    @Override
    public Class<?> resolveClassSymbol(final String name) throws ClassNotFoundException {
      if ("OverloadedClass".equals(name)) {
        this.singleArgumentLookups.incrementAndGet();
        return Integer.class;
      }
      return super.resolveClassSymbol(name);
    }

    @Override
    public Class<?> resolveClassSymbol(final String name, final boolean checkIfAllow)
        throws ClassNotFoundException {
      if ("OverloadedClass".equals(name)) {
        this.checkedLookups.incrementAndGet();
        return Long.class;
      }
      return super.resolveClassSymbol(name, checkIfAllow);
    }
  }

  @Before
  public void setup() {
    this.instance = AviatorEvaluator.newInstance();
    this.instance.setOption(Options.EVAL_TIMEOUT_MS, 100);
  }

  @Test(expected = ExpressionRuntimeException.class)
  public void testMissingVariableThrowsExpressionRuntimeException() {
    this.instance.execute("a");
  }


  @Test
  public void testMissingVariableInTernaryThrowsExpressionRuntimeException() {
    try {
      this.instance.execute("a ? a : a");
      fail();
    } catch (ExpressionRuntimeException e) {
      assertEquals("Could not find variable a", e.getMessage());
    }
  }


  @Test
  public void testDefinedNullVariableReturnsNull() {
    Map<String, Object> env = new HashMap<String, Object>();
    env.put("a", null);

    assertNull(this.instance.execute("a", env));
  }


  @Test
  public void testIsDefReturnsFalseForMissingVariable() {
    assertFalse((boolean) this.instance.execute("is_def(a)"));
  }


  @Test
  public void testDefineLambdaWithNewVariable() {
    assertEquals(this.instance.execute("let f = lambda(x) -> x end; f(1)"), 1);
  }


  @Test
  public void testLambdaArgumentResolvesRegisteredFunction() {
    assertEquals(true, this.instance.execute("lambda(f) -> f(true) end(identity)"));
  }


  @Test
  public void testLambdaArgumentCallsFunctionLoaderOnce() {
    final AtomicInteger loaderCalls = new AtomicInteger();
    final AviatorFunction identity = this.instance.getFunction("identity");
    this.instance.addFunctionLoader(new FunctionLoader() {

      @Override
      public AviatorFunction onFunctionNotFound(final String name) {
        if ("loaded".equals(name)) {
          loaderCalls.incrementAndGet();
          return identity;
        }
        return null;
      }
    });

    assertEquals(true, this.instance.execute("lambda(f) -> f(true) end(loaded)"));
    assertEquals(1, loaderCalls.get());
  }


  @Test
  public void testLambdaArgumentResolvesOneShotFunctionLoader() {
    final AtomicInteger loaderCalls = new AtomicInteger();
    final AviatorFunction identity = this.instance.getFunction("identity");
    this.instance.addFunctionLoader(new FunctionLoader() {

      @Override
      public AviatorFunction onFunctionNotFound(final String name) {
        if (!"one_shot".equals(name)) {
          return null;
        }
        return loaderCalls.incrementAndGet() == 1 ? identity : null;
      }
    });

    assertEquals(true, this.instance.execute("lambda(f) -> f(true) end(one_shot)"));
    assertEquals(1, loaderCalls.get());
  }


  @Test
  public void testLambdaArgumentResolvesDottedFunction() {
    assertEquals(3, this.instance.execute("lambda(f) -> f('abc') end(string.length)"));
  }


  @Test
  public void testLambdaArgumentStaticFieldPrecedesDottedFunction() {
    this.instance.addFunction("Math.PI", this.instance.getFunction("identity"));

    assertEquals(Math.PI, this.instance.execute("lambda(x) -> x end(Math.PI)"));
  }


  @Test
  public void testLambdaArgumentDottedFunctionDoesNotTracePropertyFailure() {
    ByteArrayOutputStream traceOutput = new ByteArrayOutputStream();
    ByteArrayOutputStream errorOutput = new ByteArrayOutputStream();
    PrintStream originalError = System.err;
    PrintStream capturedError = new PrintStream(errorOutput);
    this.instance.setOption(Options.TRACE_EVAL, true);
    this.instance.setTraceOutputStream(traceOutput);
    System.setErr(capturedError);
    try {
      assertEquals(1, this.instance.execute("lambda(f) -> 1 end(string.length)"));
      capturedError.flush();
      assertEquals("", errorOutput.toString());
    } finally {
      System.setErr(originalError);
      capturedError.close();
      this.instance.setOption(Options.TRACE_EVAL, false);
      this.instance.setTraceOutputStream(System.out);
    }
  }


  @Test
  public void testLambdaArgumentWrapsPropertyGetterRuntimeException() {
    IllegalStateException expected = new IllegalStateException("getter failure");
    Map<String, Object> env = new HashMap<String, Object>();
    env.put("string", new ThrowingLengthBean(expected));

    try {
      this.instance.execute("lambda(f) -> f('abc') end(string.length)", env);
      fail();
    } catch (ExpressionRuntimeException actual) {
      assertSame(expected, actual.getCause());
    }
  }


  @Test
  public void testReflectorPreservesPropertyGetterRuntimeException() {
    IllegalStateException expected = new IllegalStateException("getter failure");

    try {
      Reflector.getProperty(new ThrowingLengthBean(expected), "length");
      fail();
    } catch (IllegalStateException actual) {
      assertSame(expected, actual);
    }
  }


  @Test
  public void testReflectorReturnsNullForMissingMapProperty() {
    assertNull(Reflector.getProperty(new HashMap<String, Object>(), "missing"));
  }


  @Test
  public void testReflectorDoesNotProbeContainsKeyForMissingMapProperty() {
    assertNull(Reflector.getProperty(new ThrowingContainsKeyMap(), "missing"));
  }


  @Test
  public void testHashMapEntryKeyAndValueProperties() {
    Map<String, Integer> values = new HashMap<String, Integer>();
    values.put("answer", 42);
    Map<String, Object> env = new HashMap<String, Object>();
    env.put("entry", values.entrySet().iterator().next());

    assertEquals("answer", this.instance.execute("entry.key", env));
    assertEquals(42, this.instance.execute("entry.value", env));
  }


  @Test
  public void testPerfBenchmarkSetupWithoutJavaScriptEngine() {
    Assume.assumeTrue(new ScriptEngineManager().getEngineByName("js") == null);

    new PerfBenchmark().init();
  }


  @Test
  public void testAviatorReflectorUsesSharedMarkerForMissingMapProperty() {
    Map<String, Object> env = new HashMap<String, Object>();
    env.put("foo", new HashMap<String, Object>());
    String[] names = new String[] {"foo", "missing"};

    Object first = Reflector.fastGetPropertyForAviator("foo.missing", names, env,
        Reflector.Target.withEnv(env), false, 0, names.length);
    Object second = Reflector.fastGetPropertyForAviator("foo.missing", names, env,
        Reflector.Target.withEnv(env), false, 0, names.length);

    assertNotNull(first);
    assertSame(first, second);
  }


  @Test
  public void testReflectorUsesPublicExceptionTypeForMissingBeanProperty() {
    try {
      Reflector.getProperty(new Object(), "missing");
      fail();
    } catch (NoSuchPropertyException e) {
      assertSame(NoSuchPropertyException.class, e.getClass());
    }
  }


  @Test
  public void testNonNullPropertyRootDoesNotProbeContainsKey() {
    LookupCountingMap env = new LookupCountingMap();
    env.put("bean", AviatorEvaluator.newEnv("value", 1));

    assertEquals(1, this.instance.execute("bean.value", env));
    assertEquals(1, env.getCalls);
    assertEquals(1, env.containsKeyCalls);
  }


  @Test
  public void testLambdaArgumentWrapsPropertyGetterError() {
    AssertionError expected = new AssertionError("getter failure");
    Map<String, Object> env = new HashMap<String, Object>();
    env.put("string", new ThrowingLengthBean(expected));

    try {
      this.instance.execute("lambda(f) -> f('abc') end(string.length)", env);
      fail();
    } catch (ExpressionRuntimeException actual) {
      assertSame(expected, actual.getCause());
    }
  }


  @Test
  public void testDottedFunctionLookupFallsBackWhenPropertyGetterThrowsError() {
    Map<String, Object> env = new HashMap<String, Object>();
    env.put("bean", new ThrowingLengthBean(new AssertionError("getter failure")));
    this.instance.setFunctionMissing((name, runtimeEnv, args) -> new AviatorString(name));

    assertEquals("bean.length", this.instance.execute("bean.length(true)", env));
  }


  @Test
  public void testDottedFunctionLookupFallsBackWhenPropertyGetterThrowsRuntimeException() {
    Map<String, Object> env = new HashMap<String, Object>();
    env.put("bean", new ThrowingLengthBean(new IllegalStateException("getter failure")));
    this.instance.setFunctionMissing((name, runtimeEnv, args) -> new AviatorString(name));

    assertEquals("bean.length", this.instance.execute("bean.length(true)", env));
  }


  @Test
  public void testLambdaArgumentWrapsPropertyGetterNoSuchPropertyException() {
    NoSuchPropertyException expected = new NoSuchPropertyException("getter failure");
    Map<String, Object> env = new HashMap<String, Object>();
    env.put("string", new ThrowingLengthBean(expected));

    try {
      this.instance.execute("lambda(f) -> f('abc') end(string.length)", env);
      fail();
    } catch (ExpressionRuntimeException actual) {
      assertSame(expected, actual.getCause());
    }
  }


  @Test
  public void testLambdaArgumentGetterFailureRespectsNilWhenPropertyNotFound() {
    Map<String, Object> env = new HashMap<String, Object>();
    env.put("string", new ThrowingLengthBean(new AssertionError("getter failure")));
    this.instance.setOption(Options.NIL_WHEN_PROPERTY_NOT_FOUND, true);

    assertNull(this.instance.execute("lambda(value) -> value end(string.length)", env));
  }


  @Test
  public void testLambdaArgumentCallsFunctionLoaderOnceForDottedFunction() {
    final AtomicInteger loaderCalls = new AtomicInteger();
    final AviatorFunction identity = this.instance.getFunction("identity");
    this.instance.addFunctionLoader(new FunctionLoader() {

      @Override
      public AviatorFunction onFunctionNotFound(final String name) {
        if (!"loaded.dotted".equals(name)) {
          return null;
        }
        loaderCalls.incrementAndGet();
        return identity;
      }
    });

    assertEquals(true, this.instance.execute("lambda(f) -> f(true) end(loaded.dotted)"));
    assertEquals(1, loaderCalls.get());
  }


  @Test
  public void testLambdaArgumentUsesOverriddenJavaTypeValue() {
    AviatorFunction lambda = (AviatorFunction) this.instance.execute("lambda(value) -> value end");
    Env env = new Env();
    env.setInstance(this.instance);

    assertEquals(42, lambda.call(env, new OverriddenValueJavaType()).getValue(env));
  }


  @Test
  public void testLambdaArgumentSubclassFallsBackToRegisteredFunction() {
    AviatorFunction lambda = (AviatorFunction) this.instance.execute("lambda(f) -> f(true) end");
    Env env = new Env();
    env.setInstance(this.instance);

    assertEquals(true, lambda.call(env, new NullValueJavaType("identity")).getValue(env));
  }


  @Test
  public void testLambdaArgumentResolvesFunctionMissing() {
    final AtomicInteger loaderCalls = new AtomicInteger();
    this.instance.addFunctionLoader(new FunctionLoader() {

      @Override
      public AviatorFunction onFunctionNotFound(final String name) {
        if ("dynamic".equals(name)) {
          loaderCalls.incrementAndGet();
        }
        return null;
      }
    });
    this.instance.setFunctionMissing(new FunctionMissing() {

      @Override
      public AviatorObject onFunctionMissing(final String name, final Map<String, Object> env,
          final AviatorObject... args) {
        return new AviatorString(name);
      }
    });

    assertEquals("dynamic", this.instance.execute("lambda(f) -> f(true) end(dynamic)"));
    assertEquals(1, loaderCalls.get());
  }


  @Test
  public void testLambdaArgumentDottedFunctionDoesNotCacheCustomEnvLookup() {
    this.instance.setFunctionMissing(new FunctionMissing() {

      @Override
      public AviatorObject onFunctionMissing(final String name, final Map<String, Object> env,
          final AviatorObject... args) {
        return new AviatorString(name);
      }
    });
    ClassLookupTrackingEnv env = new ClassLookupTrackingEnv();
    env.setInstance(this.instance);

    Expression expression = this.instance.compile("lambda(f) -> f(true) end(dynamic.missing)");

    assertEquals("dynamic.missing", expression.execute(env));
    assertEquals(2, env.nonThrowingLookups.get());
    assertEquals("dynamic.missing", expression.execute(env));
    assertEquals(4, env.nonThrowingLookups.get());
  }


  @Test
  public void testFunctionArgumentLookupDoesNotHideInternalVariables() {
    Map<String, Object> env = new HashMap<String, Object>();
    env.put("x", 1);

    Object result =
        this.instance.execute("lambda(v) -> v end(__env__.x); lambda(v) -> v end(__env__)", env);

    assertTrue(result instanceof Map);
    assertEquals(1, ((Map<?, ?>) result).get("x"));
  }


  @Test
  public void testFunctionArgumentMissDoesNotInitializeClassResolutionState() throws Exception {
    Env env = new Env();
    env.setInstance(this.instance);

    assertTrue(Env.isFunctionArgumentNotFound(env.getValueForFunctionArgument("missing")));
    assertNull(getField(env, "classResolutionState"));
  }


  @Test
  public void testLambdaArgumentHonorsLegacyClassResolverOverride() {
    LegacyClassAliasEnv env = new LegacyClassAliasEnv();
    env.setInstance(this.instance);

    Object value = this.instance.execute("lambda(value) -> value end(LegacyMath.PI)", env);

    assertEquals(Math.PI, ((Double) value).doubleValue(), 0.0d);
  }


  @Test
  public void testLambdaArgumentHonorsLegacyResolverBeforeDefaultJavaLangClass() {
    LegacyClassAliasEnv env = new LegacyClassAliasEnv();
    env.setInstance(this.instance);

    Object value = new AviatorJavaType("String.MAX_VALUE").getValueForFunctionArgument(env);

    assertEquals(Integer.MAX_VALUE, value);
  }


  @Test
  public void testExpressionUsesLegacySingleArgumentClassResolverWhenBothOverloadsExist() {
    OverloadedClassAliasEnv env = new OverloadedClassAliasEnv();
    env.setInstance(this.instance);

    Object value =
        this.instance.execute("lambda(value) -> value end(OverloadedClass.MAX_VALUE)", env);

    assertEquals(Integer.MAX_VALUE, value);
    assertEquals(1, env.singleArgumentLookups.get());
    assertEquals(0, env.checkedLookups.get());
  }


  @Test
  public void testClassSymbolCacheIncludesImportContext() {
    BaseExpression expression = (BaseExpression) this.instance.compile("1");
    Env emptyEnv = new Env();
    emptyEnv.setInstance(this.instance);
    Env importedEnv = new Env();
    importedEnv.setInstance(this.instance);
    importedEnv.addSymbol("java.math.BigInteger");

    assertNull(expression.resolveClassSymbolIfPresent("BigInteger", emptyEnv));
    assertSame(BigInteger.class, expression.resolveClassSymbolIfPresent("BigInteger", importedEnv));
  }


  @Test
  public void testClassSymbolCacheSupportsContextSwitchBack() {
    BaseExpression expression = (BaseExpression) this.instance.compile("1");
    Env importedEnv = new Env();
    importedEnv.setInstance(this.instance);
    importedEnv.addSymbol("java.math.BigInteger");
    Env emptyEnv = new Env();
    emptyEnv.setInstance(this.instance);

    assertSame(BigInteger.class, expression.resolveClassSymbolIfPresent("BigInteger", importedEnv));
    assertNull(expression.resolveClassSymbolIfPresent("BigInteger", emptyEnv));
    assertSame(BigInteger.class, expression.resolveClassSymbolIfPresent("BigInteger", importedEnv));
  }


  @Test
  public void testStaticFieldReusesExpressionClassSymbolCache() throws Exception {
    this.instance.enableFeature(Feature.StaticFields);
    BaseExpression expression = (BaseExpression) this.instance.compile("Math.PI");
    Env first = new Env();
    Env second = new Env();
    first.configure(this.instance, expression, -1L, null);
    second.configure(this.instance, expression, -1L, null);

    assertEquals(Math.PI, expression.executeDirectly(first));
    Object cache = getBaseExpressionField(expression, "classSymbolCache");
    Map<?, ?> entries = (Map<?, ?>) getField(cache, "entries");
    assertEquals(1, entries.size());
    assertEquals(Math.PI, expression.executeDirectly(second));
    assertSame(cache, getBaseExpressionField(expression, "classSymbolCache"));
    assertEquals(1, entries.size());
  }


  @Test
  public void testParentImportInvalidatesChildNullClassCache() {
    Env parent = new Env();
    parent.setInstance(this.instance);
    Env child = new Env(parent);
    child.setInstance(this.instance);

    assertNull(child.resolveClassSymbolIfPresent("BigInteger", false));
    parent.addSymbol("java.math.BigInteger");

    assertSame(BigInteger.class, child.resolveClassSymbolIfPresent("BigInteger", false));
  }


  @Test
  public void testChildImportPreservesParentClassResolutionCache() throws Exception {
    Env parent = new Env();
    parent.setInstance(this.instance);
    parent.addPackageSymbol("java.util.");
    assertSame(java.util.Date.class, parent.resolveClassSymbolIfPresent("Date", false));
    Object parentState = getField(parent, "classResolutionState");
    Object parentResolvedClasses = getField(parentState, "resolvedClasses");
    Env child = new Env(parent);
    child.setInstance(this.instance);
    assertSame(parentState, getField(child, "classResolutionState"));

    child.addSymbol("java.math.BigInteger");

    Object currentParentState = getField(parent, "classResolutionState");
    assertSame(parentResolvedClasses, getField(currentParentState, "resolvedClasses"));
    assertSame(java.util.Date.class, parent.resolveClassSymbolIfPresent("Date", false));
    assertNull(getField(child, "classResolutionState"));
  }


  @Test
  public void testDeepDescendantUsesParentStateAfterParentAddsImport() {
    Env root = new Env();
    root.setInstance(this.instance);
    root.addPackageSymbol("java.util.");
    assertSame(java.util.Date.class, root.resolveClassSymbolIfPresent("Date", false));
    Env child = new Env(root);
    child.setInstance(this.instance);
    Env descendant = child;
    for (int i = 0; i < 8; i++) {
      descendant = new Env(descendant);
      descendant.setInstance(this.instance);
    }

    child.addSymbol("java.math.BigInteger");

    assertSame(BigInteger.class, descendant.resolveClassSymbolIfPresent("BigInteger", false));
    assertNull(root.resolveClassSymbolIfPresent("BigInteger", false));
  }


  @Test
  public void testDeepDescendantNegativeCacheInvalidatesAfterParentAddsImport() {
    Env root = new Env();
    root.setInstance(this.instance);
    Env child = new Env(root);
    child.setInstance(this.instance);
    Env descendant = child;
    for (int i = 0; i < 8; i++) {
      descendant = new Env(descendant);
      descendant.setInstance(this.instance);
    }
    assertNull(descendant.resolveClassSymbolIfPresent("BigInteger", false));

    child.addSymbol("java.math.BigInteger");

    assertSame(BigInteger.class, descendant.resolveClassSymbolIfPresent("BigInteger", false));
  }


  @Test
  public void testDeepDescendantRefreshesImportedContextAfterAncestorImportChanges() {
    Env root = new Env();
    root.setInstance(this.instance);
    Env child = new Env(root);
    child.setInstance(this.instance);
    child.addPackageSymbol("java.util.");
    assertSame(java.util.Date.class, child.resolveClassSymbolIfPresent("Date", false));
    Env descendant = child;
    for (int i = 0; i < 8; i++) {
      descendant = new Env(descendant);
      descendant.setInstance(this.instance);
    }
    assertNull(descendant.resolveClassSymbolIfPresent("BigInteger", false));

    root.addSymbol("java.math.BigInteger");

    assertSame(BigInteger.class, descendant.resolveClassSymbolIfPresent("BigInteger", false));
  }


  @Test
  public void testDuplicateImportedSymbolKeepsFirstOccurrenceOnly() {
    Env env = new Env();

    env.addSymbol("java.math.BigInteger");
    env.addSymbol("java.math.BigInteger");

    assertEquals(1, env.getImportedSymbols().size());
  }


  @Test
  public void testDuplicateImportedPackageDoesNotChangeContext() {
    Env env = new Env();
    env.addPackageSymbol("java.util.");
    Object context = env.getClassSymbolCacheContext();

    env.addPackageSymbol("java.util.");

    assertSame(context, env.getClassSymbolCacheContext());
  }


  @Test
  public void testClassSymbolImportsRemainSerializable() throws Exception {
    Env env = new Env();
    env.setInstance(this.instance);
    env.addSymbol("java.math.BigInteger");
    env.addPackageSymbol("java.sql.");
    assertSame(BigInteger.class, env.resolveClassSymbolIfPresent("BigInteger", false));

    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    try (ObjectOutputStream output = new ObjectOutputStream(bytes)) {
      output.writeObject(env);
    }

    Env copy;
    try (ObjectInputStream input =
        new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
      copy = (Env) input.readObject();
    }
    copy.setInstance(this.instance);
    assertEquals(1, copy.getImportedSymbols().size());
    assertSame(BigInteger.class, copy.resolveClassSymbolIfPresent("BigInteger", false));
    assertSame(java.sql.Date.class, copy.resolveClassSymbolIfPresent("Date", false));
  }


  @Test
  public void testImportedPackageOrderIsPartOfClassResolutionContext() {
    Env utilFirst = new Env();
    utilFirst.setInstance(this.instance);
    utilFirst.addPackageSymbol("java.util.");
    utilFirst.addPackageSymbol("java.sql.");
    Env sqlFirst = new Env();
    sqlFirst.setInstance(this.instance);
    sqlFirst.addPackageSymbol("java.sql.");
    sqlFirst.addPackageSymbol("java.util.");

    assertSame(java.util.Date.class, utilFirst.resolveClassSymbolIfPresent("Date", false));
    assertSame(java.sql.Date.class, sqlFirst.resolveClassSymbolIfPresent("Date", false));
  }


  @Test
  public void testEnvClassSymbolCacheStopsAdmittingAfterLimit() throws Exception {
    Env env = new Env();
    env.setInstance(this.instance);

    for (int i = 0; i < 100; i++) {
      assertNull(env.resolveClassSymbolIfPresent("MissingClass" + i, false));
    }

    Object state = getField(env, "classResolutionState");
    Map<?, ?> resolvedClasses = (Map<?, ?>) getField(state, "resolvedClasses");
    assertTrue(resolvedClasses.size() <= 64);
  }


  @Test
  public void testExpressionClassCacheStopsAdmittingAfterLimit() throws Exception {
    BaseExpression expression = (BaseExpression) this.instance.compile("1");

    for (int i = 0; i < 65; i++) {
      Env env = new Env();
      env.setInstance(this.instance);
      env.addSymbol("missing.Type" + i);
      assertNull(expression.resolveClassSymbolIfPresent("MissingClass", env));
    }

    Object cache = getBaseExpressionField(expression, "classSymbolCache");
    Map<?, ?> entries = (Map<?, ?>) getField(cache, "entries");
    assertEquals(64, entries.size());
  }


  @Test
  public void testClassSymbolCacheSeparatesConcurrentContexts() throws Exception {
    final BaseExpression expression = (BaseExpression) this.instance.compile("1");
    final Env importedEnv = new Env();
    importedEnv.setInstance(this.instance);
    importedEnv.addSymbol("java.math.BigInteger");
    final Env emptyEnv = new Env();
    emptyEnv.setInstance(this.instance);
    final CountDownLatch start = new CountDownLatch(1);
    ExecutorService executor = Executors.newFixedThreadPool(2);
    try {
      Future<?> imported = executor.submit(() -> {
        start.await();
        for (int i = 0; i < 500; i++) {
          assertSame(BigInteger.class,
              expression.resolveClassSymbolIfPresent("BigInteger", importedEnv));
        }
        return null;
      });
      Future<?> empty = executor.submit(() -> {
        start.await();
        for (int i = 0; i < 500; i++) {
          assertNull(expression.resolveClassSymbolIfPresent("BigInteger", emptyEnv));
        }
        return null;
      });

      start.countDown();
      imported.get(10, TimeUnit.SECONDS);
      empty.get(10, TimeUnit.SECONDS);
    } finally {
      executor.shutdownNow();
    }
  }


  private static Object getField(final Object target, final String name) throws Exception {
    Field field = target.getClass().getDeclaredField(name);
    field.setAccessible(true);
    return field.get(target);
  }

  private static Object getBaseExpressionField(final BaseExpression target, final String name)
      throws Exception {
    Field field = BaseExpression.class.getDeclaredField(name);
    field.setAccessible(true);
    return field.get(target);
  }


  @Test
  public void testLambdaArgumentUsesDefinedNullVariable() {
    Map<String, Object> env = new HashMap<String, Object>();
    env.put("a", null);

    assertNull(this.instance.execute("lambda(x) -> x end(a)", env));
  }


  @Test
  public void testLambdaArgumentEvaluatesNullPropertyOnce() {
    NullPropertyBean bean = new NullPropertyBean();
    Map<String, Object> env = new HashMap<String, Object>();
    env.put("bean", bean);

    assertNull(this.instance.execute("lambda(x) -> x end(bean.value)", env));
    assertEquals(1, bean.getterCalls.get());
  }


  @Test
  public void testLambdaArgumentNullPropertyPrecedesFunctionWithSameName() {
    NullPropertyBean bean = new NullPropertyBean();
    Map<String, Object> env = new HashMap<String, Object>();
    env.put("bean", bean);
    this.instance.addFunction("bean.value", this.instance.getFunction("identity"));

    assertNull(this.instance.execute("lambda(x) -> x end(bean.value)", env));
    assertEquals(1, bean.getterCalls.get());
  }


  @Test
  public void testLambdaArgumentMissingPropertyRespectsNilWhenPropertyNotFound() {
    Map<String, Object> env = new HashMap<String, Object>();
    env.put("bean", new Object());

    this.instance.setOption(Options.NIL_WHEN_PROPERTY_NOT_FOUND, true);
    assertNull(this.instance.execute("lambda(x) -> x end(bean.missing)", env));

    this.instance.setOption(Options.NIL_WHEN_PROPERTY_NOT_FOUND, false);
    try {
      this.instance.execute("lambda(x) -> x end(bean.missing)", env);
      fail();
    } catch (ExpressionRuntimeException e) {
      assertEquals("Could not find variable bean.missing", e.getMessage());
    }
  }


  @Test
  public void testLambdaArgumentMissingIndexedBeanPropertyFallsBackToFunctionMissing() {
    AviatorFunction lambda = (AviatorFunction) this.instance.execute("lambda(f) -> f(true) end");
    Env env = new Env();
    env.setInstance(this.instance);
    env.put("bean", new Object());
    this.instance.setFunctionMissing((name, runtimeEnv, args) -> new AviatorString(name));

    assertEquals("bean.missing[0]",
        lambda.call(env, new AviatorJavaType("bean.missing[0]")).getValue(env));
  }


  @Test
  public void testLambdaArgumentMissingMapPropertyThrows() {
    Map<String, Object> env = new HashMap<String, Object>();
    env.put("foo", new HashMap<String, Object>());

    try {
      this.instance.execute("lambda(value) -> value end(foo.missing)", env);
      fail();
    } catch (ExpressionRuntimeException e) {
      assertEquals("Could not find variable foo.missing", e.getMessage());
    }
  }


  @Test
  public void testLambdaArgumentMissingMapPropertyFallsBackToRegisteredFunction() {
    Map<String, Object> env = new HashMap<String, Object>();
    env.put("foo", new HashMap<String, Object>());
    this.instance.addFunction("foo.missing", this.instance.getFunction("identity"));

    assertEquals(true, this.instance.execute("lambda(f) -> f(true) end(foo.missing)", env));
  }


  @Test
  public void testLambdaArgumentExplicitNullMapPropertyPrecedesRegisteredFunction() {
    Map<String, Object> foo = new HashMap<String, Object>();
    foo.put("missing", null);
    Map<String, Object> env = new HashMap<String, Object>();
    env.put("foo", foo);
    this.instance.addFunction("foo.missing", this.instance.getFunction("identity"));

    assertNull(this.instance.execute("lambda(value) -> value end(foo.missing)", env));
  }


  @Test
  public void testLambdaArgumentExplicitNullRootPrecedesRegisteredDottedFunction() {
    Map<String, Object> env = new HashMap<String, Object>();
    env.put("string", null);
    this.instance.addFunction("string.length", this.instance.getFunction("identity"));

    try {
      this.instance.execute("lambda(f) -> f('abc') end(string.length)", env);
      fail();
    } catch (ExpressionRuntimeException e) {
      assertEquals("Could not find variable string.length", e.getMessage());
    }
  }


  @Test
  public void testLambdaArgumentExplicitNullRootRespectsNilWhenPropertyNotFound() {
    Map<String, Object> env = new HashMap<String, Object>();
    env.put("string", null);
    this.instance.addFunction("string.length", this.instance.getFunction("identity"));
    this.instance.setOption(Options.NIL_WHEN_PROPERTY_NOT_FOUND, true);

    assertNull(this.instance.execute("lambda(value) -> value end(string.length)", env));
  }


  @Test
  public void testLambdaArgumentMissingIndexedRootRespectsNilWhenPropertyNotFound() {
    assertMissingLambdaArgumentPropertySemantics("foo.missing[0].value");
  }


  private void assertMissingLambdaArgumentPropertySemantics(final String propertyName) {
    Map<String, Object> env = new HashMap<String, Object>();
    env.put("foo", new HashMap<String, Object>());

    this.instance.setOption(Options.NIL_WHEN_PROPERTY_NOT_FOUND, true);
    assertNull(this.instance.execute("lambda(x) -> x end(" + propertyName + ")", env));

    this.instance.setOption(Options.NIL_WHEN_PROPERTY_NOT_FOUND, false);
    try {
      this.instance.execute("lambda(x) -> x end(" + propertyName + ")", env);
      fail();
    } catch (ExpressionRuntimeException e) {
      assertEquals("Could not find variable " + propertyName, e.getMessage());
    }
  }


  @Test(expected = ExpressionRuntimeException.class)
  public void testLambdaArgumentThrowsForMissingVariable() {
    this.instance.execute("lambda(x) -> x end(missing)");
  }


  @Test
  public void testMissingPropertyRespectsNilWhenPropertyNotFound() {
    Map<String, Object> env = new HashMap<String, Object>();
    env.put("a", new Object());

    this.instance.setOption(Options.NIL_WHEN_PROPERTY_NOT_FOUND, true);
    assertNull(this.instance.execute("a.b", env));

    this.instance.setOption(Options.NIL_WHEN_PROPERTY_NOT_FOUND, false);
    try {
      this.instance.execute("a.b", env);
      fail();
    } catch (ExpressionRuntimeException e) {
      assertEquals("Could not find variable a.b", e.getMessage());
    }
  }


  @Test
  public void testMissingBeanPropertyDoesNotResolveSentinelClass() {
    Map<String, Object> env = new HashMap<String, Object>();
    env.put("bean", new Object());

    try {
      this.instance.execute("bean.missing.class", env);
      fail();
    } catch (ExpressionRuntimeException e) {
      assertEquals("Could not find variable bean.missing.class", e.getMessage());
    }
  }


  @Test
  public void testMissingStaticPropertyDoesNotResolveSentinelClass() {
    try {
      this.instance.execute("String.missing.class");
      fail();
    } catch (ExpressionRuntimeException e) {
      assertEquals("Could not find variable String.missing.class", e.getMessage());
    }
  }


  @Test
  public void testSandboxMode() {
    this.instance.enableSandboxMode();
    try {
      this.instance.execute("new java.util.Date()");
    } catch (UnsupportedFeatureException e) {
      // ignore
    }

    try {
      this.instance.execute("Math.abs(-1)");
    } catch (FunctionNotFoundException e) {
      // ignore
    }

    try {
      this.instance.execute("System.exit(1)");
    } catch (FunctionNotFoundException e) {
      // ignore
    }

    try {
      this.instance.execute("Math.PI");
    } catch (ExpressionRuntimeException e) {
      // ignore
    }
    try {
      this.instance.execute("while(true) {}");
    } catch (ExpressionRuntimeException e) {
      // ignore
    }
    try {
      assertNull(this.instance.execute("__env__"));
    } catch (UnsupportedFeatureException e) {

    }
  }

  @Test
  public void testIssue549() {
    Expression exp = instance.compile(
        "let appkey = get_appkey(\"com.sankuai.aaa.bbb.ccc\"); if appkey != nil{ return appkey.serviceLevel; } return nil;");
    assertTrue(exp.getVariableNames().isEmpty());
    assertTrue(exp.getVariableFullNames().isEmpty());

    exp = instance.compile("if appkey != nil{ return appkey.serviceLevel; } return nil;");
    assertEquals(Arrays.asList("appkey"), exp.getVariableNames());
    assertEquals(Arrays.asList("appkey"), exp.getVariableFullNames());
  }

  @Test
  public void testIssue476() {
    Expression expr = instance.compile("let abc = new String('abc');");
    assertTrue(expr.getVariableFullNames().isEmpty());
    expr = instance.compile("let abc = new String('abc'); abc + x");
    assertEquals(expr.getVariableFullNames(), Arrays.asList("x"));
  }

  @Test(expected = TimeoutException.class)
  public void testEvalTimeout() {
    this.instance.execute("while(true) { }");
  }

  @Test
  public void testEvalTimeoutAndTryAgain() throws Exception {
    Expression exp = this.instance.compile("Thread.sleep(120); a + 1");
    try {
      exp.execute(exp.newEnv("a", 2));
    } catch (TimeoutException e) {
      assertTrue(e.getMessage().contains("Expression execution timed out, exceeded: 100 ms"));
      // ignore
    }
    this.instance.setOption(Options.EVAL_TIMEOUT_MS, 200);
    assertEquals(exp.execute(exp.newEnv("a", 2)), 3);
    Thread.sleep(500);
    assertEquals(exp.execute(exp.newEnv("a", 2)), 3);
  }

  @SuppressWarnings("unchecked")
  @Test
  public void testIssue466() {
    this.instance.addOpFunction(OperatorType.ADD, new AbstractFunction() {

      @Override
      public AviatorObject call(final Map<String, Object> env, final AviatorObject arg1,
          final AviatorObject arg2) {
        Map<String, Object> test = new HashMap<String, Object>();
        test.put("test", "123");
        return AviatorRuntimeJavaType.valueOf(test);
      }

      @Override
      public String getName() {
        return OperatorType.ADD.getToken();
      }
    });

    Expression compiledExp = this.instance.compile("10000+ 20000 ");
    Object result = compiledExp.execute();
    assertTrue(result instanceof HashMap);
    assertEquals("123", ((Map<String, Object>) result).get("test"));
  }

  @Test
  public void testAliasOperator() {
    this.instance.aliasOperator(OperatorType.AND, "and");
    this.instance.aliasOperator(OperatorType.OR, "或者");
    assertTrue((boolean) this.instance.execute("1==1 && 2==2"));
    assertTrue((boolean) this.instance.execute("1==1 and 2==2"));
    assertTrue((boolean) this.instance.execute("1==3 || 2==2"));
    assertTrue((boolean) this.instance.execute("1==3 或者 2==2"));

    assertTrue((boolean) this.instance.execute("a = (1==3 或者 2==2); a"));

    assertFalse((boolean) this.instance.execute("a = (1==3 或者 2==2) and b == 3; a",
        AviatorEvaluator.newEnv("b", 4)));
    assertTrue((boolean) this.instance.execute("a = (1==3 或者 2==2) and b == 3; a",
        AviatorEvaluator.newEnv("b", 3)));
    try {
      this.instance.aliasOperator(OperatorType.ASSIGNMENT, "assign");
      fail();
    } catch (IllegalArgumentException e) {

    }
  }

  @Test
  public void testClassAllowList() {
    final HashSet<Object> classes = new HashSet<>();
    classes.add(ArrayBlockingQueue.class);
    this.instance.setOption(Options.ALLOWED_CLASS_SET, classes);
    try {
      this.instance.execute("new java.util.Date()");
      fail();
    } catch (ExpressionRuntimeException e) {
      assertEquals(
          "`class java.util.Date` is not in allowed class set, check Options.ALLOWED_CLASS_SET",
          e.getMessage());
    }

    try {
      this.instance.execute("new String()");
      fail();
    } catch (ExpressionRuntimeException e) {
      assertEquals(
          "`class java.lang.String` is not in allowed class set, check Options.ALLOWED_CLASS_SET",
          e.getMessage());
    }

    this.instance.execute("try {} catch(IllegalArgumentException e) {}");
    assertTrue(this.instance
        .execute("new java.util.concurrent.ArrayBlockingQueue(10)") instanceof ArrayBlockingQueue);

    // recover default value of option ALLOWED_CLASS_SET after test
    this.instance.getOptionValue(Options.ALLOWED_CLASS_SET).classes = null;
  }

  @Test
  public void testAssignableClazzWhiteList() {
    final HashSet<Object> classes = new HashSet<>();
    classes.add(List.class);
    this.instance.setOption(Options.ASSIGNABLE_ALLOWED_CLASS_SET, classes);

    try {
      this.instance.execute("new java.util.Date()");
      fail();
    } catch (ExpressionRuntimeException e) {
      assertEquals(
          "`class java.util.Date` is not in allowed class set, check Options.ALLOWED_CLASS_SET",
          e.getMessage());
    }

    List res = (List) this.instance.execute("l = new java.util.ArrayList();seq.add(l,1);l");
    assertEquals(1, res.size());
    assertEquals(Integer.valueOf(1), res.get(0));

    List res2 = (List) this.instance.execute("l = new java.util.LinkedList();seq.add(l,1);l");
    assertEquals(1, res2.size());
    assertEquals(Integer.valueOf(1), res2.get(0));

    // recover default value of option ALLOWED_CLASS_SET after test
    this.instance.getOptionValue(Options.ASSIGNABLE_ALLOWED_CLASS_SET).classes = null;
  }

  @Test
  public void testIssue237() {
    this.instance.setOption(Options.ALWAYS_PARSE_INTEGRAL_NUMBER_INTO_DECIMAL, true);
    Map<String, Object> env = AviatorEvaluator.newEnv("a", new Object[] {1, 2, 3});
    assertEquals(1, this.instance.execute("a[0]", env));
    assertEquals(2, this.instance.execute("a[1.1]", env));
    assertEquals(3, this.instance.execute("a[2.0M]", env));
  }

  @Test
  public void testCompileStringSegments() {
    StringSegments segs = this.instance.compileStringSegments("#test");
    assertTrue(segs.isEmpty());

    segs = this.instance.compileStringSegments("#test#.");
    assertTrue(segs.isEmpty());

    segs = this.instance.compileStringSegments("#test#.#");
    assertTrue(segs.isEmpty());


    segs = this.instance.compileStringSegments("#test#{a}");
    assertFalse(segs.isEmpty());
    try {
      segs.toString(AviatorEvaluator.newEnv(), null);
      fail();
    } catch (ExpressionRuntimeException e) {
      assertEquals("Could not find variable a", e.getMessage());
    }
    assertEquals("#test1", segs.toString(AviatorEvaluator.newEnv("a", 1), null));
  }

  @Test
  public void testEnvProcessor() {
    EnvProcessor processor = new EnvProcessor() {

      @Override
      public void beforeExecute(final Map<String, Object> env, final Expression script) {
        env.put("test", true);
      }

      @Override
      public void afterExecute(final Map<String, Object> env, final Expression script) {
        env.put("test", false);
      }
    };
    assertNull(((Map<String, Object>) this.instance.execute("__env__")).get("test"));
    this.instance.setEnvProcessor(processor);
    assertSame(this.instance.getEnvProcessor(), processor);

    assertEquals(true, this.instance.execute("test"));
    assertEquals(1, this.instance.execute("test ? 1 : 2"));
    assertEquals(false, ((Map<String, Object>) this.instance.execute("__env__")).get("test"));
  }

  @Test
  public void testIssue245() {
    // test EQ
    this.instance.addOpFunction(OperatorType.EQ, new AbstractFunction() {


      @Override
      public AviatorObject call(final Map<String, Object> env, final AviatorObject arg1,
          final AviatorObject arg2) {
        if (!arg1.getValue(env).equals(arg2.getValue(env))) {
          return AviatorBoolean.TRUE;
        }
        return AviatorBoolean.FALSE;
      }

      @Override
      public String getName() {
        return OperatorType.EQ.getToken();
      }
    });

    assertFalse((boolean) this.instance.execute("1==1"));
    assertTrue((boolean) this.instance.execute("0==1"));
    assertFalse((boolean) this.instance.execute("a==b", AviatorEvaluator.newEnv("a", 1, "b", 1)));
    assertTrue((boolean) this.instance.execute("a==b", AviatorEvaluator.newEnv("a", 1, "b", 0)));

    // test Assignment
    assertEquals(1, this.instance.execute("a=b", AviatorEvaluator.newEnv("a", 1, "b", 1)));
    assertEquals(2, this.instance.execute("a=b", AviatorEvaluator.newEnv("a", 1, "b", 2)));

    this.instance.addOpFunction(OperatorType.ASSIGNMENT, new AbstractFunction() {


      @Override
      public AviatorObject call(final Map<String, Object> env, final AviatorObject arg1,
          final AviatorObject arg2) {
        int c = arg1.compare(arg2, env);
        return AviatorBoolean.valueOf(c == 0);
      }

      @Override
      public String getName() {
        return OperatorType.ASSIGNMENT.getToken();
      }
    });

    assertTrue((boolean) this.instance.execute("1=1"));
    assertFalse((boolean) this.instance.execute("0=1"));
    assertTrue((boolean) this.instance.execute("a=b", AviatorEvaluator.newEnv("a", 1, "b", 1)));
    assertFalse((boolean) this.instance.execute("a=b", AviatorEvaluator.newEnv("a", 1, "b", 0)));
    assertFalse((boolean) this.instance.execute("a=b", AviatorEvaluator.newEnv("a", 1, "b", 2)));
    assertFalse((boolean) this.instance.execute("a=b",
        AviatorEvaluator.newEnv("a", "hello", "b", "world")));
    assertTrue((boolean) this.instance.execute("a=b",
        AviatorEvaluator.newEnv("a", "hello", "b", "hello")));
  }

  @Test
  public void testMaxLoopCount() {
    this.instance.setOption(Options.MAX_LOOP_COUNT, 3);
    assertEquals(6,
        this.instance.execute("let sum = 0; for x in range(1, 4) { sum = sum + x; } return sum;"));
    try {
      assertEquals(10, this.instance
          .execute("let sum = 0; for x in range(1, 5) { sum = sum + x; } return sum;"));
      fail();
    } catch (ExpressionRuntimeException e) {
      assertEquals("Overflow max loop count: 3", e.getMessage());
    }

    assertEquals(6, this.instance.execute("reduce(range(1, 4), +, 0)"));
    try {
      assertEquals(10, this.instance.execute("reduce(range(1, 5), +, 0)"));
      fail();
    } catch (ExpressionRuntimeException e) {
      assertEquals("Overflow max loop count: 3", e.getMessage());
    }
  }

  @Test
  public void testNewInstance() {
    assertNotSame(this.instance, AviatorEvaluator.newInstance());
  }

  @Test
  public void testInternalVars() {
    Map<String, Object> env = new HashMap<>();

    Map<String, Object> theEnv = (Map<String, Object>) this.instance.execute("__env__", env);
    assertTrue(env.isEmpty());
    assertNotNull(theEnv.get(Constants.EXP_VAR));
    assertSame(this.instance, theEnv.get(Constants.INSTANCE_VAR));
    assertSame(theEnv, theEnv.get(Constants.ENV_VAR));
    System.out.println(theEnv);
  }

  @Test
  public void testEnableDisableFeature() {
    assertTrue(
        this.instance.getOptionValue(Options.FEATURE_SET).featureSet.contains(Feature.Assignment));
    this.instance.disableFeature(Feature.Assignment);
    assertFalse(
        this.instance.getOptionValue(Options.FEATURE_SET).featureSet.contains(Feature.Assignment));
    this.instance.enableFeature(Feature.Assignment);
    assertTrue(
        this.instance.getOptionValue(Options.FEATURE_SET).featureSet.contains(Feature.Assignment));
  }

  @Test
  public void testFunctionMissing() {
    this.instance.setFunctionMissing(new FunctionMissing() {

      @Override
      public AviatorObject onFunctionMissing(final String name, final Map<String, Object> env,
          final AviatorObject... args) {
        // Returns the missing function name.
        return new AviatorString(name);
      }
    });

    assertEquals("test", this.instance.execute("test()"));
    assertEquals("abc", this.instance.execute("abc(1,2)"));
  }


  @Test
  public void testAddInstanceMethods() throws Exception {
    assertTrue(this.instance.addInstanceFunctions("ss", String.class).size() > 0);
    assertEquals(2, this.instance.execute("ss.indexOf('hello','l')"));
    assertEquals(3, this.instance.execute("ss.lastIndexOf('hello','l')"));
    assertEquals("hello".compareToIgnoreCase("heLLo"),
        this.instance.execute("ss.compareToIgnoreCase('hello', 'heLLo')"));
    assertFalse((boolean) this.instance.execute("ss.startsWith('hello','l')"));
    assertTrue((boolean) this.instance.execute("ss.endsWith('hello','o')"));

    byte[] bs = (byte[]) this.instance.execute("ss.getBytes(\"hello world\")");
    assertEquals("hello world", new String(bs));
  }

  @Test
  public void testImportFunctions() throws Exception {
    List<String> added = this.instance.importFunctions(String.class);
    assertTrue(added.size() > 0);
    assertEquals(2, this.instance.execute("String.indexOf('hello','l')"));
    assertEquals(3, this.instance.execute("String.lastIndexOf('hello','l')"));
    assertEquals("hello".compareToIgnoreCase("heLLo"),
        this.instance.execute("String.compareToIgnoreCase('hello', 'heLLo')"));
    assertFalse((boolean) this.instance.execute("String.startsWith('hello','l')"));
    assertTrue((boolean) this.instance.execute("String.endsWith('hello','o')"));

    byte[] bs = (byte[]) this.instance.execute("String.getBytes(\"hello world\")");
    assertEquals("hello world", new String(bs));
  }

  @Test
  public void testImportAnnotation() throws Exception {
    List<String> added = this.instance.importFunctions(TestUtils.class);
    assertTestUtilsStaticMethods(added);
  }

  @Test
  public void testAnnotations() throws Exception {
    List<String> added = this.instance.addInstanceFunctions("test", TestUtils.class);
    System.out.println(added);
    assertTrue(added.size() > 1);
    assertTrue(added.contains("test.is_empty"));

    TestUtils t = new TestUtils();
    Map<String, Object> env = new HashMap<>();
    env.put("t", t);
    assertTrue((boolean) this.instance.execute("test.is_empty(t, '')", env));
    assertFalse((boolean) this.instance.execute("test.is_empty(t, t)", env));
    try {
      this.instance.execute("test.is_empty(t, 0)", env);
      fail();
    } catch (Exception e) {
      assertEquals(
          "No matching method is_empty found taking 1 args for class com.googlecode.aviator.utils.TestUtils",
          e.getMessage());
    }
  }

  @Test
  public void testAddStaticFunctions() throws Exception {
    assertTrue(this.instance.addStaticFunctions("str", StringUtils.class).size() > 0);
    assertTrue((boolean) this.instance.execute("str.hasText('3')"));

    Map<String, Object> env = new HashMap<>();
    env.put("a", new StringBuffer("test"));
    env.put("b", new StringBuilder("test"));
    env.put("c", "");
    assertTrue((boolean) this.instance.execute("str.hasText(a)", env));
    assertTrue((boolean) this.instance.execute("str.hasText(b)", env));
    assertFalse((boolean) this.instance.execute("str.hasText(c)", env));


    List<String> added = this.instance.addStaticFunctions("test", TestUtils.class);
    assertTestUtilsStaticMethods(added);
  }


  private void assertTestUtilsStaticMethods(final List<String> added) {
    assertEquals(5, added.size());
    assertTrue(added.contains("test.add"));
    assertTrue(added.contains("test.assertNotNull"));
    assertTrue(added.contains("test.fib"));
    assertTrue(added.contains("test.join"));
    assertTrue(added.contains("test.join2"));

    assertEquals("str", this.instance.execute("test.assertNotNull('abc')"));
    assertEquals("num", this.instance.execute("test.assertNotNull(3)"));
    assertEquals("num", this.instance.execute("test.assertNotNull(3.14)"));
    assertEquals(3L, this.instance.execute("test.add(1,2)"));
    assertEquals(6L, this.instance.execute("test.add(4N,2)"));

    assertEquals(1L, this.instance.execute("test.fib(1)"));
    assertEquals(0L, this.instance.execute("test.fib(0)"));
    assertEquals(55L, this.instance.execute("test.fib(10)"));

    assertEquals("hello,dennis",
        this.instance.execute("test.join(seq.array(java.lang.String, 'hello','dennis'))"));
    assertEquals("hello,dennis",
        this.instance.execute("test.join2(seq.array(java.lang.String, 'hello','dennis'))"));

    assertEquals("hello,dennis",
        this.instance.execute("test.join('hello',seq.array(java.lang.String, 'dennis'))"));

    try {
      this.instance.execute("test.dadd(3.2,2.0)");
      fail();
    } catch (Exception e) {
      assertEquals("Function not found: test.dadd", e.getMessage());
    }

    try {
      this.instance.execute("test.sub(3,2)");
      fail();
    } catch (Exception e) {
      assertEquals("Function not found: test.sub", e.getMessage());
    }

    try {
      this.instance.execute("test.assertNotNull(lambda() -> 3 end)");
      fail();
    } catch (Exception e) {
      assertEquals("No matching method assertNotNull found taking 1 args", e.getMessage());
    }
  }

  @Test
  public void testInstanceCustomFunctions() {
    this.instance.defineFunction("add", "lambda(x,y) -> println(__env__);x + y end");
    assertEquals(7, this.instance.execute("add(3,4)"));
    try {
      AviatorEvaluator.newInstance().exec("add(3,4)");
      fail();
    } catch (ExpressionRuntimeException e) {
      assertTrue(true);
    }
    assertEquals(17, this.instance.execute("add(8,9)"));
    assertEquals(17, this.instance.exec("add(x,9)", 8));
    try {
      AviatorEvaluator.newInstance().exec("add(1,y)", 3);
      fail();
    } catch (ExpressionRuntimeException e) {
      assertTrue(true);
    }
  }

  @Test
  public void testInstanceCustomOperator() {
    AviatorFunction func = (AviatorFunction) this.instance.execute("lambda(x,y) -> x-y end");
    this.instance.addOpFunction(OperatorType.ADD, func);
    assertEquals(-1, this.instance.execute("3+4"));
    assertEquals(7, AviatorEvaluator.execute("3+4"));
    assertEquals(7, AviatorEvaluator.newInstance().execute("3+4"));
  }

  @Test
  public void testInstanceOptions() {
    this.instance.setOption(Options.TRACE_EVAL, true);
    assertTrue((boolean) this.instance.getOption(Options.TRACE_EVAL));
    assertFalse((boolean) AviatorEvaluator.newInstance().getOption(Options.TRACE_EVAL));
  }


  @Test
  public void testCompileWithoutCache() {
    Expression exp1 = this.instance.compile("1+3");
    Expression exp2 = this.instance.compile("1+3");
    assertNotNull(exp1);
    assertNotNull(exp2);
    assertNotSame(exp1, exp2);

    assertEquals(4, exp1.execute(null));
    assertEquals(4, exp2.execute(null));
  }


  @Test
  public void testDefaultOptionValues() {
    assertEquals(this.instance.getOption(Options.TRACE_EVAL), false);
    assertEquals(this.instance.getOption(Options.FEATURE_SET), Feature.getFullFeatures());
    assertEquals(this.instance.getOption(Options.ALWAYS_PARSE_FLOATING_POINT_NUMBER_INTO_DECIMAL),
        false);
    assertEquals(this.instance.getOption(Options.OPTIMIZE_LEVEL), AviatorEvaluator.EVAL);
    assertEquals(this.instance.getOption(Options.MATH_CONTEXT), MathContext.DECIMAL128);
  }


  @Test
  public void testSetOptions() {
    try {
      this.instance.setOption(Options.FEATURE_SET, Feature.getCompatibleFeatures());
      assertEquals(this.instance.getOption(Options.FEATURE_SET), Feature.getCompatibleFeatures());
      this.instance.setOption(Options.OPTIMIZE_LEVEL, AviatorEvaluator.COMPILE);
      assertEquals(this.instance.getOption(Options.OPTIMIZE_LEVEL), AviatorEvaluator.COMPILE);
    } finally {
      this.instance.setOption(Options.FEATURE_SET, Feature.getFullFeatures());
      this.instance.setOption(Options.OPTIMIZE_LEVEL, AviatorEvaluator.EVAL);
    }
  }


  @Test
  public void testExec() {
    String exp1 = "b-c+a";
    String exp2 = "2*3.14*(R-r)+b/c";
    String exp3 = "f>d?k:a";
    String exp4 = "map.a > map.b ? list[0][1]: y";
    assertEquals(8, this.instance.exec(exp1, 6, 2, 4));
    assertEquals(104, this.instance.exec(exp1, 99, 3, 8));
    assertEquals(1.14d, this.instance.exec(exp1, 3.14, 3, 1));
    assertEquals(6.28, this.instance.exec(exp2, 4, 3, 0, 100));
    assertEquals(13.304d, this.instance.exec(exp2, 5, 3.2, 4, 2.0));
    assertEquals(3.14d, this.instance.exec(exp3, 2, 1, 3.14, 9));
    assertEquals(9, this.instance.exec(exp3, 1, 2, 3.14, 9));

    Map<String, Integer> map = new HashMap<String, Integer>();
    map.put("a", 100);
    map.put("b", 99);
    int[][] list = new int[1][2];
    list[0] = new int[2];
    list[0][1] = 2000;
    int y = 999;
    assertEquals(2000L, this.instance.exec(exp4, map, list, y));
    map.put("a", 99);
    assertEquals(999L, this.instance.exec(exp4, map, list, y));
  }


  @Test(expected = IllegalArgumentException.class)
  public void testExecIllegalArguments() {
    this.instance.exec("a-b+c", 1, 2);
  }


  @Test
  public void testCompileCache() {
    assertEquals(0, this.instance.getExpressionCacheSize());
    assertFalse(this.instance.isExpressionCached("1+3"));
    Expression exp1 = this.instance.compile("1+3", true);
    Expression exp2 = this.instance.compile("1+3", true);
    assertEquals(1, this.instance.getExpressionCacheSize());
    assertTrue(this.instance.isExpressionCached("1+3"));
    assertNotNull(exp1);
    assertNotNull(exp2);
    assertSame(exp1, exp2);

    assertEquals(4, exp1.execute(null));
    assertEquals(4, exp2.execute(null));
  }


  @Test
  public void testInvalidateCache() {
    Expression exp1 = this.instance.compile("1+3", true);
    Expression exp2 = this.instance.compile("1+3", true);
    assertNotNull(exp1);
    assertNotNull(exp2);
    assertSame(exp1, exp2);
    assertEquals(1, this.instance.getExpressionCacheSize());
    assertTrue(this.instance.isExpressionCached("1+3"));

    this.instance.invalidateCache("1+3");
    assertFalse(this.instance.isExpressionCached("1+3"));
    assertEquals(0, this.instance.getExpressionCacheSize());
    Expression exp3 = this.instance.compile("1+3", true);
    assertNotSame(exp1, exp3);
    assertEquals(1, this.instance.getExpressionCacheSize());
    assertTrue(this.instance.isExpressionCached("1+3"));

    assertEquals(4, exp1.execute(null));
    assertEquals(4, exp2.execute(null));

    assertEquals(4, exp3.execute(null));

  }


  @Test
  public void evaluatorWithoutCache() {
    Map<String, Object> env = new HashMap<String, Object>();
    env.put("a", "hello");
    env.put("b", " world");
    assertEquals("hello world", this.instance.execute("a+b", env));
  }


  @Test
  public void evaluatorWithCache() {
    Map<String, Object> env = new HashMap<String, Object>();
    env.put("a", "hello");
    env.put("b", " world");
    assertEquals("hello world", this.instance.execute("a+b", env, true));
  }

  @Test
  public void evaluatorWithSpecifiedCacheKey() {
    Map<String, Object> env = new HashMap<>();
    env.put("a", "hello");
    env.put("b", " world");
    assertEquals("hello world", this.instance.execute("key", "a + b", env, true));
    final Expression expression = this.instance.getCachedExpressionByKey("key");
    assertNotNull(expression);
    assertEquals("hello world", expression.execute(env));
  }


  @Test(expected = UnsupportedFeatureException.class)
  public void testDisableAssignment() {
    this.instance.disableFeature(Feature.Assignment);
    try {
      this.instance.execute("a=3");
    } finally {
      this.instance.enableFeature(Feature.Assignment);
    }
  }

  @Test
  public void testTraceEval() throws Exception {
    this.instance.setOption(Options.TRACE_EVAL, true);
    ByteArrayOutputStream bs = new ByteArrayOutputStream();
    this.instance.setTraceOutputStream(bs);
    try {
      this.instance.execute("string.replace_all('hello','l','c') + ' world'");
      String output = new String(bs.toByteArray());
      assertEquals(
          "[Aviator TRACE] Func   : string.replace_all(<String, hello>,<String, l>,<String, c>)\n"
              + "[Aviator TRACE] Result : <String, hecco>\n"
              + "[Aviator TRACE]          <String, hecco> + <String,  world> => <String, hecco world>\n"
              + "[Aviator TRACE] Result : hecco world\n",
          output);
    } finally {
      this.instance.setOption(Options.TRACE_EVAL, false);
      this.instance.setTraceOutputStream(System.out);
    }
  }

  @Test(expected = CompileExpressionErrorException.class)
  public void testValidate1() {
    this.instance.validate("");
  }


  @Test(expected = ExpressionSyntaxErrorException.class)
  public void testValidate2() {
    this.instance.validate("s = lambda(x) -> lambda(y) -> x + y end; s(3)(4)");
  }

  @Test
  public void testIssue278() {
    if (this.instance.isFeatureEnabled(Feature.If)) {
      this.instance.validate("if(true) {println('in body')}");
    }
    if (this.instance.isFeatureEnabled(Feature.ForLoop)) {
      this.instance.validate("for x in range(0,3) {println(x)}");
    }
  }

  @Test(expected = CompileExpressionErrorException.class)
  public void compileBlankExpression1() {
    this.instance.compile("");
  }


  @Test(expected = IllegalArgumentException.class)
  public void testSetNullMathContext() {
    this.instance.setOption(Options.MATH_CONTEXT, null);
  }


  @Test(expected = CompileExpressionErrorException.class)
  public void compileBlankExpression2() {
    this.instance.compile("    ");
  }


  @Test(expected = CompileExpressionErrorException.class)
  public void executeBlankExpression1() {
    this.instance.execute("", null);
  }


  @Test(expected = CompileExpressionErrorException.class)
  public void executeBlankExpression2() {
    this.instance.execute("    ");
  }

  @Test
  public void testIf() {
    assertEquals(3, this.instance.execute("if(true) { 3 } else { 4} "));
  }

  @Test
  public void testReturn() {
    assertEquals("hello", this.instance.execute("return 'hello';"));
  }


  @Test
  public void testFor() {
    assertEquals(45,
        this.instance.execute("sum = 0; for x in range(0, 10) { sum = sum + x ;} return sum;"));
  }

  @Test
  public void testWhile() {
    assertEquals(45, this.instance
        .execute("sum = 0; x = 0; while(x < 10) { sum = sum + x ; x = x + 1;} return sum;"));
  }

  @Test
  public void testLet() {
    assertEquals(1, this.instance.execute("let x =1 ; { let x = 2 ; } return x;"));
  }

  @Test
  public void testFn() {
    assertEquals(6, this.instance.execute("fn square(x) { x * 2 }  square(3)"));
  }
}

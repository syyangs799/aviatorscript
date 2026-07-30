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
package com.googlecode.aviator.runtime.type;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.regex.Pattern;
import com.googlecode.aviator.AviatorEvaluatorInstance;
import com.googlecode.aviator.BaseExpression;
import com.googlecode.aviator.FunctionMissing;
import com.googlecode.aviator.Options;
import com.googlecode.aviator.exception.CompareNotSupportedException;
import com.googlecode.aviator.exception.ExpressionRuntimeException;
import com.googlecode.aviator.exception.NoSuchPropertyException;
import com.googlecode.aviator.lexer.SymbolTable;
import com.googlecode.aviator.runtime.RuntimeFunctionDelegator;
import com.googlecode.aviator.runtime.RuntimeUtils;
import com.googlecode.aviator.runtime.function.DispatchFunction;
import com.googlecode.aviator.runtime.function.LambdaFunction;
import com.googlecode.aviator.runtime.type.AviatorRuntimeJavaElementType.ContainerType;
import com.googlecode.aviator.utils.ArrayUtils;
import com.googlecode.aviator.utils.Constants;
import com.googlecode.aviator.utils.Env;
import com.googlecode.aviator.utils.Reflector;
import com.googlecode.aviator.utils.TypeUtils;

/**
 * Aviator variable
 *
 * @author dennis
 *
 */
public class AviatorJavaType extends AviatorObject {
  private static final long serialVersionUID = -4353225521490659987L;
  protected String name;
  private boolean containsDot;
  private String[] subNames;
  private SymbolTable symbolTable;

  private void readObject(ObjectInputStream input) throws ClassNotFoundException, IOException {
    String name = (String) input.readObject();
    SymbolTable symbolTable = (SymbolTable) input.readObject();
    init(name, symbolTable);
  }

  private void writeObject(ObjectOutputStream output) throws IOException {
    output.writeObject(this.name);
    output.writeObject(this.symbolTable);
  }

  @Override
  public AviatorType getAviatorType() {
    return AviatorType.JavaType;
  }

  public String getName() {
    return this.name;
  }

  public AviatorJavaType(final String name) {
    this(name, null);
  }

  public AviatorJavaType(final String name, final SymbolTable symbolTable) {
    super();
    init(name, symbolTable);
  }

  private void init(final String name, final SymbolTable symbolTable) {
    if (name != null) {
      String rName = reserveName(name);
      if (rName != null) {
        this.name = rName;
      } else {
        if (symbolTable != null) {
          this.name = symbolTable.reserve(name).getLexeme();
        } else {
          this.name = name;
        }
      }
      this.containsDot = this.name.contains(".");
    } else {
      this.name = null;
      this.containsDot = false;
    }
    this.symbolTable = symbolTable;
  }

  /**
   * Reserved special var names, return null if not successes.
   *
   * @param name
   * @return
   */
  public static String reserveName(final String name) {
    if (Constants.ENV_VAR.equals(name)) {
      return Constants.ENV_VAR;
    } else if (Constants.ReducerEmptyVal.getLexeme().equals(name)) {
      return Constants.ReducerEmptyVal.getLexeme();
    } else if (Constants.FUNC_ARGS_VAR.equals(name)) {
      return Constants.FUNC_ARGS_VAR;
    } else if (Constants.REDUCER_LOOP_VAR.equals(name)) {
      return Constants.REDUCER_LOOP_VAR;
    } else if (Constants.INSTANCE_VAR.equals(name)) {
      return Constants.INSTANCE_VAR;
    } else if (Constants.EXP_VAR.equals(name)) {
      return Constants.EXP_VAR;
    } else {
      return null;
    }
  }

  @Override
  public AviatorObject deref(final Map<String, Object> env) {
    return AviatorRuntimeJavaType.valueOf(getValue(env));
  }

  @Override
  public AviatorObject div(final AviatorObject other, final Map<String, Object> env) {
    final Object value = getValue(env);
    switch (other.getAviatorType()) {
      case BigInt:
      case Decimal:
      case Long:
      case Double:
        if (value instanceof Number) {
          AviatorNumber aviatorNumber = AviatorNumber.valueOf(value);
          return aviatorNumber.div(other, env);
        } else {
          return super.div(other, env);
        }
      case JavaType:
        if (value instanceof Number) {
          AviatorNumber thisAviatorNumber = AviatorNumber.valueOf(value);
          return thisAviatorNumber.div(other, env);
        } else {
          return super.div(other, env);
        }
      default:
        return super.div(other, env);
    }
  }

  @Override
  public AviatorObject match(final AviatorObject other, final Map<String, Object> env) {
    Object val = getValue(env);
    if (val instanceof Pattern) {
      return new AviatorPattern((Pattern) val).match(other, env);
    } else {
      return super.match(other, env);
    }
  }

  @Override
  public AviatorObject bitAnd(final AviatorObject other, final Map<String, Object> env) {
    final Object value = getValue(env);
    switch (other.getAviatorType()) {
      case BigInt:
      case Decimal:
      case Long:
      case Double:
        if (value instanceof Number) {
          AviatorNumber aviatorNumber = AviatorNumber.valueOf(value);
          return aviatorNumber.bitAnd(other, env);
        } else {
          return super.bitAnd(other, env);
        }
      case JavaType:
        if (value instanceof Number) {
          AviatorNumber thisAviatorNumber = AviatorNumber.valueOf(value);
          return thisAviatorNumber.bitAnd(other, env);
        } else {
          return super.bitAnd(other, env);
        }
      default:
        return super.bitAnd(other, env);
    }
  }

  @Override
  public AviatorObject bitNot(final Map<String, Object> env) {
    final Object value = getValue(env);
    if (value instanceof Number) {
      return AviatorNumber.valueOf(value).bitNot(env);
    } else {
      return super.bitNot(env);
    }
  }

  @Override
  public AviatorObject bitOr(final AviatorObject other, final Map<String, Object> env) {
    final Object value = getValue(env);
    switch (other.getAviatorType()) {
      case BigInt:
      case Decimal:
      case Long:
      case Double:
        if (value instanceof Number) {
          AviatorNumber aviatorNumber = AviatorNumber.valueOf(value);
          return aviatorNumber.bitOr(other, env);
        } else {
          return super.bitOr(other, env);
        }
      case JavaType:
        if (value instanceof Number) {
          AviatorNumber thisAviatorNumber = AviatorNumber.valueOf(value);
          return thisAviatorNumber.bitOr(other, env);
        } else {
          return super.bitOr(other, env);
        }
      default:
        return super.bitOr(other, env);
    }
  }

  @Override
  public AviatorObject bitXor(final AviatorObject other, final Map<String, Object> env) {
    final Object value = getValue(env);
    switch (other.getAviatorType()) {
      case BigInt:
      case Decimal:
      case Long:
      case Double:
        if (value instanceof Number) {
          AviatorNumber aviatorNumber = AviatorNumber.valueOf(value);
          return aviatorNumber.bitXor(other, env);
        } else {
          return super.bitXor(other, env);
        }
      case JavaType:
        if (value instanceof Number) {
          AviatorNumber thisAviatorNumber = AviatorNumber.valueOf(value);
          return thisAviatorNumber.bitXor(other, env);
        } else {
          return super.bitXor(other, env);
        }
      default:
        return super.bitXor(other, env);
    }
  }

  @Override
  public AviatorObject shiftLeft(final AviatorObject other, final Map<String, Object> env) {
    final Object value = getValue(env);
    switch (other.getAviatorType()) {
      case BigInt:
      case Decimal:
      case Long:
      case Double:
        if (value instanceof Number) {
          AviatorNumber aviatorNumber = AviatorNumber.valueOf(value);
          return aviatorNumber.shiftLeft(other, env);
        } else {
          return super.shiftLeft(other, env);
        }
      case JavaType:
        if (value instanceof Number) {
          AviatorNumber thisAviatorNumber = AviatorNumber.valueOf(value);
          return thisAviatorNumber.shiftLeft(other, env);
        } else {
          return super.shiftLeft(other, env);
        }
      default:
        return super.shiftLeft(other, env);
    }
  }

  @Override
  public AviatorObject shiftRight(final AviatorObject other, final Map<String, Object> env) {
    final Object value = getValue(env);
    switch (other.getAviatorType()) {
      case BigInt:
      case Decimal:
      case Long:
      case Double:
        if (value instanceof Number) {
          AviatorNumber aviatorNumber = AviatorNumber.valueOf(value);
          return aviatorNumber.shiftRight(other, env);
        } else {
          return super.shiftRight(other, env);
        }
      case JavaType:
        if (value instanceof Number) {
          AviatorNumber thisAviatorNumber = AviatorNumber.valueOf(value);
          return thisAviatorNumber.shiftRight(other, env);
        } else {
          return super.shiftRight(other, env);
        }
      default:
        return super.shiftRight(other, env);
    }
  }

  @Override
  public AviatorObject unsignedShiftRight(final AviatorObject other,
      final Map<String, Object> env) {
    final Object value = getValue(env);
    switch (other.getAviatorType()) {
      case BigInt:
      case Decimal:
      case Long:
      case Double:
        if (value instanceof Number) {
          AviatorNumber aviatorNumber = AviatorNumber.valueOf(value);
          return aviatorNumber.unsignedShiftRight(other, env);
        } else {
          return super.unsignedShiftRight(other, env);
        }
      case JavaType:
        if (value instanceof Number) {
          AviatorNumber thisAviatorNumber = AviatorNumber.valueOf(value);
          return thisAviatorNumber.unsignedShiftRight(other, env);
        } else {
          return super.unsignedShiftRight(other, env);
        }
      default:
        return super.unsignedShiftRight(other, env);
    }
  }

  @Override
  public Object getValue(final Map<String, Object> env) {
    Object value = this.getValueFromEnv(this.name, this.containsDot, env, true);
    // If value is a function delegator,try to get the real value
    if (value instanceof RuntimeFunctionDelegator) {
      value = ((RuntimeFunctionDelegator) value).getValue(env);
    }
    return value;
  }

  /**
   * Resolve this value as a lambda argument while preserving null values and function symbols.
   *
   * @param env
   * @return
   */
  public Object getValueForFunctionArgument(final Map<String, Object> env) {
    if (env == null) {
      return null;
    }

    final AviatorEvaluatorInstance instance = RuntimeUtils.getInstance(env);
    Object value = null;
    boolean found = false;
    boolean propertyNotFound = false;
    final boolean exactNameFound = this.containsDot && containsFunctionArgumentKey(env, this.name);
    if (this.containsDot && !exactNameFound
        && instance.getOptionValue(Options.ENABLE_PROPERTY_SYNTAX_SUGAR).bool) {
      if (this.subNames == null) {
        this.subNames = Constants.SPLIT_PAT.split(this.name);
      }

      String rootName = this.subNames[0];
      int suffixIndex = findRootSuffixIndex(rootName);
      if (suffixIndex >= 0) {
        rootName = rootName.substring(0, suffixIndex);
      }

      Reflector.Target target = Reflector.Target.withEnv(env);
      int offset = 0;
      int len = this.subNames.length;
      if (suffixIndex < 0 && !containsFunctionArgumentKey(env, rootName)
          && reserveName(rootName) == null) {
        Class<?> rootClass = null;
        if (env instanceof Env) {
          rootClass = resolveClassRoot((Env) env, rootName);
        }
        if (rootClass == null) {
          return resolveFunctionArgumentFallback(instance, true, false);
        }
        target = Reflector.Target.withClass(rootClass);
        offset = 1;
        len--;
      }

      try {
        value = Reflector.fastGetPropertyForAviator(this.name, this.subNames, env, target, false,
            offset, len);
        if (Reflector.isNullPropertyPath(value)) {
          return handlePropertyNotFound(this.name, env, true);
        } else if (Reflector.isPropertyNotFound(value)) {
          value = null;
          propertyNotFound = true;
        } else {
          found = true;
        }
      } catch (NoSuchPropertyException e) {
        return handlePropertyAccessFailure(this.name, env, true, e);
      } catch (Throwable t) {
        if (Reflector.isPropertyAccessException(t)) {
          return handlePropertyAccessFailure(this.name, env, true, t.getCause());
        }
        return handlePropertyResolutionFailure(this.name, env, true, t);
      }
    } else if (!this.containsDot && env instanceof Env) {
      value = ((Env) env).getValueForFunctionArgument(this.name);
      found = !Env.isFunctionArgumentNotFound(value);
      if (!found) {
        value = null;
      }
    } else {
      value = this.containsDot && !exactNameFound ? null : env.get(this.name);
      found = value != null || exactNameFound || (!this.containsDot && env.containsKey(this.name))
          || reserveName(this.name) != null;
    }

    boolean returnNullWhenFunctionNotFound = false;
    if (found) {
      if (!(value instanceof RuntimeFunctionDelegator)) {
        return value;
      }
      value = ((RuntimeFunctionDelegator) value).getValue(env);
      if (value != null || env.containsKey(this.name)) {
        return value;
      }
      returnNullWhenFunctionNotFound = true;
    }

    return resolveFunctionArgumentFallback(instance, propertyNotFound,
        returnNullWhenFunctionNotFound);
  }

  private static int findRootSuffixIndex(final String rootName) {
    int suffixIndex = rootName.indexOf('[');
    int keyIndex = rootName.indexOf('(');
    if (suffixIndex < 0 || (keyIndex >= 0 && keyIndex < suffixIndex)) {
      suffixIndex = keyIndex;
    }
    return suffixIndex;
  }

  private static boolean containsFunctionArgumentKey(final Map<String, Object> env,
      final String name) {
    if (env instanceof Env) {
      return ((Env) env).containsKeyForFunctionArgument(name);
    }
    return env.containsKey(name);
  }

  private static Class<?> resolveClassRoot(final Env env, final String rootName) {
    if (env.getExpression() instanceof BaseExpression) {
      return ((BaseExpression) env.getExpression()).resolveClassSymbolIfPresent(rootName, env);
    }
    return env.resolveClassSymbolIfPresentWithLegacyFallback(rootName, false);
  }

  private Object resolveFunctionArgumentFallback(final AviatorEvaluatorInstance instance,
      final boolean propertyNotFound, final boolean returnNullWhenFunctionNotFound) {
    final AviatorFunction function = instance.getFunctionIfPresent(this.name);
    if (function != null) {
      return function;
    }

    final FunctionMissing functionMissing = instance.getFunctionMissing();
    if (functionMissing != null) {
      return new RuntimeFunctionDelegator(this.name, null, functionMissing);
    }
    if (returnNullWhenFunctionNotFound || (propertyNotFound
        && instance.getOptionValue(Options.NIL_WHEN_PROPERTY_NOT_FOUND).bool)) {
      return null;
    }
    throw new ExpressionRuntimeException("Could not find variable " + this.name);
  }

  public Object getValueFromEnv(final String name, final boolean nameContainsDot,
      final Map<String, Object> env, final boolean throwExceptionNotFound) {
    if (env != null) {
      if (nameContainsDot && !env.containsKey(name) && RuntimeUtils.getInstance(env)
          .getOptionValue(Options.ENABLE_PROPERTY_SYNTAX_SUGAR).bool) {
        if (this.subNames == null) {
          // cache the result
          this.subNames = Constants.SPLIT_PAT.split(name);
        }
        return getProperty(name, this.subNames, env, throwExceptionNotFound, false);
      }
      Object value = env.get(name);
      if (throwExceptionNotFound && value == null && !env.containsKey(name)
          && reserveName(name) == null) {
        throw new ExpressionRuntimeException("Could not find variable " + name);
      }
      return value;
    }
    return null;
  }

  public static Object getValueFromEnv(final String name, final boolean nameContainsDot,
      final String[] names, final Map<String, Object> env, final boolean throwExceptionNotFound,
      final boolean tryResolveStaticMethod) {
    if (env != null) {
      if (nameContainsDot && RuntimeUtils.getInstance(env)
          .getOptionValue(Options.ENABLE_PROPERTY_SYNTAX_SUGAR).bool) {
        String[] propertyNames = names;
        if (propertyNames == null) {
          propertyNames = Constants.SPLIT_PAT.split(name);
        }
        String rootName = propertyNames[0];
        int suffixIndex = findRootSuffixIndex(rootName);
        if (suffixIndex >= 0) {
          rootName = rootName.substring(0, suffixIndex);
        }
        if (suffixIndex < 0 && !env.containsKey(rootName) && reserveName(rootName) == null) {
          Class<?> rootClass = null;
          if (env instanceof Env) {
            rootClass = resolveClassRoot((Env) env, rootName);
          }
          if (rootClass == null) {
            if (throwExceptionNotFound && !RuntimeUtils.getInstance(env)
                .getOptionValue(Options.NIL_WHEN_PROPERTY_NOT_FOUND).bool) {
              throw new ExpressionRuntimeException("Could not find variable " + name);
            }
            return null;
          }
          return getProperty(name, propertyNames, env, throwExceptionNotFound,
              tryResolveStaticMethod, Reflector.Target.withClass(rootClass), 1,
              propertyNames.length - 1);
        }
        return getProperty(name, propertyNames, env, throwExceptionNotFound,
            tryResolveStaticMethod);
      }
      return env.get(name);
    }
    return null;
  }

  @Override
  public AviatorObject defineValue(final AviatorObject value, final Map<String, Object> env) {
    if (this.containsDot) {
      return setProperty(value, env);
    }

    Object v = getAssignedValue(value, env);

    // TODO refactor
    // special processing for define functions.
    if (v instanceof LambdaFunction) {
      // try to define a function
      Object existsFn = getValueFromEnv(this.name, false, env, false);
      if (existsFn instanceof RuntimeFunctionDelegator) {
        existsFn = ((RuntimeFunctionDelegator) existsFn).getValue(env);
      }
      if (existsFn instanceof DispatchFunction) {
        // It's already an overload function, install the new branch.
        ((DispatchFunction) existsFn).install((LambdaFunction) v);
        return AviatorRuntimeJavaType.valueOf(existsFn);
      } else if (existsFn instanceof LambdaFunction) {
        // cast it to an overload function
        DispatchFunction newFn = new DispatchFunction(this.name);
        // install the exists branch
        newFn.install((LambdaFunction) existsFn);
        // and the new branch.
        newFn.install(((LambdaFunction) v));
        v = newFn;
      } else if (existsFn == null && ((LambdaFunction) v).isVariadic()) {
        // cast variadic function to overload function
        DispatchFunction newFn = new DispatchFunction(this.name);
        newFn.install(((LambdaFunction) v));
        v = newFn;
      }
    }

    ((Env) env).override(this.name, v);
    return AviatorRuntimeJavaType.valueOf(v);
  }

  private Object getAssignedValue(final AviatorObject value, final Map<String, Object> env) {
    Object v = value.getValue(env);
    if (v instanceof AviatorObject) {
      v = ((AviatorObject) v).deref(env);
    }
    return v;
  }

  @Override
  public AviatorObject setValue(final AviatorObject value, final Map<String, Object> env) {
    if (this.containsDot) {
      return setProperty(value, env);
    }

    Object v = getAssignedValue(value, env);
    env.put(this.name, v);
    return AviatorRuntimeJavaType.valueOf(v);
  }

  private AviatorObject setProperty(final AviatorObject value, final Map<String, Object> env) {
    if (RuntimeUtils.getInstance(env).getOptionValue(Options.ENABLE_PROPERTY_SYNTAX_SUGAR).bool) {
      Object v = value.getValue(env);
      try {
        Reflector.setProperty(env, this.name, value.getValue(env));
      } catch (Throwable t) {
        if (RuntimeUtils.getInstance(env).getOptionValue(Options.TRACE_EVAL).bool) {
          t.printStackTrace();
        }
        throw Reflector.sneakyThrow(t);
      }
      return AviatorRuntimeJavaType.valueOf(v);
    } else {
      throw new ExpressionRuntimeException("Can't assign value to " + this.name
          + ", Options.ENABLE_PROPERTY_SYNTAX_SUGAR is disabled.");
    }
  }

  public static Object getProperty(final String name, String[] names, final Map<String, Object> env,
      final boolean throwExceptionNotFound, final boolean tryResolveStaticMethod) {
    if (names == null) {
      names = Constants.SPLIT_PAT.split(name);
    }
    return getProperty(name, names, env, throwExceptionNotFound, tryResolveStaticMethod,
        Reflector.Target.withEnv(env), 0, names.length);
  }

  private static Object getProperty(final String name, final String[] names,
      final Map<String, Object> env, final boolean throwExceptionNotFound,
      final boolean tryResolveStaticMethod, final Reflector.Target target, final int offset,
      final int len) {
    try {
      Object value = Reflector.fastGetPropertyForAviator(name, names, env, target,
          tryResolveStaticMethod, offset, len);
      if (Reflector.isPropertyNotFound(value) || Reflector.isNullPropertyPath(value)) {
        return handlePropertyNotFound(name, env, throwExceptionNotFound);
      }
      return value;
    } catch (NoSuchPropertyException e) {
      return handlePropertyAccessFailure(name, env, throwExceptionNotFound, e);
    } catch (Throwable t) {
      if (Reflector.isPropertyAccessException(t)) {
        return handlePropertyAccessFailure(name, env, throwExceptionNotFound, t.getCause());
      }
      return handlePropertyResolutionFailure(name, env, throwExceptionNotFound, t);
    }
  }

  private static Object handlePropertyNotFound(final String name, final Map<String, Object> env,
      final boolean throwExceptionNotFound) {
    if (RuntimeUtils.getInstance(env).getOptionValue(Options.NIL_WHEN_PROPERTY_NOT_FOUND).bool) {
      return null;
    }
    if (throwExceptionNotFound) {
      throw new ExpressionRuntimeException("Could not find variable " + name);
    }
    return null;
  }

  private static Object handlePropertyAccessFailure(final String name,
      final Map<String, Object> env, final boolean throwExceptionNotFound,
      final Throwable failure) {
    return handlePropertyResolutionFailure(name, env, throwExceptionNotFound, failure);
  }

  private static Object handlePropertyResolutionFailure(final String name,
      final Map<String, Object> env, final boolean throwExceptionNotFound,
      final Throwable failure) {
    if (RuntimeUtils.getInstance(env).getOptionValue(Options.TRACE_EVAL).bool) {
      failure.printStackTrace();
    }
    if (RuntimeUtils.getInstance(env).getOptionValue(Options.NIL_WHEN_PROPERTY_NOT_FOUND).bool) {
      return null;
    }
    if (throwExceptionNotFound) {
      throw new ExpressionRuntimeException("Could not find variable " + name, failure);
    }
    return null;
  }

  public static Object tryResolveAsClass(final Map<String, Object> env, final String rName) {
    return resolveClassRoot((Env) env, rName);
  }

  @Override
  public AviatorObject mod(final AviatorObject other, final Map<String, Object> env) {
    final Object value = getValue(env);
    switch (other.getAviatorType()) {
      case BigInt:
      case Decimal:
      case Long:
      case Double:
        if (value instanceof Number) {
          AviatorNumber aviatorNumber = AviatorNumber.valueOf(value);
          return aviatorNumber.mod(other, env);
        } else {
          return super.mod(other, env);
        }
      case JavaType:
        if (value instanceof Number) {
          AviatorNumber thisAviatorNumber = AviatorNumber.valueOf(value);
          return thisAviatorNumber.mod(other, env);
        } else {
          return super.mod(other, env);
        }
      default:
        return super.mod(other, env);
    }
  }

  @Override
  public AviatorObject sub(final AviatorObject other, final Map<String, Object> env) {
    final Object value = getValue(env);
    switch (other.getAviatorType()) {
      case BigInt:
      case Decimal:
      case Long:
      case Double:
        if (value instanceof Number) {
          AviatorNumber aviatorNumber = AviatorNumber.valueOf(value);
          return aviatorNumber.sub(other, env);
        } else {
          return super.sub(other, env);
        }
      case JavaType:
        if (value instanceof Number) {
          AviatorNumber thisAviatorNumber = AviatorNumber.valueOf(value);
          return thisAviatorNumber.sub(other, env);
        } else {
          return super.sub(other, env);
        }
      default:
        return super.sub(other, env);
    }
  }

  @Override
  @SuppressWarnings("unchecked")
  public int innerCompare(final AviatorObject other, final Map<String, Object> env) {
    if (this == other) {
      return 0;
    }
    switch (other.getAviatorType()) {
      case BigInt:
      case Decimal:
      case Long:
      case Double:
        AviatorNumber aviatorNumber = (AviatorNumber) other;
        return -aviatorNumber.innerCompare(this, env);
      case String:
        AviatorString aviatorString = (AviatorString) other;
        return -aviatorString.innerCompare(this, env);
      case Boolean:
        AviatorBoolean aviatorBoolean = (AviatorBoolean) other;
        return -aviatorBoolean.innerCompare(this, env);
      case JavaType:

        AviatorJavaType otherJavaType = (AviatorJavaType) other;
        final Object thisValue = getValue(env);
        final Object otherValue = otherJavaType.getValue(env);
        if (thisValue == null) {
          return AviatorNil.NIL.innerCompare(other, env);
        }
        if (thisValue.equals(otherValue)) {
          return 0;
        } else {
          if (thisValue instanceof Number) {
            AviatorNumber thisAviatorNumber = AviatorNumber.valueOf(thisValue);
            return thisAviatorNumber.innerCompare(other, env);
          } else if (TypeUtils.isString(thisValue)) {
            AviatorString thisAviatorString = new AviatorString(String.valueOf(thisValue));
            return thisAviatorString.innerCompare(other, env);
          } else if (thisValue instanceof Boolean) {
            AviatorBoolean thisAviatorBoolean = AviatorBoolean.valueOf((Boolean) thisValue);
            return thisAviatorBoolean.innerCompare(other, env);
          } else if (thisValue instanceof Date && otherValue instanceof String) {
            // This is date,other is string
            return tryCompareDate(thisValue, otherValue);
          } else if (otherValue == null) {
            return 1;
          } else {
            try {
              return ((Comparable<Object>) thisValue).compareTo(otherValue);
            } catch (ClassCastException e) {
              throw new CompareNotSupportedException(
                  "Compare " + desc(env) + " with " + other.desc(env) + " error", e);
            }
          }
        }
      case Nil:
        // Any object is greater than nil except nil
        if (getValue(env) == null) {
          return 0;
        } else {
          return 1;
        }
      default:
        throw new CompareNotSupportedException("Unknow aviator type");
    }
  }

  private int tryCompareDate(final Object thisValue, final Object otherValue) {
    try {
      SimpleDateFormat simpleDateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss:SS");
      Date otherDate = simpleDateFormat.parse((String) otherValue);
      return ((Date) thisValue).compareTo(otherDate);
    } catch (Throwable t) {
      throw new ExpressionRuntimeException("Compare date error", t);
    }
  }

  @Override
  public AviatorObject mult(final AviatorObject other, final Map<String, Object> env) {
    final Object value = getValue(env);
    switch (other.getAviatorType()) {
      case BigInt:
      case Decimal:
      case Long:
      case Double:
        if (value instanceof Number) {
          AviatorNumber aviatorNumber = AviatorNumber.valueOf(value);
          return aviatorNumber.mult(other, env);
        } else {
          return super.mult(other, env);
        }
      case JavaType:
        if (value instanceof Number) {
          AviatorNumber thisAviatorNumber = AviatorNumber.valueOf(value);
          return thisAviatorNumber.mult(other, env);
        } else {
          return super.mult(other, env);
        }
      default:
        return super.mult(other, env);
    }
  }

  @Override
  public AviatorObject neg(final Map<String, Object> env) {
    final Object value = getValue(env);
    if (value instanceof Number) {
      return AviatorNumber.valueOf(value).neg(env);
    } else {
      return super.neg(env);
    }
  }

  @Override
  public AviatorObject not(final Map<String, Object> env) {
    final Object value = getValue(env);
    if (value instanceof Boolean) {
      return AviatorBoolean.valueOf((Boolean) value).not(env);
    } else {
      return super.not(env);
    }
  }

  /**
   * Access array or list element
   *
   * @param env
   * @param indexObject
   * @return
   */
  @Override
  public AviatorObject getElement(final Map<String, Object> env, final AviatorObject indexObject) {
    final Object thisValue = getValue(env);
    final Object indexValue = indexObject.getValue(env);

    if (thisValue.getClass().isArray()) {
      final int index = ((Number) indexValue).intValue();
      return new AviatorRuntimeJavaElementType(ContainerType.Array, thisValue, index,
          new Callable<Object>() {
            @Override
            public Object call() throws Exception {
              return ArrayUtils.get(thisValue, index);
            }
          });
    } else if (thisValue instanceof List) {
      final int index = ((Number) indexValue).intValue();
      return new AviatorRuntimeJavaElementType(ContainerType.List, thisValue, index,
          new Callable<Object>() {

            @Override
            public Object call() throws Exception {
              return ((List<?>) thisValue).get(index);
            }

          });
    } else if (thisValue instanceof Map) {
      return new AviatorRuntimeJavaElementType(ContainerType.Map, thisValue, indexValue,
          new Callable<Object>() {

            @Override
            public Object call() throws Exception {
              return ((Map) thisValue).get(indexValue);
            }

          });
    } else {
      throw new ExpressionRuntimeException(
          desc(env) + " is not an array, list or map,could not use [] to get element");
    }
  }

  @Override
  public AviatorObject add(final AviatorObject other, final Map<String, Object> env) {
    final Object value = getValue(env);
    Object otherValue;
    if (value instanceof Number) {
      AviatorNumber aviatorNumber = AviatorNumber.valueOf(value);
      return aviatorNumber.add(other, env);
    } else if (TypeUtils.isString(value)) {
      AviatorString aviatorString = new AviatorString(String.valueOf(value));
      return aviatorString.add(other, env);
    } else if (value instanceof Boolean) {
      return AviatorBoolean.valueOf((Boolean) value).add(other, env);
    } else if (value == null && (otherValue = other.getValue(env)) instanceof CharSequence) {
      return new AviatorString("null" + otherValue);
    } else {
      return super.add(other, env);
    }
  }

  @Override
  public String desc(final Map<String, Object> env) {
    Object value =
        getValueFromEnv(this.name, this.name != null ? this.name.contains(".") : false, env, false);
    return "<" + getAviatorType() + ", " + getName() + ", " + value + ", "
        + (value == null ? "null" : value.getClass().getName()) + ">";
  }

}

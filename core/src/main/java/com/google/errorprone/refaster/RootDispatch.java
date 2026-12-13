/*
 * Copyright 2026 The Error Prone Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.google.errorprone.refaster;

import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Sets;
import com.sun.source.tree.Tree.Kind;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

/**
 * Classification of AST node kinds and direct method names that a template root expression can
 * match, used by {@link RefasterRuleIndex} for dispatch indexing.
 */
final class RootDispatch {
  private static final ImmutableSet<Kind> NUMERIC_LITERAL_KINDS =
      Sets.immutableEnumSet(
          Kind.INT_LITERAL, Kind.LONG_LITERAL, Kind.FLOAT_LITERAL, Kind.DOUBLE_LITERAL);
  private static final ImmutableSet<Kind> SYMBOL_EXPR_KINDS =
      Sets.immutableEnumSet(
          Kind.IDENTIFIER,
          Kind.MEMBER_SELECT,
          Kind.METHOD_INVOCATION,
          Kind.NEW_CLASS,
          Kind.MEMBER_REFERENCE,
          Kind.ANNOTATED_TYPE,
          Kind.PARAMETERIZED_TYPE,
          Kind.ANNOTATION,
          Kind.TYPE_ANNOTATION);

  private boolean wildcard;
  private boolean methodInvWildcard;
  private final Set<String> methodInvNames = new HashSet<>();
  private final EnumSet<Kind> kinds = EnumSet.noneOf(Kind.class);

  static RootDispatch wildcardDispatch() {
    RootDispatch d = new RootDispatch();
    d.wildcard = true;
    return d;
  }

  static RootDispatch ofKind(Kind kind) {
    RootDispatch d = new RootDispatch();
    d.kinds.add(kind);
    return d;
  }

  static RootDispatch ofKinds(Kind first, Kind second) {
    RootDispatch d = new RootDispatch();
    d.kinds.add(first);
    d.kinds.add(second);
    return d;
  }

  static RootDispatch ofMethodInvocation(String methodName) {
    RootDispatch d = new RootDispatch();
    d.methodInvNames.add(methodName);
    return d;
  }

  static RootDispatch methodInvWildcardDispatch() {
    RootDispatch d = new RootDispatch();
    d.methodInvWildcard = true;
    return d;
  }

  static RootDispatch numericLiteralDispatch() {
    RootDispatch d = new RootDispatch();
    d.kinds.addAll(NUMERIC_LITERAL_KINDS);
    return d;
  }

  static RootDispatch symbolExprDispatch() {
    RootDispatch d = new RootDispatch();
    d.kinds.addAll(SYMBOL_EXPR_KINDS);
    d.methodInvWildcard = true;
    return d;
  }

  boolean isWildcard() {
    return wildcard;
  }

  boolean isMethodInvWildcard() {
    return methodInvWildcard;
  }

  Set<String> methodInvNames() {
    return Collections.unmodifiableSet(methodInvNames);
  }

  Set<Kind> kinds() {
    return Collections.unmodifiableSet(kinds);
  }

  RootDispatch withParenthesized() {
    if (wildcard || kinds.contains(Kind.PARENTHESIZED)) {
      return this;
    }
    RootDispatch copy = new RootDispatch();
    copy.merge(this);
    copy.kinds.add(Kind.PARENTHESIZED);
    return copy;
  }

  RootDispatch intersectAllowed(ImmutableSet<Kind> allowed) {
    RootDispatch restricted = new RootDispatch();
    if (wildcard) {
      for (Kind k : allowed) {
        if (k == Kind.METHOD_INVOCATION) {
          restricted.methodInvWildcard = true;
        } else {
          restricted.kinds.add(k);
        }
      }
      return restricted;
    }
    for (Kind k : kinds) {
      if (allowed.contains(k)) {
        restricted.kinds.add(k);
      }
    }
    if (allowed.contains(Kind.METHOD_INVOCATION)) {
      restricted.methodInvWildcard = methodInvWildcard;
      restricted.methodInvNames.addAll(methodInvNames);
    }
    return restricted;
  }

  void merge(RootDispatch other) {
    if (other.wildcard) {
      wildcard = true;
      methodInvWildcard = false;
      methodInvNames.clear();
      kinds.clear();
      return;
    }
    if (wildcard) {
      return;
    }
    methodInvWildcard |= other.methodInvWildcard;
    if (!methodInvWildcard) {
      methodInvNames.addAll(other.methodInvNames);
    } else {
      methodInvNames.clear();
    }
    kinds.addAll(other.kinds);
  }
}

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

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Conservative AST-level symbol and type requirements extracted from a Refaster template for
 * per-compilation-unit pre-filtering.
 */
final class TemplateRequirements {
  private final Set<String> astRequiredClassIdents = new HashSet<>();
  private final Set<String> astRequiredNonNullArgClasses = new HashSet<>();
  private final Set<String> astRequiredMethodNames = new HashSet<>();

  Set<String> requiredClassIdents() {
    return Collections.unmodifiableSet(astRequiredClassIdents);
  }

  Set<String> requiredNonNullArgClasses() {
    return Collections.unmodifiableSet(astRequiredNonNullArgClasses);
  }

  Set<String> requiredMethodNames() {
    return Collections.unmodifiableSet(astRequiredMethodNames);
  }

  void addRequiredClassIdent(String fqcn) {
    addNonObjectClass(fqcn, astRequiredClassIdents);
  }

  void addRequiredNonNullArgClass(String fqcn) {
    addNonObjectClass(fqcn, astRequiredNonNullArgClasses);
  }

  void addRequiredMethodName(String methodName) {
    astRequiredMethodNames.add(methodName);
  }

  void addAll(TemplateRequirements other) {
    astRequiredClassIdents.addAll(other.astRequiredClassIdents);
    astRequiredNonNullArgClasses.addAll(other.astRequiredNonNullArgClasses);
    astRequiredMethodNames.addAll(other.astRequiredMethodNames);
  }

  void retainAll(TemplateRequirements other) {
    astRequiredClassIdents.retainAll(other.astRequiredClassIdents);
    astRequiredNonNullArgClasses.retainAll(other.astRequiredNonNullArgClasses);
    astRequiredMethodNames.retainAll(other.astRequiredMethodNames);
  }

  boolean isEmpty() {
    return astRequiredClassIdents.isEmpty()
        && astRequiredNonNullArgClasses.isEmpty()
        && astRequiredMethodNames.isEmpty();
  }

  private static void addNonObjectClass(String fqcn, Set<String> target) {
    if (!fqcn.isEmpty() && !fqcn.equals("java.lang.Object")) {
      target.add(fqcn);
    }
  }
}

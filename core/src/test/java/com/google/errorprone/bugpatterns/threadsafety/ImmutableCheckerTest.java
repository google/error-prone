/*
 * Copyright 2015 The Error Prone Authors.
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

package com.google.errorprone.bugpatterns.threadsafety;

import com.google.common.collect.ImmutableList;
import com.google.errorprone.CompilationTestHelper;
import com.google.errorprone.annotations.CanIgnoreReturnValue;
import com.google.errorprone.annotations.Immutable;
import com.google.errorprone.annotations.concurrent.LazyInit;
import java.util.Arrays;
import org.junit.Ignore;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

/// [ImmutableChecker]Test
@RunWith(JUnit4.class)
public class ImmutableCheckerTest {

  private final CompilationTestHelper compilationHelper =
      CompilationTestHelper.newInstance(ImmutableChecker.class, getClass());

  @Test
  public void basicFields() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableList;
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test {
              final int a = 42;
              final String b = null;
              final java.lang.String c = null;
              final com.google.common.collect.ImmutableList<String> d = null;
              final ImmutableList<Integer> e = null;
              final Deprecated dep = null;
              final Class<?> clazz = Class.class;
            }
            """)
        .doTest();
  }

  @Test
  public void interfacesMutableByDefault() {
    compilationHelper
        .addSourceLines("I.java", "interface I {}")
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test {
              // BUG: Diagnostic contains: 'I' is not annotated with
              // @com.google.errorprone.annotations.Immutable
              private final I i = new I() {};
            }
            """)
        .doTest();
  }

  @Test
  public void annotationsAreImmutable() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            @interface Test {}
            """)
        .doTest();
  }

  @Test
  public void customAnnotationsMightBeMutable() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            @interface Test {}
            """)
        .addSourceLines(
            "MyTest.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import java.lang.annotation.Annotation;

            @Immutable
            final class MyTest implements Test {
              // BUG: Diagnostic contains: non-final
              public Object[] xs = {};

              public Class<? extends Annotation> annotationType() {
                return null;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void customAnnotationsSubtype() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            @interface Test {}
            """)
        .addSourceLines(
            "MyTest.java",
            """
            import java.lang.annotation.Annotation;

            final class MyTest implements Test {
              // BUG: Diagnostic contains: non-final field 'xs'
              public Object[] xs = {};

              public Class<? extends Annotation> annotationType() {
                return null;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void annotationsDefaultToImmutable() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test {
              private final Override override = null;
            }
            """)
        .doTest();
  }

  @Test
  public void enumsDefaultToImmutable() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import javax.lang.model.element.ElementKind;

            @Immutable
            class Test {
              private final ElementKind ek = null;
            }
            """)
        .doTest();
  }

  @Test
  public void enumsMayBeImmutable() {
    compilationHelper
        .addSourceLines(
            "Kind.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            enum Kind {
              A,
              B,
              C;
            }
            """)
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test {
              private final Kind k = null;
            }
            """)
        .doTest();
  }

  @Test
  public void mutableArray() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test {
              // BUG: Diagnostic contains:
              final int[] xs = {42};
            }
            """)
        .doTest();
  }

  @Test
  public void annotatedImmutableInterfaces() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            interface Test {}
            """)
        .doTest();
  }

  @Test
  public void immutableInterfaceField() {
    compilationHelper
        .addSourceLines(
            "MyInterface.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            interface MyInterface {}
            """)
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test {
              final MyInterface i = null;
            }
            """)
        .doTest();
  }

  @Test
  public void deeplyImmutableArguments() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableList;
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test {
              final ImmutableList<ImmutableList<ImmutableList<String>>> l = null;
            }
            """)
        .doTest();
  }

  @Test
  public void mutableNonFinalField() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test {
              // BUG: Diagnostic contains: non-final
              int a = 42;
            }
            """)
        .doTest();
  }

  @Test
  public void ignoreStaticFields() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test {
              static int a = 42;
            }
            """)
        .doTest();
  }

  @Test
  public void mutableField() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import java.util.Map;

            @Immutable
            class Test {
              // BUG: Diagnostic contains:
              final Map<String, String> a = null;
            }
            """)
        .doTest();
  }

  @Test
  public void deeplyMutableTypeArguments() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableList;
            import com.google.errorprone.annotations.Immutable;
            import java.util.Map;

            @Immutable
            class Test {
              // BUG: Diagnostic contains: instantiated with mutable type for 'E'
              final ImmutableList<ImmutableList<ImmutableList<Map<String, String>>>> l = null;
            }
            """)
        .doTest();
  }

  @Test
  public void rawImpliesImmutable() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableList;
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test {
              // BUG: Diagnostic contains:
              final ImmutableList l = null;
            }
            """)
        .doTest();
  }

  @Test
  public void extendsImmutable() {
    compilationHelper
        .addSourceLines(
            "Super.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            public class Super {
              public final int x = 42;
            }
            """)
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test extends Super {}
            """)
        .doTest();
  }

  @Test
  public void extendsMutable() {
    compilationHelper
        .addSourceLines(
            "Super.java",
            """
            public class Super {
              public int x = 42;
            }
            """)
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            // BUG: Diagnostic contains: 'Super' has non-final field 'x'
            class Test extends Super {}
            """)
        .doTest();
  }

  @Test
  public void extendsImmutableAnnotated_substBounds() {
    compilationHelper
        .addSourceLines(
            "SuperMost.java",
            """
            public class SuperMost<B> {
              public final B x = null;
            }
            """)
        .addSourceLines(
            "Super.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = {"A"})
            public class Super<A, B> extends SuperMost<A> {
              public final int x = 42;
            }
            """)
        .doTest();
  }

  @Test
  public void extendsImmutableAnnotated_mutableBounds() {
    compilationHelper
        .addSourceLines(
            "SuperMost.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = {"A"})
            public class SuperMost<A> {
              public final A x = null;
            }
            """)
        .addSourceLines(
            "SubClass.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import java.util.List;

            @Immutable
            // BUG: Diagnostic contains: instantiated with mutable type for 'A'
            public class SubClass extends SuperMost<List<String>> {}
            """)
        .doTest();
  }

  @Test
  public void withinMutableClass() {
    compilationHelper
        .addSourceLines(
            "A.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import java.util.ArrayList;
            import java.util.List;

            class A {
              List<Integer> xs = new ArrayList<>();

              @Immutable
              // BUG: Diagnostic contains: has mutable enclosing instance
              class B {
                int get() {
                  return xs.get(0);
                }
              }
            }
            """)
        .doTest();
  }

  @Test
  public void localClassCapturingMutableState() {
    compilationHelper
        .addSourceLines(
            "A.java",
"""
import com.google.errorprone.annotations.Immutable;
import java.util.ArrayList;
import java.util.List;

@Immutable
class A {
  @Immutable
  interface B {
    int get();
  }

  void test() {
    List<Integer> xs = new ArrayList<>();
    @Immutable
    // BUG: Diagnostic contains: This anonymous class implements @Immutable interface 'B', but
    // closes over 'xs', which is not @Immutable because 'List' is mutable
    class C implements B {
      @Override
      public int get() {
        return xs.get(0);
      }
    }
  }
}
""")
        .doTest();
  }

  @Test
  public void typeParameterWithImmutableBound() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableList;
            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = "T")
            class Test<T extends ImmutableList<String>> {
              final T t = null;
            }
            """)
        .doTest();
  }

  @Test
  public void immutableTypeArgumentInstantiation() {
    compilationHelper
        .addSourceLines(
            "Holder.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = "T")
            public class Holder<T> {
              public final T t = null;
            }
            """)
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test {
              final Holder<String> h = null;
            }
            """)
        .doTest();
  }

  @Test
  public void mutableTypeArgumentInstantiation() {
    compilationHelper
        .addSourceLines(
            "Holder.java",
            """
            public class Holder<T> {
              public final T t = null;
            }
            """)
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test {
              // BUG: Diagnostic contains:
              final Holder<Object> h = null;
            }
            """)
        .doTest();
  }

  @Test
  public void instantiationWithMutableType() {
    compilationHelper
        .addSourceLines(
            "Holder.java",
            """
            public class Holder<T> {
              public final T t = null;
            }
            """)
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test {
              // BUG: Diagnostic contains: not annotated
              final Holder<Object> h = null;
            }
            """)
        .doTest();
  }

  @Test
  public void transitiveSuperSubstitutionImmutable() {
    compilationHelper
        .addSourceLines(
            "SuperMostType.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = "N")
            public class SuperMostType<N> {
              public final N f = null;
            }
            """)
        .addSourceLines(
            "MiddleClass.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = "M")
            public class MiddleClass<M> extends SuperMostType<M> {
              // Empty
            }
            """)
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test extends MiddleClass<String> {
              final MiddleClass<String> f = null;
            }
            """)
        .doTest();
  }

  @Ignore("http://b/72495910")
  @Test
  public void containerOf_extendsImmutable() {
    compilationHelper
        .addSourceLines(
            "X.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class X<V> {}
            """)
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            // BUG: Diagnostic contains: 'V' is a mutable type variable
            @Immutable(containerOf = "V")
            class Test<V> extends X<V> {
              private final V t = null;
            }
            """)
        .addSourceLines(
            "MutableLeak.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class MutableLeak {
              private static class Mutable {
                int mutableInt;
              }

              private final X<Mutable> bad = new Test<Mutable>();
            }
            """)
        .doTest();
  }

  @Test
  public void containerOf_mutableInstantiation() {
    compilationHelper
        .addSourceLines(
            "X.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = "V")
            class X<V> {
              private final V t = null;
            }
            """)
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test<T> {
              // BUG: Diagnostic contains:
              // 'X' was instantiated with mutable type for 'V'
              // 'T' is a mutable type variable
              private final X<T> t = null;
            }
            """)
        .doTest();
  }

  @Test
  public void missingContainerOf() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test<T> {
              // BUG: Diagnostic contains: 'T' is a mutable type variable
              private final T t = null;
            }
            """)
        .doTest();
  }

  @Test
  public void transitiveSuperSubstitutionMutable() {
    compilationHelper
        .addSourceLines(
            "SuperMostType.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = "N")
            public class SuperMostType<N> {
              public final N f = null;
            }
            """)
        .addSourceLines(
            "MiddleClass.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = "M")
            public class MiddleClass<M> extends SuperMostType<M> {
              // Empty
            }
            """)
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import java.util.List;

            @Immutable
            // BUG: Diagnostic contains: instantiated with mutable type for 'M'
            class Test extends MiddleClass<List> {}
            """)
        .doTest();
  }

  @Test
  public void immutableInstantiation() {
    compilationHelper
        .addSourceLines(
            "X.java",
            """
            import com.google.common.collect.ImmutableList;
            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = "T")
            public class X<T> {
              final ImmutableList<T> xs = null;
            }
            """)
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test {
              final X<String> x = null;
            }
            """)
        .doTest();
  }

  @Test
  public void mutableInstantiation() {
    compilationHelper
        .addSourceLines(
            "X.java",
            """
            import com.google.common.collect.ImmutableList;

            public class X<T> {
              final ImmutableList<T> xs = null;
            }
            """)
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test {
              // BUG: Diagnostic contains:
              final X<Object> x = null;
            }
            """)
        .doTest();
  }

  @Test
  public void immutableInstantiation_superBound() {
    compilationHelper
        .addSourceLines(
            "X.java",
            """
            import com.google.common.collect.ImmutableList;

            public class X<T> {
              final ImmutableList<? super T> xs = null;
            }
            """)
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test {
              // BUG: Diagnostic contains:
              final X<String> x = null;
            }
            """)
        .doTest();
  }

  @Test
  public void mutableInstantiation_superBound() {
    compilationHelper
        .addSourceLines(
            "X.java",
            """
            import com.google.common.collect.ImmutableList;

            public class X<T> {
              final ImmutableList<? super T> xs = null;
            }
            """)
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test {
              // BUG: Diagnostic contains: is not annotated
              final X<String> x = null;
            }
            """)
        .doTest();
  }

  @Test
  public void immutableInstantiation_extendsBound() {
    compilationHelper
        .addSourceLines(
            "X.java",
            """
            import com.google.common.collect.ImmutableList;
            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = "T")
            public class X<T> {
              final ImmutableList<? extends T> xs = null;
            }
            """)
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test {
              final X<String> x = null;
            }
            """)
        .doTest();
  }

  @Test
  public void mutableInstantiation_wildcard() {
    compilationHelper
        .addSourceLines(
            "X.java",
            """
            import com.google.common.collect.ImmutableList;
            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = "T")
            public class X<T> {
              // BUG: Diagnostic contains: mutable type for 'E', 'Object' is mutable
              final ImmutableList<?> xs = null;
            }
            """)
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test {
              final X<String> x = null;
            }
            """)
        .doTest();
  }

  @Test
  public void mutableInstantiation_extendsBound() {
    compilationHelper
        .addSourceLines(
            "X.java",
            """
            import com.google.common.collect.ImmutableList;
            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = "T")
            public class X<T> {
              final ImmutableList<? extends T> xs = null;
            }
            """)
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test {
              // BUG: Diagnostic contains: instantiated with mutable type
              final X<Object> x = null;
            }
            """)
        .doTest();
  }

  @Test
  public void containerOf_noSuchType() {
    compilationHelper
        .addSourceLines(
            "X.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = "Z")
            // BUG: Diagnostic contains: could not find type(s) referenced by containerOf: Z
            public class X<T> {
              final int xs = 1;
            }
            """)
        .doTest();
  }

  @Test
  public void immutableInstantiation_inferredImmutableType() {
    compilationHelper
        .addSourceLines(
            "X.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = "T")
            public class X<T> {
              final T xs = null;
            }
            """)
        .addSourceLines(
            "Y.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = "T")
            public class Y<T> {
              final X<? extends T> xs = null;
            }
            """)
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test {
              final Y<String> x = null;
            }
            """)
        .doTest();
  }

  @Test
  public void mutableInstantiation_inferredImmutableType() {
    compilationHelper
        .addSourceLines(
            "X.java",
            """
            public class X<T> {
              final T xs = null;
            }
            """)
        .addSourceLines(
            "Y.java",
            """
            public class Y<T> {
              final X<? extends T> xs = null;
            }
            """)
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test {
              // BUG: Diagnostic contains:
              final Y<Object> x = null;
            }
            """)
        .doTest();
  }

  @Test
  public void mutableWildInstantiation() {
    compilationHelper
        .addSourceLines(
            "X.java",
            """
            import com.google.common.collect.ImmutableList;
            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = "T")
            public class X<T> {
              final ImmutableList<T> xs = null;
            }
            """)
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test {
              // BUG: Diagnostic contains: instantiated
              final X<?> x = null;
            }
            """)
        .doTest();
  }

  @Test
  public void mutableWildcardInstantiation_immutableTypeParameter() {
    compilationHelper
        .addSourceLines(
            "A.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import com.google.errorprone.annotations.ImmutableTypeParameter;

            @Immutable
            class A<@ImmutableTypeParameter T> {}
            """)
        .addSourceLines(
            "B.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class B {
              private final A<?> a;

              public B(A<?> a) {
                this.a = a;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void mutableRawType() {
    compilationHelper
        .addSourceLines(
            "X.java",
            """
            import com.google.common.collect.ImmutableList;
            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = "T")
            public class X<T> {
              final ImmutableList<T> xs = null;
            }
            """)
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test {
              // BUG: Diagnostic contains: raw
              final X x = null;
            }
            """)
        .doTest();
  }

  @Test
  public void immutableListImplementation() {
    compilationHelper
        .addSourceLines(
            "com/google/common/collect/ImmutableList.java",
            """
            package com.google.common.collect;

            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class ImmutableList<E> {
              public Object[] veryMutable = null;
            }
            """)
        .doTest();
  }

  @Test
  public void positiveAnonymous() {
    compilationHelper
        .addSourceLines(
            "threadsafety/Super.java",
            """
            package threadsafety;

            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Super {}
            """)
        .addSourceLines(
            "threadsafety/Test.java",
            """
            package threadsafety;

            class Test {
              {
                new Super() {
                  // BUG: Diagnostic contains: non-final
                  int x = 0;

                  {
                    x++;
                  }
                };
              }
            }
            """)
        .doTest();
  }

  @Test
  public void positiveAnonymousInterface() {
    compilationHelper
        .addSourceLines(
            "threadsafety/Super.java",
            """
            package threadsafety;

            import com.google.errorprone.annotations.Immutable;

            @Immutable
            interface Super {}
            """)
        .addSourceLines(
            "threadsafety/Test.java",
            """
            package threadsafety;

            class Test {
              {
                new Super() {
                  // BUG: Diagnostic contains: non-final
                  int x = 0;

                  {
                    x++;
                  }
                };
              }
            }
            """)
        .doTest();
  }

  @Test
  public void negativeParametricAnonymous() {
    compilationHelper
        .addSourceLines(
            "threadsafety/Super.java",
            """
            package threadsafety;

            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = "T")
            class Super<T> {
              private final T t = null;
            }
            """)
        .addSourceLines(
            "threadsafety/Test.java",
            """
            package threadsafety;

            class Test {
              static <T> Super<T> get() {
                return new Super<T>() {};
              }
            }
            """)
        .doTest();
  }

  @Test
  public void interface_containerOf_immutable() {
    compilationHelper
        .addSourceLines(
            "MyList.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = "T")
            public interface MyList<T> {
              T get(int i);
            }
            """)
        .addSourceLines(
            "Test.java",
            """
            public class Test {
              private final MyList<Integer> l = null;
            }
            """)
        .doTest();
  }

  @Test
  public void interface_containerOf_mutable() {
    compilationHelper
        .addSourceLines(
            "MyList.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = "T")
            public interface MyList<T> {
              T get(int i);
            }
            """)
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            public class Test<X> {
              // BUG: Diagnostic contains: mutable type for 'T'
              private final MyList<X> l = null;
            }
            """)
        .doTest();
  }

  @Test
  public void implementsInterface_containerOf() {
    compilationHelper
        .addSourceLines(
            "MyList.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = "T")
            public interface MyList<T> {
              T get(int i);
            }
            """)
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            // BUG: Diagnostic contains: 'X' is a mutable type
            public class Test<X> implements MyList<X> {
              public X get(int i) {
                return null;
              }
            }
            """)
        .doTest();
  }

  // sub-type tests

  @Test
  public void positive() {
    compilationHelper
        .addSourceLines(
            "threadsafety/Super.java",
            """
            package threadsafety;

            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Super {}
            """)
        .addSourceLines(
            "threadsafety/Test.java",
"""
package threadsafety;

class Test extends Super {
  // BUG: Diagnostic contains: Class extends @Immutable type threadsafety.Super, but is not
  // immutable: 'Test' has non-final field 'x'
  public int x = 0;
}
""")
        .doTest();
  }

  @Test
  public void positiveContainerOf() {
    compilationHelper
        .addSourceLines(
            "threadsafety/Super.java",
            """
            package threadsafety;

            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = {"T"})
            class Super<T> {}
            """)
        .addSourceLines(
            "threadsafety/Test.java",
            """
            package threadsafety;

            class Test extends Super<Integer> {
              // BUG: Diagnostic contains: non-final
              public int x = 0;
            }
            """)
        .doTest();
  }

  @Test
  public void positiveImplicitContainerOf() {
    compilationHelper
        .addSourceLines(
            "threadsafety/Super.java",
            """
            package threadsafety;

            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = {"T"})
            class Super<T> {}
            """)
        .addSourceLines(
            "threadsafety/Test.java",
            """
            package threadsafety;

            class Test<U> extends Super<U> {
              // BUG: Diagnostic contains: mutable type for 'U'
              public final Test<Object> x = null;
            }
            """)
        .doTest();
  }

  @Test
  public void negative() {
    compilationHelper
        .addSourceLines(
            "threadsafety/Super.java",
            """
            package threadsafety;

            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Super {}
            """)
        .addSourceLines(
            "threadsafety/Test.java",
            """
            package threadsafety;

            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test extends Super {}
            """)
        .doTest();
  }

  // Report errors in compilation order, and detect transitive errors even if immediate
  // supertype is unannotated.
  @Test
  public void transitive() {
    compilationHelper
        .addSourceLines(
            "threadsafety/I.java",
            """
            package threadsafety;

            import com.google.errorprone.annotations.Immutable;

            @Immutable
            interface I {}
            """)
        .addSourceLines(
            "threadsafety/Test.java",
            """
            package threadsafety;

            class Test implements J {
              // BUG: Diagnostic contains: non-final field 'x'
              public int x = 0;
            }
            """)
        .addSourceLines(
            "threadsafety/J.java",
            """
            package threadsafety;

            interface J extends I {}
            """)
        .doTest();
  }

  // the type arguments are checked everywhere the super type is used
  @Test
  public void negativeAnonymousMutableBound() {
    compilationHelper
        .addSourceLines(
            "threadsafety/Super.java",
            """
            package threadsafety;

            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = "T")
            class Super<T> {
              private final T t = null;
            }
            """)
        .addSourceLines(
            "threadsafety/Test.java",
            """
            package threadsafety;

            class Test {
              {
                new Super<Object>() {};
              }
            }
            """)
        .doTest();
  }

  @Test
  public void immutableAnonymousTypeScope() {
    compilationHelper
        .addSourceLines(
            "threadsafety/Super.java",
            """
            package threadsafety;

            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = "X")
            class Super<X> {
              private final X t = null;
            }
            """)
        .addSourceLines(
            "threadsafety/Test.java",
            """
            package threadsafety;

            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = "T")
            class Test<T> {
              {
                new Super<T>() {};
              }
            }
            """)
        .doTest();
  }

  @Test
  public void immutableClassSuperTypeScope() {
    compilationHelper
        .addSourceLines(
            "threadsafety/Super.java",
            """
            package threadsafety;

            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = "Y")
            class Super<Y> {
              @Immutable(containerOf = "X")
              class Inner1<X> {
                private final X x = null;
                private final Y y = null;
              }
            }
            """)
        .addSourceLines(
            "threadsafety/Test.java",
            """
            package threadsafety;

            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = "U")
            class Test<U> extends Super<U> {
              @Immutable
              class Inner2 extends Inner1<U> {}
            }
            """)
        .doTest();
  }

  @Test
  public void immutableClassTypeScope() {
    compilationHelper
        .addSourceLines(
            "threadsafety/Super.java",
            """
            package threadsafety;

            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = "X")
            class Super<X> {
              private final X t = null;
            }
            """)
        .addSourceLines(
            "threadsafety/Test.java",
            """
            package threadsafety;

            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = "T")
            class Test<T> {
              @Immutable
              class Inner extends Super<T> {}
            }
            """)
        .doTest();
  }

  @Test
  public void negativeAnonymousBound() {
    compilationHelper
        .addSourceLines(
            "threadsafety/Super.java",
            """
            package threadsafety;

            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = "T")
            class Super<T> {
              private final T t = null;
            }
            """)
        .addSourceLines(
            "threadsafety/Test.java",
            """
            package threadsafety;

            class Test {
              {
                new Super<String>() {};
              }
            }
            """)
        .doTest();
  }

  @Test
  public void negativeAnonymous() {
    compilationHelper
        .addSourceLines(
            "threadsafety/Super.java",
            """
            package threadsafety;

            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Super {}
            """)
        .addSourceLines(
            "threadsafety/Test.java",
            """
            package threadsafety;

            class Test {
              {
                new Super() {};
              }
            }
            """)
        .doTest();
  }

  @Test
  public void positiveEnumConstant() {
    compilationHelper
        .addSourceLines(
            "threadsafety/Super.java",
            """
            package threadsafety;

            import com.google.errorprone.annotations.Immutable;

            @Immutable
            interface Super {
              int f();
            }
            """)
        .addSourceLines(
            "threadsafety/Test.java",
            """
            package threadsafety;

            import com.google.errorprone.annotations.Immutable;

            @Immutable
            enum Test implements Super {
              INSTANCE {
                // BUG: Diagnostic contains: non-final
                public int x = 0;

                public int f() {
                  return x++;
                }
              }
            }
            """)
        .doTest();
  }

  @Test
  public void negativeEnumConstant() {
    compilationHelper
        .addSourceLines(
            "threadsafety/Super.java",
            """
            package threadsafety;

            import com.google.errorprone.annotations.Immutable;

            @Immutable
            interface Super {
              void f();
            }
            """)
        .addSourceLines(
            "threadsafety/Test.java",
            """
            package threadsafety;

            import com.google.errorprone.annotations.Immutable;

            @Immutable
            enum Test implements Super {
              INSTANCE {
                public void f() {}
              }
            }
            """)
        .doTest();
  }

  // any final null reference constant is immutable, but do we actually care?
  //
  // javac makes it annoying to figure this out - since null isn't a compile-time constant,
  // none of that machinery can be used. Instead, we need to look at the actual AST node
  // for the member declaration to see that it's initialized to null.
  @Ignore
  @Test
  public void immutableNull() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test {
              final int[] xs = null;
            }
            """)
        .doTest();
  }

  @Test
  public void suppressOnField() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test {
              @SuppressWarnings("Immutable")
              final int[] xs = {1};
            }
            """)
        .doTest();
  }

  @Test
  public void suppressOnOneField() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test {
              @SuppressWarnings("Immutable")
              final int[] xs = {1};

              // BUG: Diagnostic contains: arrays are mutable
              final int[] ys = {1};
            }
            """)
        .doTest();
  }

  @Test
  public void twoFieldsInSource() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test {
              // BUG: Diagnostic contains: arrays are mutable
              final int[] xs = {1};
              // BUG: Diagnostic contains: arrays are mutable
              final int[] ys = {1};
            }
            """)
        .doTest();
  }

  @Test
  public void protosNotOnClasspath() {
    compilationHelper
        .addSourceLines(
            "com/google/errorprone/annotations/Immutable.java",
            """
            package com.google.errorprone.annotations;

            import static java.lang.annotation.ElementType.TYPE;
            import static java.lang.annotation.RetentionPolicy.RUNTIME;

            import java.lang.annotation.Retention;
            import java.lang.annotation.Target;

            @Target(TYPE)
            @Retention(RUNTIME)
            public @interface Immutable {
              String[] containerOf() default {};
            }
            """)
        .addSourceLines("Foo.java", "class Foo {}")
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test {
              // BUG: Diagnostic contains: 'Foo' is not annotated with
              // @com.google.errorprone.annotations.Immutable
              final Foo f = null;
            }
            """)
        .setArgs(Arrays.asList("-cp", "NOSUCH"))
        .doTest();
  }

  @Ignore("b/25630186") // don't check enums for immutability yet
  @Test
  public void mutableEnum() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            enum Test {
              ;
              // BUG: Diagnostic contains: @Immutable class has mutable field
              private final Object o = null;
            }
            """)
        .doTest();
  }

  @Ignore("b/25630186") // don't check enums for immutability yet
  @Test
  public void mutableEnumMember() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            enum Test {
              ONE {
                // BUG: Diagnostic contains: @Immutable class has mutable field
                private final Object o = null;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void mutableEnclosing() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            public class Test {
              int x = 0;

              @Immutable
              // BUG: Diagnostic contains: 'Inner' has mutable enclosing instance 'Test'
              public class Inner {
                public int count() {
                  return x++;
                }
              }
            }
            """)
        .doTest();
  }

  /// A sample superclass with a mutable field.
  public static class SuperFieldSuppressionTest {
    @LazyInit public int x = 0;

    public int count() {
      return x++;
    }
  }

  @Test
  public void superFieldSuppression() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            "import com.google.errorprone.annotations.Immutable;",
            "import " + SuperFieldSuppressionTest.class.getCanonicalName() + ";",
            "@Immutable public class Test extends SuperFieldSuppressionTest {}")
        .doTest();
  }

  @Test
  public void rawClass() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test {
              final Class clazz = Test.class;
            }
            """)
        .doTest();
  }

  /// Test class annotated with @Immutable.
  @Immutable(containerOf = {"T"})
  public static class ClassPathTest<T> {}

  @Test
  public void incompleteClassPath() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            "import " + ClassPathTest.class.getCanonicalName() + ";",
            """
            class Test extends ClassPathTest<String> {
              // BUG: Diagnostic contains: 'Test' has non-final field 'x'
              int x;
            }
            """)
        .withClasspath(ImmutableCheckerTest.ClassPathTest.class, ImmutableCheckerTest.class)
        .doTest();
  }

  @Test
  public void knownImmutableFlag() {
    CompilationTestHelper.newInstance(ImmutableChecker.class, getClass())
        .setArgs(ImmutableList.of("-XepOpt:Immutable:KnownImmutable=threadsafety.SomeImmutable"))
        .addSourceLines(
            "threadsafety/SomeImmutable.java",
            """
            package threadsafety;

            class SomeImmutable {}
            """)
        .addSourceLines(
            "threadsafety/Test.java",
            """
            package threadsafety;

            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test {
              public final SomeImmutable s = new SomeImmutable();
            }
            """)
        .doTest();
  }

  @Test
  public void knownUnsafeFlag() {
    CompilationTestHelper.newInstance(ImmutableChecker.class, getClass())
        .setArgs(ImmutableList.of("-XepOpt:Immutable:KnownMutable=threadsafety.SomeUnsafe"))
        .addSourceLines(
            "threadsafety/SomeUnsafe.java",
            """
            package threadsafety;

            class SomeUnsafe {}
            """)
        .addSourceLines(
            "threadsafety/Test.java",
            """
            package threadsafety;

            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test {
              // BUG: Diagnostic contains: 'SomeUnsafe' is mutable
              public final SomeUnsafe s = new SomeUnsafe();
            }
            """)
        .doTest();
  }

  @Test
  public void lazyInit() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import com.google.errorprone.annotations.concurrent.LazyInit;

            @Immutable
            class Test {
              @LazyInit int a = 42;
            }
            """)
        .doTest();
  }

  @Test
  public void lazyInitMutable() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import com.google.errorprone.annotations.concurrent.LazyInit;
            import java.util.List;

            @Immutable
            class Test {
              // BUG: Diagnostic contains: 'List' is mutable
              @LazyInit List<Integer> a = null;
            }
            """)
        .doTest();
  }

  @Test
  public void immutableTypeParameter() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import com.google.errorprone.annotations.ImmutableTypeParameter;

            @Immutable
            class Test<@ImmutableTypeParameter T> {
              final T t = null;
            }
            """)
        .doTest();
  }

  @Test
  public void immutableTypeParameterInstantiation_immutableGenericFromContext_noViolation() {
    compilationHelper
        .addSourceLines(
            "A.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import com.google.errorprone.annotations.ImmutableTypeParameter;

            @Immutable
            class A<@ImmutableTypeParameter T> {}
            """)
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.ImmutableTypeParameter;

            class Test<@ImmutableTypeParameter T> {
              A<T> n() {
                return new A<>();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void immutableTypeParameterInstantiation_mutableGenericFromContext_violation() {
    compilationHelper
        .addSourceLines(
            "A.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import com.google.errorprone.annotations.ImmutableTypeParameter;

            @Immutable
            class A<@ImmutableTypeParameter T> {}
            """)
        .addSourceLines(
            "Test.java",
"""
class Test<T> {
  A<T> n() {
    // BUG: Diagnostic contains: instantiation of 'T' is mutable, 'T' is a mutable type variable
    return new A<>();
  }
}
""")
        .doTest();
  }

  @Test
  public void
      immutableTypeParameterInstantiation_staticMethod_genericParamNotAnnotated_violation() {
    compilationHelper
        .addSourceLines(
            "A.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import com.google.errorprone.annotations.ImmutableTypeParameter;

            @Immutable
            class A<@ImmutableTypeParameter T> {}
            """)
        .addSourceLines(
            "Test.java",
"""
class Test {
  static <T> A<T> m() {
    // BUG: Diagnostic contains: instantiation of 'T' is mutable, 'T' is a mutable type variable
    return new A<>();
  }
}
""")
        .doTest();
  }

  @Test
  public void immutableTypeParameterInstantiation_staticMethod_genericParamAnnotated_noViolation() {
    compilationHelper
        .addSourceLines(
            "A.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import com.google.errorprone.annotations.ImmutableTypeParameter;

            @Immutable
            class A<@ImmutableTypeParameter T> {}
            """)
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.ImmutableTypeParameter;

            class Test {
              static <@ImmutableTypeParameter T> A<T> l() {
                return new A<>();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void immutableTypeParameterInstantiation_genericParamNotAnnotated_violation() {
    compilationHelper
        .addSourceLines(
            "A.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import com.google.errorprone.annotations.ImmutableTypeParameter;

            @Immutable
            class A<@ImmutableTypeParameter T> {}
            """)
        .addSourceLines(
            "Test.java",
"""
class Test {
  <T> A<T> k() {
    // BUG: Diagnostic contains: instantiation of 'T' is mutable, 'T' is a mutable type variable
    return new A<>();
  }
}
""")
        .doTest();
  }

  @Test
  public void immutableTypeParameterInstantiation_genericParamAnnotated_noViolation() {
    compilationHelper
        .addSourceLines(
            "A.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import com.google.errorprone.annotations.ImmutableTypeParameter;

            @Immutable
            class A<@ImmutableTypeParameter T> {}
            """)
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.ImmutableTypeParameter;

            class Test {
              <@ImmutableTypeParameter T> A<T> k() {
                return new A<>();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void immutableTypeParameterInstantiation_genericParamExtendsMutable_violation() {
    compilationHelper
        .addSourceLines(
            "MyMutableType.java",
            """
            class MyMutableType {}
            """)
        .addSourceLines(
            "A.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import com.google.errorprone.annotations.ImmutableTypeParameter;

            @Immutable
            class A<@ImmutableTypeParameter T> {}
            """)
        .addSourceLines(
            "Test.java",
"""
class Test {
  <T extends MyMutableType> A<T> i() {
    // BUG: Diagnostic contains: instantiation of 'T' is mutable, 'T' is a mutable type variable
    return new A<>();
  }
}
""")
        .doTest();
  }

  @Test
  public void immutableTypeParameterInstantiation_genericParamExtendsImmutable_noViolation() {
    compilationHelper
        .addSourceLines(
            "MyImmutableType.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class MyImmutableType {}
            """)
        .addSourceLines(
            "A.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import com.google.errorprone.annotations.ImmutableTypeParameter;

            @Immutable
            class A<@ImmutableTypeParameter T> {}
            """)
        .addSourceLines(
            "Test.java",
            """
            class Test {
              <T extends MyImmutableType> A<T> h() {
                return new A<>();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void immutableTypeParameterInstantiation_violation() {
    compilationHelper
        .addSourceLines(
            "A.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import com.google.errorprone.annotations.ImmutableTypeParameter;

            @Immutable
            class A<@ImmutableTypeParameter T> {}
            """)
        .addSourceLines(
            "Test.java",
            """
            class Test {
              A<Object> g() {
                // BUG: Diagnostic contains: instantiation of 'T' is mutable, 'Object' is mutable
                return new A<>();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void immutableTypeParameterInstantiation_noViolation() {
    compilationHelper
        .addSourceLines(
            "A.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import com.google.errorprone.annotations.ImmutableTypeParameter;

            @Immutable
            class A<@ImmutableTypeParameter T> {}
            """)
        .addSourceLines(
            "Test.java",
            """
            class Test {
              A<String> f() {
                return new A<>();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void immutableTypeParameterUsage() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.ImmutableTypeParameter;

            class T {
              static <@ImmutableTypeParameter T> void f() {}
            }
            """)
        .doTest();
  }

  @Test
  public void immutableTypeParameterUsage_interface() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import com.google.errorprone.annotations.ImmutableTypeParameter;

            @Immutable
            interface T<@ImmutableTypeParameter T> {}
            """)
        .doTest();
  }

  @Test
  public void immutableTypeParameterMutableClass() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.ImmutableTypeParameter;

            class A<@ImmutableTypeParameter T> {}
            """)
        .doTest();
  }

  @Test
  public void immutableTypeParameter_notAllTypeVarsInstantiated() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.ImmutableTypeParameter;
            import java.util.function.Function;

            class Test {
              public final <A> void f1(A transform) {}

              public <B, @ImmutableTypeParameter C> C f2(Function<B, C> fn) {
                return null;
              }

              public final <D, E> void f3(Function<D, E> fn) {
                // BUG: Diagnostic contains: instantiation of 'C' is mutable
                // 'E' is a mutable type variable
                f1(f2(fn));
              }
            }
            """)
        .doTest();
  }

  // javac does not instantiate type variables when they are not used, so we cannot check whether
  // their instantiations are immutable.
  @Ignore
  @Test
  public void immutableTypeParameter_notAllTypeVarsInstantiated_shouldFail() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.ImmutableTypeParameter;
            import java.util.function.Function;

            class Test {
              public final <A> void f1(A transform) {}

              public <@ImmutableTypeParameter B, C> C f2(Function<B, C> fn) {
                return null;
              }

              public final <D, E> void f3(Function<D, E> fn) {
                // BUG: Diagnostic contains: instantiation of 'B' is mutable
                // 'D' is a mutable type variable
                f1(f2(fn));
              }
            }
            """)
        .doTest();
  }

  @Test
  public void containerOf_extendsThreadSafe() {
    compilationHelper
        .addSourceLines(
            "X.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class X<V> {}
            """)
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = {"Y"})
            // BUG: Diagnostic contains: 'X' is not a container of 'V'
            class Test<Y> extends X<Y> {
              private final Y t = null;
            }
            """)
        .doTest();
  }

  @Test
  public void containerOf_extendsThreadSafeContainerOf() {
    compilationHelper
        .addSourceLines(
            "X.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = {"V"})
            class X<V> {}
            """)
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = {"Y"})
            class Test<Y> extends X<Y> {
              private final Y t = null;
            }
            """)
        .doTest();
  }

  @Test
  public void containerOf_extendsThreadSafe_nonContainer() {
    compilationHelper
        .addSourceLines(
            "X.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = {"V"})
            class X<U, V> {}
            """)
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = {"Y"})
            class Test<Y> extends X<Object, Y> {
              private final Y t = null;
            }
            """)
        .doTest();
  }

  @Test
  public void containerOf_extendsThreadSafe_interface() {
    compilationHelper
        .addSourceLines(
            "X.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            interface X<V> {}
            """)
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = {"Y"})
            // BUG: Diagnostic contains: 'X' is not a container of 'V'
            class Test<Y> implements X<Y> {
              private final Y t = null;
            }
            """)
        .doTest();
  }

  @Test
  public void containerOf_field() {
    compilationHelper
        .addSourceLines(
            "X.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            interface X<Y> {}
            """)
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = "V")
            class Test<V> {
              private final X<V> t = null;
            }
            """)
        .doTest();
  }

  @Test
  public void annotatedClassType() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import static java.lang.annotation.ElementType.TYPE_USE;

            import java.lang.annotation.Target;

            @Target(TYPE_USE)
            @interface A {}

            class Test {
              Object o = new @A Object();
            }
            """)
        .doTest();
  }

  @Ignore("b/77333859")
  @Test
  public void immutableInterfaceImplementationCapturesMutableState() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            interface I {
              int f();
            }

            class Test {
              int x;
              I one =
                  new I() {
                    public int f() {
                      return x++;
                    }
                  };
              I two = () -> x++;
            }
            """)
        .doTest();
  }

  @Test
  public void immutableUpperBound() {
    compilationHelper
        .addSourceLines(
            "MyImmutableType.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class MyImmutableType {}
            """)
        .addSourceLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableList;
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test<T extends MyImmutableType, U extends T> {
              final T t = null;
              final U u = null;
              final ImmutableList<? extends U> v = null;
            }
            """)
        .doTest();
  }

  @Test
  public void immutableRecursiveUpperBound() {
    compilationHelper
        .addSourceLines(
            "Recursive.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            abstract class Recursive<T extends Recursive<T>> {
              final T x = null;
            }
            """)
        .doTest();
  }

  @Test
  public void immutableRecursiveUpperBound_notImmutable() {
    compilationHelper
        .addSourceLines(
            "Recursive.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import java.util.List;

            @Immutable
            abstract class Recursive<T extends Recursive<T>> {
              final T x = null;
              // BUG: Diagnostic contains: 'Recursive' has field 'y' of type 'java.util.List<T>'
              final List<T> y = null;
            }
            """)
        .doTest();
  }

  @Test
  public void immutableUpperBoundAndContainerOfInconsistency() {
    compilationHelper
        .addSourceLines(
            "ImmutableInterface.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            interface ImmutableInterface {}
            """)
        .addSourceLines(
            "MutableImpl.java",
            """
            @SuppressWarnings("Immutable")
            class MutableImpl implements ImmutableInterface {
              int mutableField;
            }
            """)
        .addSourceLines(
            "WithContainerOf.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = "T")
            class WithContainerOf<T extends ImmutableInterface> {
              final T x = null;
            }
            """)
        .addSourceLines(
            "WithoutContainerOf.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class WithoutContainerOf<T extends ImmutableInterface> {
              final T x = null;
            }
            """)
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test {
              final WithContainerOf<ImmutableInterface> a = null;
              final WithoutContainerOf<ImmutableInterface> b = null;
              // MutableImpl is assumed to be immutable given it subclasses ImmutableInterface.
              final WithContainerOf<MutableImpl> c = null;
              final WithoutContainerOf<MutableImpl> d = null;
            }
            """)
        .doTest();
  }

  // regression test for b/77781008
  @Test
  public void immutableTypeParameter_twoInstantiations() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import com.google.errorprone.annotations.ImmutableTypeParameter;

            @Immutable
            class Test<@ImmutableTypeParameter T> {
              <@ImmutableTypeParameter T> T f(T t) {
                return t;
              }

              <@ImmutableTypeParameter T> void g(T a, T b) {}

              @Immutable
              interface I {}

              void test(I i) {
                g(f(i), f(i));
              }
            }
            """)
        .doTest();
  }

  // regression test for b/148734874
  @Test
  public void immutableTypeParameter_instantiations_negative() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import com.google.errorprone.annotations.ImmutableTypeParameter;

            abstract class T {
              interface S<T> {}

              interface L<T> {}

              interface A {}

              @Immutable
              interface B extends A {}

              @Immutable
              interface C extends B {}

              abstract <X, Y, Z> void h(S<X> firstType, S<Y> secondType, S<Z> thirdType);

              abstract <@ImmutableTypeParameter E extends A> S<E> f(Class<E> entityClass);

              abstract <T> S<L<T>> g(S<T> element);

              void test() {
                // BUG: Diagnostic contains: the declaration of type 'T.A' is not annotated
                h(f(A.class), g(f(B.class)), g(f(C.class)));
              }
            }
            """)
        .doTest();
  }

  // regression test for b/181262633
  @Test
  public void immutableTypeParameter_rawSuper() {
    compilationHelper
        .addSourceLines(
            "A.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import com.google.errorprone.annotations.ImmutableTypeParameter;

            @Immutable
            class S<@ImmutableTypeParameter X> {}
            """)
        .addSourceLines(
            "Test.java",
"""
import com.google.errorprone.annotations.Immutable;
import com.google.errorprone.annotations.ImmutableTypeParameter;

@Immutable
// BUG: Diagnostic contains: 'S' required instantiation of 'X' with type parameters, but was raw
class T<@ImmutableTypeParameter X> extends S {}
""")
        .doTest();
  }

  @Test
  public void mutable_noViolation() {
    withImmutableTypeParameterGeneric()
        .addSourceLines(
            "MutableClass.java",
            """
            class MutableClass {}
            """)
        .addSourceLines(
            "Test.class",
            """
            class Test {
              private GenericWithImmutableParam<MutableClass> field;
            }
            """)
        .doTest();
  }

  @Test
  public void containerOf_noViolation() {
    withImmutableTypeParameterGeneric()
        .addSourceLines(
            "ImmutableContainer.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = "T")
            class ImmutableContainer<T> {}
            """)
        .addSourceLines(
            "Test.class",
            """
            class Test {
              private GenericWithImmutableParam<ImmutableContainer<Object>> field;
            }
            """)
        .doTest();
  }

  @Test
  public void nestedImmutableTypeParameter_noViolation() {
    withImmutableTypeParameterGeneric()
        .addSourceLines(
            "Test.class",
            """
            class Test<T> {
              private GenericWithImmutableParam<T> field;
            }
            """)
        .doTest();
  }

  @Test
  public void localVariable_noViolation() {
    withImmutableTypeParameterGeneric()
        .addSourceLines(
            "MutableClass.java",
            """
            class MutableClass {}
            """)
        .addSourceLines(
            "Test.class",
            """
            class Test {
              public void method() {
                GenericWithImmutableParam<MutableClass> value = null;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void parameter_noViolation() {
    withImmutableTypeParameterGeneric()
        .addSourceLines(
            "MutableClass.java",
            """
            class MutableClass {}
            """)
        .addSourceLines(
            "Test.class",
            """
            class Test {
              public void method(GenericWithImmutableParam<MutableClass> value) {}
            }
            """)
        .doTest();
  }

  @Test
  public void returnValue_noViolation() {
    withImmutableTypeParameterGeneric()
        .addSourceLines(
            "MutableClass.java",
            """
            class MutableClass {}
            """)
        .addSourceLines(
            "Test.class",
            """
            class Test {
              public GenericWithImmutableParam<MutableClass> method() {
                return null;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void genericStaticMethodParam_noViolation() {
    withImmutableTypeParameterGeneric()
        .addSourceLines(
            "Test.class",
            """
            class Test {
              public static <T> void method(GenericWithImmutableParam<T> value) {}
            }
            """)
        .doTest();
  }

  @Test
  public void genericStaticMethodReturnValue_noViolation() {
    withImmutableTypeParameterGeneric()
        .addSourceLines(
            "Test.class",
            """
            class Test {
              public static <T> GenericWithImmutableParam<T> method() {
                return null;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void methodParameter_noViolation() {
    withImmutableTypeParameterGeneric()
        .addSourceLines(
            "Test.class",
            """
            class Test<T> {
              public void method(GenericWithImmutableParam<T> value) {}
            }
            """)
        .doTest();
  }

  @Test
  public void methodReturnValue_noViolation() {
    withImmutableTypeParameterGeneric()
        .addSourceLines(
            "Test.class",
            """
            class Test<T> {
              public GenericWithImmutableParam<T> method() {
                return null;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void constructorParam_noViolation() {
    withImmutableTypeParameterGeneric()
        .addSourceLines(
            "Test.class",
            """
            class Test<T> {
              public Test(GenericWithImmutableParam<T> param) {}
            }
            """)
        .doTest();
  }

  @Test
  public void typecast_noViolation() {
    withImmutableTypeParameterGeneric()
        .addSourceLines(
            "MutableClass.java",
            """
            class MutableClass {}
            """)
        .addSourceLines(
            "Test.class",
            """
            class Test {
              public void method() {
                Object obj = (GenericWithImmutableParam<MutableClass>) null;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void new_violation() {
    withImmutableTypeParameterGeneric()
        .addSourceLines(
            "MutableClass.java",
            """
            class MutableClass {}
            """)
        .addSourceLines(
            "Test.class",
            """
            class Test {
              public Object method() {
                // BUG: Diagnostic contains: instantiation of 'T' is mutable, the declaration of
                // type 'MutableClass' is not annotated with
                // @com.google.errorprone.annotations.Immutable
                return new GenericWithImmutableParam<MutableClass>();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void typeParameterExtendsMutable_noViolation() {
    withImmutableTypeParameterGeneric()
        .addSourceLines(
            "MutableClass.java",
            """
            class MutableClass {}
            """)
        .addSourceLines(
            "Test.class",
            """
            class Test {
              public void method() {
                GenericWithImmutableParam<? extends MutableClass> value = null;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void typeParameterExtendsImmutable_noViolation() {
    withImmutableTypeParameterGeneric()
        .addSourceLines(
            "ImmutableClass.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class ImmutableClass {}
            """)
        .addSourceLines(
            "Test.class",
            """
            class Test {
              public void method() {
                GenericWithImmutableParam<? extends ImmutableClass> value = null;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void typeParameterSuper_noViolation() {
    withImmutableTypeParameterGeneric()
        .addSourceLines(
            "ImmutableClass.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class ImmutableClass {}
            """)
        .addSourceLines(
            "Test.class",
            """
            class Test {
              public void method() {
                GenericWithImmutableParam<? super ImmutableClass> value = null;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void extendsImmutable_noViolation() {
    withImmutableTypeParameterGeneric()
        .addSourceLines(
            "ImmutableClass.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class ImmutableClass {}
            """)
        .addSourceLines(
            "ChildGenericWithImmutableParam.java",
            """
            class ChildGenericWithImmutableParam<T extends ImmutableClass>
                extends GenericWithImmutableParam<T> {}
            """)
        .doTest();
  }

  @Test
  public void methodInvocation_violation() {
    compilationHelper
        .addSourceLines(
            "MutableClass.java",
            """
            class MutableClass {}
            """)
        .addSourceLines(
            "Clazz.java",
            """
            import com.google.errorprone.annotations.ImmutableTypeParameter;

            class Clazz {
              public <@ImmutableTypeParameter T> void method(int m, T v) {}
            }
            """)
        .addSourceLines(
            "Invoker.java",
"""
class Invoker {
  public void method() {
    // BUG: Diagnostic contains: instantiation of 'T' is mutable, the declaration of type
    // 'MutableClass' is not annotated with @com.google.errorprone.annotations.Immutable
    new Clazz().method(78, new MutableClass());
  }
}
""")
        .doTest();
  }

  @Test
  public void containerOfAsImmutableTypeParameter_noViolation() {
    withImmutableTypeParameterGeneric()
        .addSourceLines(
            "Container.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = {"T"})
            class Container<T> {}
            """)
        .addSourceLines(
            "Clazz.java",
            """
            class Clazz<T> {
              private GenericWithImmutableParam<Container<T>> container;
            }
            """)
        .doTest();
  }

  @Test
  public void containerOfAsImmutableTypeParameterInSameClass_noViolation() {
    withImmutableTypeParameterGeneric()
        .addSourceLines(
            "Container.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable(containerOf = {"T"})
            class Container<T> {
              GenericWithImmutableParam<T> method() {
                return null;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void immutableTypeParameter_recursiveUpperBound() {
    compilationHelper
        .addSourceLines(
            "B.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            abstract class B<T extends B<T>> {}
            """)
        .doTest();
  }

  @Test
  public void immutableTypeParameter_recursiveUpperBoundUsage() {
    compilationHelper
        .addSourceLines(
            "B.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            interface B<T extends B<T>> {}
            """)
        .addSourceLines(
            "A.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class A implements B<A> {
              final B<A> value = null;
            }
            """)
        .doTest();
  }

  @Test
  public void wildcard_noViolation() {
    withImmutableTypeParameterGeneric()
        .addSourceLines(
            "Test.class",
            """
            class Test {
              private final GenericWithImmutableParam<?> value = null;
            }
            """)
        .doTest();
  }

  @Test
  public void immutableTypeParameter_anonymousInstantiation_noViolation() {
    withImmutableTypeParameterGeneric()
        .addSourceLines(
            "Clazz.java",
            """
            class Clazz {
              private static final GenericWithImmutableParam<String> value =
                  new GenericWithImmutableParam<String>() {};
            }
            """)
        .doTest();
  }

  @Test
  public void immutableTypeParameter_anonymousInstantiation_violation() {
    withImmutableTypeParameterGeneric()
        .addSourceLines(
            "Clazz.java",
"""
class Clazz {
  private static final GenericWithImmutableParam<MutableClass> value =
      // BUG: Diagnostic contains: instantiation of 'T' is mutable, the declaration of type
      // 'Clazz.MutableClass' is not annotated with @com.google.errorprone.annotations.Immutable
      new GenericWithImmutableParam<MutableClass>() {};

  private static class MutableClass {}
}
""")
        .doTest();
  }

  @Test
  public void nonGeneric_inheritanceClass_noViolation() {
    withImmutableTypeParameterGeneric()
        .addSourceLines(
            "ChildGenericWithImmutableParam.java",
            """
            class ChildGenericWithImmutableParam extends GenericWithImmutableParam<String> {}
            """)
        .doTest();
  }

  @Test
  public void nonGeneric_inheritanceClass_violation() {
    withImmutableTypeParameterGeneric()
        .addSourceLines("MutableClass.java", "class MutableClass {}")
        .addSourceLines(
            "ChildGenericWithImmutableParam.java",
"""
// BUG: Diagnostic contains: instantiation of 'T' is mutable, the declaration of type 'MutableClass'
// is not annotated with @com.google.errorprone.annotations.Immutable
class ChildGenericWithImmutableParam extends GenericWithImmutableParam<MutableClass> {}
""")
        .doTest();
  }

  @Test
  public void nonGeneric_inheritanceInterface_noViolation() {
    compilationHelper
        .addSourceLines(
            "GenericWithImmutableParamIface.java",
            """
            import com.google.errorprone.annotations.ImmutableTypeParameter;

            interface GenericWithImmutableParamIface<@ImmutableTypeParameter T> {}
            """)
        .addSourceLines(
            "ChildGenericWithImmutableParam.java",
"""
class ChildGenericWithImmutableParam implements GenericWithImmutableParamIface<String> {}
""")
        .doTest();
  }

  @Test
  public void nonGeneric_inheritanceInterface_violation() {
    compilationHelper
        .addSourceLines(
            "GenericWithImmutableParamIface.java",
            """
            import com.google.errorprone.annotations.ImmutableTypeParameter;

            interface GenericWithImmutableParamIface<@ImmutableTypeParameter T> {}
            """)
        .addSourceLines("MutableClass.java", "class MutableClass {}")
        .addSourceLines(
            "ChildGenericWithImmutableParam.java",
"""
// BUG: Diagnostic contains: instantiation of 'T' is mutable, the declaration of type 'MutableClass'
// is not annotated with @com.google.errorprone.annotations.Immutable
class ChildGenericWithImmutableParam implements GenericWithImmutableParamIface<MutableClass> {}
""")
        .doTest();
  }

  @Test
  public void inheritanceClass_violation() {
    withImmutableTypeParameterGeneric()
        .addSourceLines(
            "ChildGenericWithImmutableParam.java",
"""
// BUG: Diagnostic contains: instantiation of 'T' is mutable, 'T' is a mutable type variable
class ChildGenericWithImmutableParam<T> extends GenericWithImmutableParam<T> {}
""")
        .doTest();
  }

  @Test
  public void inheritanceClass_noViolation() {
    withImmutableTypeParameterGeneric()
        .addSourceLines(
            "ChildGenericWithImmutableParam.java",
            """
            import com.google.errorprone.annotations.ImmutableTypeParameter;

            class ChildGenericWithImmutableParam<@ImmutableTypeParameter T>
                extends GenericWithImmutableParam<T> {}
            """)
        .doTest();
  }

  @Test
  public void inheritanceInterface_violation() {
    compilationHelper
        .addSourceLines(
            "GenericWithImmutableParamIface.java",
            """
            import com.google.errorprone.annotations.ImmutableTypeParameter;

            interface GenericWithImmutableParamIface<@ImmutableTypeParameter T> {}
            """)
        .addSourceLines(
            "ChildGenericWithImmutableParam.java",
"""
// BUG: Diagnostic contains: instantiation of 'T' is mutable, 'T' is a mutable type variable
class ChildGenericWithImmutableParam<T> implements GenericWithImmutableParamIface<T> {}
""")
        .doTest();
  }

  @Test
  public void inheritanceInterface_noViolation() {
    compilationHelper
        .addSourceLines(
            "GenericWithImmutableParamIface.java",
            """
            import com.google.errorprone.annotations.ImmutableTypeParameter;

            interface GenericWithImmutableParamIface<@ImmutableTypeParameter T> {}
            """)
        .addSourceLines(
            "ChildGenericWithImmutableParam.java",
            """
            import com.google.errorprone.annotations.ImmutableTypeParameter;

            class ChildGenericWithImmutableParam<@ImmutableTypeParameter T>
                implements GenericWithImmutableParamIface<T> {}
            """)
        .doTest();
  }

  @CanIgnoreReturnValue
  private CompilationTestHelper withImmutableTypeParameterGeneric() {
    return compilationHelper.addSourceLines(
        "GenericWithImmutableParam.java",
        """
        import com.google.errorprone.annotations.ImmutableTypeParameter;

        class GenericWithImmutableParam<@ImmutableTypeParameter T> {}
        """);
  }

  @Test
  public void lambda_cannotCloseAroundMutableField() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            class Test {
              @Immutable
              interface ImmutableFunction<A, B> {
                A apply(B b);
              }

              private int a = 0;

              void test(ImmutableFunction<Integer, Integer> f) {
                // BUG: Diagnostic contains:
                test(x -> ++a);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void lambda_canCloseAroundImmutableField() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            class Test {
              @Immutable
              interface ImmutableFunction<A, B> {
                A apply(B b);
              }

              private final int b = 1;

              void test(ImmutableFunction<Integer, Integer> f) {
                test(x -> b);
                test(x -> this.b);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void lambda_cannotCloseAroundMutableFieldQualifiedWithThis() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            class Test {
              @Immutable
              interface ImmutableFunction<A, B> {
                A apply(B b);
              }

              private int b = 1;

              void test(ImmutableFunction<Integer, Integer> f) {
                // BUG: Diagnostic contains:
                test(x -> this.b);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void lambda_cannotCloseAroundMutableLocal() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import java.util.ArrayList;
            import java.util.List;

            class Test {
              @Immutable
              interface ImmutableFunction<A, B> {
                A apply(B b);
              }

              void test(ImmutableFunction<Integer, Integer> f) {
                List<Integer> xs = new ArrayList<>();
                // BUG: Diagnostic contains:
                test(x -> xs.get(x));
              }
            }
            """)
        .doTest();
  }

  @Test
  public void notImmutableAnnotatedLambda_noFinding() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import java.util.ArrayList;
            import java.util.List;
            import java.util.function.Function;

            class Test {
              void test(Function<Integer, Integer> f) {
                List<Integer> xs = new ArrayList<>();
                test(x -> xs.get(x));
              }
            }
            """)
        .doTest();
  }

  @Test
  public void lambda_canHaveMutableVariablesWithin() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import java.util.ArrayList;
            import java.util.List;

            class Test {
              @Immutable
              interface ImmutableFunction<A, B> {
                A apply(B b);
              }

              void test(ImmutableFunction<Integer, Integer> f) {
                test(
                    x -> {
                      List<Integer> xs = new ArrayList<>();
                      return xs.get(x);
                    });
              }
            }
            """)
        .doTest();
  }

  @Test
  public void lambda_canAccessStaticField() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            class Test {
              @Immutable
              interface ImmutableFunction<A, B> {
                A apply(B b);
              }

              static class A {
                public static int FOO = 1;
              }

              void test(ImmutableFunction<Integer, Integer> f) {
                test(x -> A.FOO);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void lambda_cannotCallMethodOnMutableClass() {
    compilationHelper
        .addSourceLines(
            "Test.java",
"""
import com.google.errorprone.annotations.Immutable;

abstract class Test {
  @Immutable
  interface ImmutableFunction<A, B> {
    A apply(B b);
  }

  abstract int mutable(int a);

  void test(ImmutableFunction<Integer, Integer> f) {
    // BUG: Diagnostic contains: This lambda implements @Immutable interface 'ImmutableFunction',
    // but accesses instance method(s) 'mutable' on 'Test' which is not @Immutable
    test(x -> mutable(x));
    // BUG: Diagnostic contains: This lambda implements @Immutable interface 'ImmutableFunction',
    // but closes over 'this', which is not @Immutable because 'Test' has field 'this' of type
    // 'Test', the declaration of type 'Test' is not annotated with
    // @com.google.errorprone.annotations.Immutable
    test(x -> this.mutable(x));
  }
}
""")
        .doTest();
  }

  @Test
  public void lambda_canCallMethodOnImmutableClass() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            abstract class Test {
              @Immutable
              interface ImmutableFunction<A, B> {
                A apply(B b);
              }

              abstract int mutable(int a);

              void test(ImmutableFunction<Integer, Integer> f) {
                test(x -> mutable(x));
                test(x -> this.mutable(x));
              }
            }
            """)
        .doTest();
  }

  @Test
  public void checksEffectiveTypeOfReceiver() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import java.util.function.Function;

            @Immutable
            abstract class Test {
              @Immutable
              interface ImmutableFunction<A, B> extends Function<A, B> {
                default <C> ImmutableFunction<A, C> andThen(ImmutableFunction<B, C> fn) {
                  return x -> fn.apply(apply(x));
                }
              }
            }
            """)
        .doTest();
  }

  @Test
  public void checksEffectiveTypeOfReceiver_whenNotDirectOuterClass() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import java.util.function.Function;

            @Immutable
            abstract class Test implements Function<String, String> {
              @Immutable
              interface ImmutableFunction {
                String apply(String a);
              }

              class A {
                ImmutableFunction asImmutable() {
                  return x -> apply(x);
                }
              }
            }
            """)
        .doTest();
  }

  @Test
  public void methodReference_onImmutableType() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableMap;
            import com.google.errorprone.annotations.Immutable;

            abstract class Test {
              @Immutable
              interface ImmutableFunction {
                String apply(String b);
              }

              void test(ImmutableFunction f) {
                ImmutableMap<String, String> map = ImmutableMap.of();
                test(map::get);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void methodReference_onMutableType() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import java.util.HashMap;
            import java.util.Map;

            abstract class Test {
              @Immutable
              interface ImmutableFunction {
                String apply(String b);
              }

              void test(ImmutableFunction f) {
                Map<String, String> map = new HashMap<>();
                // BUG: Diagnostic contains:
                test(map::get);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void methodReference_onSubtypeOfImmutableType() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            abstract class Test {
              @Immutable
              interface ImmutableFunction {
                String apply(String b);
              }

              interface SubFunction extends ImmutableFunction {}

              void test(ImmutableFunction f) {
                SubFunction sf = null;
                test(sf::apply);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void methodReference_onExpressionWithMutableType() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.common.collect.Maps;
            import com.google.errorprone.annotations.Immutable;

            abstract class Test {
              @Immutable
              interface ImmutableFunction {
                String apply(String b);
              }

              void test(ImmutableFunction f) {
                // BUG: Diagnostic contains:
                test(Maps.<String, String>newHashMap()::get);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void methodReference_toStaticMethod() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.common.collect.Lists;
            import com.google.errorprone.annotations.Immutable;

            abstract class Test {
              @Immutable
              interface ImmutableProvider {
                Object get();
              }

              void test(ImmutableProvider f) {
                test(Lists::newArrayList);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void methodReference_toUnboundMethodReference() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import java.util.Set;

            abstract class Test {
              @Immutable
              interface ImmutableBiConsumer {
                void accept(Set<String> xs, String x);
              }

              void test(ImmutableBiConsumer c) {
                test(Set::add);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void methodReference_toConstructor() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import java.util.ArrayList;

            abstract class Test {
              @Immutable
              interface ImmutableProvider {
                Object get();
              }

              void test(ImmutableProvider f) {
                test(ArrayList::new);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void methodReference_immutableTypeParam() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.ImmutableTypeParameter;
            import java.util.ArrayList;

            abstract class Test {
              interface ImmutableProvider<@ImmutableTypeParameter T> {
                T get();
              }

              void test(ImmutableProvider<?> f) {
                // BUG: Diagnostic contains:
                test(ArrayList::new);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void lambda_immutableTypeParam() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.ImmutableTypeParameter;
            import java.util.ArrayList;

            abstract class Test {
              interface ImmutableProvider<@ImmutableTypeParameter T> {
                T get();
              }

              void test(ImmutableProvider<?> f) {
                // BUG: Diagnostic contains:
                test(() -> new ArrayList<>());
              }
            }
            """)
        .doTest();
  }

  @Test
  public void chainedGettersAreAcceptable() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import java.util.ArrayList;
            import java.util.List;

            class Test {
              final Test t = null;
              final List<String> xs = new ArrayList<>();

              final List<String> getXs() {
                return xs;
              }

              @Immutable
              interface ImmutableFunction {
                String apply(String b);
              }

              void test(ImmutableFunction f) {
                test(
                    x -> {
                      Test t = new Test();
                      return t.xs.get(0) + t.getXs().get(0) + t.t.t.xs.get(0);
                    });
              }
            }
            """)
        .doTest();
  }

  @Test
  public void anonymousClass_cannotCloseAroundMutableLocal() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import java.util.ArrayList;
            import java.util.List;

            class Test {
              @Immutable
              interface ImmutableFunction<A, B> {
                A apply(B b);
              }

              void test(ImmutableFunction<Integer, Integer> f) {
                List<Integer> xs = new ArrayList<>();
                test(
                    // BUG: Diagnostic contains:
                    new ImmutableFunction<>() {
                      @Override
                      public Integer apply(Integer x) {
                        return xs.get(x);
                      }
                    });
              }
            }
            """)
        .doTest();
  }

  @Test
  public void anonymousClass_hasMutableFieldSuppressed_noWarningAtUsageSite() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import java.util.ArrayList;
            import java.util.List;

            class Test {
              @Immutable
              interface ImmutableFunction<A, B> {
                A apply(B b);
              }

              void test(ImmutableFunction<Integer, Integer> f) {
                test(
                    new ImmutableFunction<>() {
                      @Override
                      public Integer apply(Integer x) {
                        return xs.get(x);
                      }

                      @SuppressWarnings("Immutable")
                      List<Integer> xs = new ArrayList<>();
                    });
              }
            }
            """)
        .doTest();
  }

  @Test
  public void anonymousClass_canCallSuperMethodOnNonImmutableSuperClass() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            class Test {
              interface Function<A, B> {
                default void foo() {}
              }

              @Immutable
              interface ImmutableFunction<A, B> extends Function<A, B> {
                A apply(B b);
              }

              void test(ImmutableFunction<Integer, Integer> f) {
                test(
                    new ImmutableFunction<>() {
                      @Override
                      public Integer apply(Integer x) {
                        foo();
                        return 0;
                      }
                    });
              }
            }
            """)
        .doTest();
  }

  @Test
  public void switchExpressionsResultingInGenericTypes_doesNotThrow() {
    compilationHelper
        .addSourceLines(
            "Kind.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            enum Kind {
              A,
              B;
            }
            """)
        .addSourceLines(
            "Test.java",
            """
            import java.util.Optional;
            import java.util.function.Supplier;

            class Test {
              Supplier<Optional<String>> test(Kind kind) {
                return switch (kind) {
                  case A -> Optional::empty;
                  case B -> () -> Optional.of("");
                };
              }
            }
            """)
        .doTest();
  }

  @Test
  public void switchExpressionsYieldStatement_doesNotThrow() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              String test(String mode) {
                return switch (mode) {
                  case "random" -> {
                    yield "foo";
                  }
                  default -> throw new IllegalArgumentException();
                };
              }
            }
            """)
        .doTest();
  }

  @Test
  public void switchExpressionsMethodReference_doesNotThrow() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import java.util.function.Supplier;

            class Test {
              Supplier<Double> test(String mode) {
                return switch (mode) {
                  case "random" -> Math::random;
                  default -> throw new IllegalArgumentException();
                };
              }
            }
            """)
        .doTest();
  }

  @Test
  public void switchExpressionsYieldStatementMethodReference_doesNotThrow() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import java.util.function.Supplier;

            class Test {
              Supplier<Double> test(String mode) {
                return switch (mode) {
                  case "random" -> {
                    yield Math::random;
                  }
                  default -> throw new IllegalArgumentException();
                };
              }
            }
            """)
        .doTest();
  }

  @Test
  public void enumBound() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            class Test<E extends Enum<E>> {
              private final E e;

              Test(E e) {
                this.e = e;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void mutableRecord() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import java.util.List;

            @Immutable
            // BUG: Diagnostic contains: 'R' has field 'xs'
            record R(List<String> xs) {}
            """)
        .doTest();
  }

  @Test
  public void immutableRecord() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableList;
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            record R(ImmutableList<String> xs) {}
            """)
        .doTest();
  }

  @Test
  public void subtyping() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            interface ImmutableInterface {}

            @Immutable
            abstract class ImmutableAbstractClass {}

            class B implements ImmutableInterface {}

            class D extends ImmutableAbstractClass {}

            class F implements ImmutableInterface {
              // BUG: Diagnostic contains: has non-final field
              Object unsafe;
            }

            class H extends ImmutableAbstractClass {
              // BUG: Diagnostic contains: has non-final field
              Object unsafe;
            }
            """)
        .doTest();
  }

  @Test
  public void deepHierarchy() {
    compilationHelper
        .addSourceLines(
            "DeepHierarchyTest.java",
            """
            interface I0 {}

            interface I1 extends I0 {}

            interface I2 extends I1 {}

            interface I3 extends I2 {}

            interface I4 extends I3 {}

            interface I5 extends I4 {}

            interface I6 extends I5 {}

            interface I7 extends I6 {}

            interface I8 extends I7 {}

            interface I9 extends I8 {}

            interface I10 extends I9 {}

            interface I11 extends I10 {}

            interface I12 extends I11 {}

            interface I13 extends I12 {}

            interface I14 extends I13 {}

            interface I15 extends I14 {}

            interface I16 extends I15 {}

            interface I17 extends I16 {}

            interface I18 extends I17 {}

            interface I19 extends I18 {}

            interface I20 extends I19 {}

            interface I21 extends I20 {}

            interface I22 extends I21 {}

            interface I23 extends I22 {}

            interface I24 extends I23 {}

            interface I25 extends I24 {}

            interface I26 extends I25 {}

            interface I27 extends I26 {}

            interface I28 extends I27 {}

            interface I29 extends I28 {}
            """)
        .doTest();
  }

  @Test
  public void jdkImmutableCollectionFields() {
    compilationHelper
        .setArgs("-XepOpt:Immutable:AllowJdkImmutableCollections=true")
        .addSourceLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableList;
            import com.google.errorprone.annotations.Immutable;
            import java.util.Collections;
            import java.util.List;
            import java.util.Map;
            import java.util.Set;
            import java.util.stream.Collectors;
            import java.util.stream.Stream;

            @Immutable(containerOf = "T")
            final class Test<T> {
              final List<String> xs = List.of("a");
              final Set<Integer> ys;
              final Map<String, Integer> zs = Collections.emptyMap();
              final Map<String, Integer> mapOfEntries = Map.ofEntries(Map.entry("a", 1));
              final Set<String> singleton = Collections.singleton("a");
              final List<String> streamed = Stream.of("a").toList();
              final Set<String> collected = Stream.of("a").collect(Collectors.toUnmodifiableSet());
              final List<String> guavaAssignedToList = ImmutableList.of("a");
              final List<T> ts;

              Test(Set<Integer> ys, List<T> ts) {
                this.ys = ys == null ? Set.of() : Set.copyOf(ys);
                this.ts = List.copyOf(ts);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void jdkImmutableCollectionFields_record() {
    compilationHelper
        .setArgs("-XepOpt:Immutable:AllowJdkImmutableCollections=true")
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import java.util.List;

            class Test {
              @Immutable
              record Bad(
                  // BUG: Diagnostic contains: 'List' is mutable
                  List<String> xs) {}

              @Immutable
              record Good(List<String> xs) {
                Good(List<String> xs) {
                  this.xs = List.copyOf(xs);
                }
              }

              @Immutable
              record GoodCompact(List<String> xs) {
                GoodCompact {
                  xs = xs == null ? List.of() : List.copyOf(xs);
                }

                GoodCompact() {
                  this(List.of());
                }
              }

              @Immutable
              record BadCompactConditional(
                  // BUG: Diagnostic contains: 'List' is mutable
                  List<String> xs,
                  boolean cond) {
                BadCompactConditional {
                  if (cond) {
                    xs = List.copyOf(xs);
                  }
                }
              }

              @Immutable
              record BadCompactReassigned(
                  // BUG: Diagnostic contains: 'List' is mutable
                  List<String> xs,
                  boolean cond) {
                BadCompactReassigned {
                  xs = List.copyOf(xs);
                  if (cond) {
                    xs = new java.util.ArrayList<>();
                  }
                }
              }
            }
            """)
        .doTest();
  }

  @Test
  public void jdkImmutableCollectionFields_disabledByFlag() {
    compilationHelper
        .setArgs("-XepOpt:Immutable:AllowJdkImmutableCollections=false")
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import java.util.List;

            @Immutable
            final class Test {
              // BUG: Diagnostic contains: 'List' is mutable
              final List<String> xs = List.of("a");
            }
            """)
        .doTest();
  }

  @Test
  public void jdkImmutableCollectionFields_negativeCases() {
    compilationHelper
        .setArgs("-XepOpt:Immutable:AllowJdkImmutableCollections=true")
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import com.google.errorprone.annotations.concurrent.LazyInit;
            import java.util.Arrays;
            import java.util.Collections;
            import java.util.List;

            @Immutable
            final class Test {
              // BUG: Diagnostic contains: 'List' was instantiated with mutable type for 'E',
              // the declaration of type 'java.lang.StringBuilder' is not annotated with
              // @com.google.errorprone.annotations.Immutable
              final List<StringBuilder> mutableElem = List.of(new StringBuilder());

              // BUG: Diagnostic contains: 'List' required instantiation of 'E' with type
              // parameters, but was raw
              final List raw = List.of("a");

              // BUG: Diagnostic contains: 'List' is mutable
              final List<String> unmodifiableView;

              // BUG: Diagnostic contains: 'List' is mutable
              final List<String> asList = Arrays.asList("a", "b");

              // BUG: Diagnostic contains: 'List' is mutable
              final List<String> mixedConstructors;

              // BUG: Diagnostic contains: 'List' is mutable
              @LazyInit List<String> lazy = List.of("a");

              Test(List<String> xs) {
                this.unmodifiableView = Collections.unmodifiableList(xs);
                this.mixedConstructors = List.copyOf(xs);
              }

              Test(List<String> xs, int unused) {
                this.unmodifiableView = List.of();
                (this.mixedConstructors) = xs;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void jdkImmutableCollectionFields_capturedByImmutableLambda() {
    compilationHelper
        .setArgs("-XepOpt:Immutable:AllowJdkImmutableCollections=true")
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import java.util.List;

            class Test {
              @Immutable
              interface ImmutableSupplier<T> {
                T get();
              }

              final List<String> direct = List.of("a", "b");
              final List<String> copied;

              Test(List<String> xs) {
                this.copied = List.copyOf(xs);
              }

              ImmutableSupplier<Integer> size() {
                return () -> direct.size() + copied.size();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void jdkImmutableCollectionFields_inheritedFromSuperclass() {
    compilationHelper
        .setArgs("-XepOpt:Immutable:AllowJdkImmutableCollections=true")
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import java.util.List;

            class Test {
              static class Base {
                final List<String> xs = List.of("a");
              }

              @Immutable
              static final class Sub extends Base {}
            }
            """)
        .doTest();
  }

  @Test
  public void jdkImmutableCollectionFields_customStreamSubtypeRejected() {
    compilationHelper
        .setArgs("-XepOpt:Immutable:AllowJdkImmutableCollections=true")
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;
            import java.util.List;
            import java.util.stream.Collectors;
            import java.util.stream.Stream;

            class Test {
              interface CustomStream<T> extends Stream<T> {}

              @Immutable
              static final class Holder {
                // BUG: Diagnostic contains: 'List' is mutable
                final List<String> fromToList;
                // BUG: Diagnostic contains: 'List' is mutable
                final List<String> fromCollect;

                Holder(CustomStream<String> stream) {
                  this.fromToList = stream.toList();
                  this.fromCollect = stream.collect(Collectors.toUnmodifiableList());
                }
              }
            }
            """)
        .doTest();
  }
}

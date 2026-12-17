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

import com.google.errorprone.CompilationTestHelper;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

/// [ImmutableEnumChecker]Test
@RunWith(JUnit4.class)
public class ImmutableEnumCheckerTest {

  private final CompilationTestHelper compilationHelper =
      CompilationTestHelper.newInstance(ImmutableEnumChecker.class, getClass());

  @Test
  public void nonFinalField() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            enum Enum {
              ONE(1),
              TWO(2);
              // BUG: Diagnostic contains: final int x;'
              int x;

              private Enum(int x) {
                this.x = x;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void immutableEnum() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableSet;

            enum Enum {
              ONE(1),
              TWO(2);
              final ImmutableSet<Integer> xs;

              private Enum(Integer... xs) {
                this.xs = ImmutableSet.copyOf(xs);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void finalMutableField() {
    compilationHelper
        .addSourceLines(
            "Test.java",
"""
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

enum Enum {
  ONE(1),
  TWO(2);
  // BUG: Diagnostic contains:  enums should be immutable: 'Enum' has field 'xs' of type
  // 'java.util.Set<java.lang.Integer>', 'Set' is mutable
  final Set<Integer> xs;

  private Enum(Integer... xs) {
    this.xs = new HashSet<>(Arrays.asList(xs));
  }
}
""")
        .doTest();
  }

  @Test
  public void annotatedEnum() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            // BUG: Diagnostic contains: enums are immutable by default
            @Immutable
            enum Enum {
              ONE,
              TWO
            }
            """)
        .doTest();
  }

  @Test
  public void annotatedEnumThatImplementsImmutableInterface() {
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
            enum Enum implements MyInterface {
              ONE,
              TWO
            }
            """)
        .doTest();
  }

  @Test
  public void annotatedEnumThatImplementsImmutableInterfaceWithOverrides() {
    compilationHelper
        .addSourceLines(
            "MyInterface.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            interface MyInterface {
              void bar();
            }
            """)
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.Immutable;

            @Immutable
            enum Enum implements MyInterface {
              ONE {
                public void bar() {}
              },
              TWO {
                public void bar() {}
              }
            }
            """)
        .doTest();
  }

  @Test
  public void mutableFieldType() {
    compilationHelper
        .addSourceLines(
            "Foo.java",
            """
            class Foo {}
            """)
        .addSourceLines(
            "Test.java",
            """
            enum Enum {
              ONE(new Foo()),
              TWO(new Foo());
              // BUG: Diagnostic contains: the declaration of type 'Foo' is not annotated with
              // @com.google.errorprone.annotations.Immutable
              final Foo f;

              private Enum(Foo f) {
                this.f = f;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void suppressOnEnumField() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            enum Test {
              ONE;

              @SuppressWarnings("Immutable")
              final int[] xs = {1};
            }
            """)
        .doTest();
  }

  @Test
  public void enumInstanceSuperMutable() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            enum Test {
              ONE {
                int incr() {
                  return x++;
                }
              };

              abstract int incr();

              // BUG: Diagnostic contains: non-final
              int x;
            }
            """)
        .doTest();
  }

  @Test
  public void enumInstanceMutable() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            enum Test {
              ONE {
                // BUG: Diagnostic contains: non-final
                int x;

                int incr() {
                  return x++;
                }
              };

              abstract int incr();
            }
            """)
        .doTest();
  }

  @Test
  public void jucImmutable() {
    compilationHelper
        .addSourceLines(
            "Lib.java",
            """
            import javax.annotation.concurrent.Immutable;

            @Immutable
            class Lib {}
            """)
        .addSourceLines(
            "Test.java",
"""
enum Test {
  ONE;
  // BUG: Diagnostic contains: not annotated with @com.google.errorprone.annotations.Immutable
  final Lib l = new Lib();
}
""")
        .doTest();
  }

  @Test
  public void gsonTypeToken() {
    compilationHelper
        .addSourceLines(
            "TypeToken.java",
            """
            package com.google.gson.reflect;

            public class TypeToken<T> {}
            """)
        .addSourceLines(
            "Test.java",
            """
            import com.google.gson.reflect.TypeToken;

            enum Test {
              STRING(new TypeToken<String>() {});

              final TypeToken<?> typeToken;

              Test(TypeToken<?> typeToken) {
                this.typeToken = typeToken;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void guavaTypeToken() {
    compilationHelper
        .addSourceLines(
            "TypeToken.java",
            """
            package com.google.common.reflect;

            public abstract class TypeToken<T> {}
            """)
        .addSourceLines(
            "Test.java",
            """
            import com.google.common.reflect.TypeToken;

            enum Test {
              STRING(new TypeToken<String>() {});

              final TypeToken<?> typeToken;

              Test(TypeToken<?> typeToken) {
                this.typeToken = typeToken;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void jdkImmutableCollectionInitializers() {
    compilationHelper
        .setArgs("-XepOpt:Immutable:AllowJdkImmutableCollections=true")
        .addSourceLines(
            "Test.java",
            """
            import java.util.List;
            import java.util.Map;
            import java.util.Set;

            enum Test {
              ONE;

              final List<String> listOf = List.of("a", "b");
              final Set<Integer> setOf = Set.of(1, 2);
              final Map<String, Integer> mapOf = Map.of("a", 1);
            }
            """)
        .doTest();
  }

  @Test
  public void jdkImmutableCollectionConstructorDefensiveCopy() {
    compilationHelper
        .setArgs("-XepOpt:Immutable:AllowJdkImmutableCollections=true")
        .addSourceLines(
            "Test.java",
            """
            import java.util.List;
            import java.util.Map;
            import java.util.Set;

            enum Test {
              ONE(List.of("a"), Set.of(1), Map.of("k", "v")),
              TWO(null, Set.of(), Map.of());

              final List<String> xs;
              final Set<Integer> ys;
              final Map<String, String> zs;

              Test(List<String> xs, Set<Integer> ys, Map<String, String> zs) {
                this.xs = xs == null ? List.of() : List.copyOf(xs);
                this.ys = Set.copyOf(ys);
                this.zs = Map.copyOf(zs);
              }
            }
            """)
        .doTest();
  }
}

/*
 * Copyright 2022 Google Inc. All Rights Reserved.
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

package com.google.errorprone.bugpatterns;

import static com.google.common.truth.TruthJUnit.assume;

import com.google.errorprone.BugCheckerRefactoringTestHelper;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

/// Tests for [Varifier].
@RunWith(JUnit4.class)
public final class VarifierTest {
  private final BugCheckerRefactoringTestHelper refactoringHelper =
      BugCheckerRefactoringTestHelper.newInstance(Varifier.class, getClass());

  @Test
  public void cast() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void t(Object o) {
                Test t = (Test) o;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public void t(Object o) {
                var t = (Test) o;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void castPrimitive() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void t(double d) {
                int sign = (int) Math.signum(d);
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void constructor() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void t() {
                Test t = new Test();
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public void t() {
                var t = new Test();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void constructor_usingDiamond() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.ArrayList;

            class Test {
              public void t() {
                ArrayList<Integer> xs = new ArrayList<>();
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void constructor_usingExplicitType() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.ArrayList;

            class Test {
              public void t() {
                ArrayList<Integer> xs = new ArrayList<Integer>();
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.util.ArrayList;

            class Test {
              public void t() {
                var xs = new ArrayList<Integer>();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void alreadyVar() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void t() {
                var t = new Test();
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void fromInstanceMethod() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            abstract class Test {
              public void t() {
                Test t = t2();
              }

              public abstract Test t2();
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void builder() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import com.google.protobuf.Duration;

            abstract class Test {
              public void t() {
                Duration duration = Duration.newBuilder().setSeconds(4).build();
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import com.google.protobuf.Duration;

            abstract class Test {
              public void t() {
                var duration = Duration.newBuilder().setSeconds(4).build();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void builderChainGeneric() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableList;

            class Test {
              static class Foo {}

              public void t() {
                ImmutableList<Foo> foos = ImmutableList.<Foo>builder().add(new Foo()).build();
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableList;

            class Test {
              static class Foo {}

              public void t() {
                var foos = ImmutableList.<Foo>builder().add(new Foo()).build();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void builderChain_typeMismatch() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              static class Foo {
                static Builder newBuilder() {
                  return new Builder();
                }

                static class Builder {
                  Builder setX(int x) {
                    return this;
                  }

                  Bar build() {
                    return new Bar();
                  }
                }
              }

              static class Bar {}

              public void t() {
                Bar bar = Foo.newBuilder().setX(1).build();
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void fromFactoryMethod() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.time.Instant;

            class Test {
              public void t() {
                Instant now = Instant.ofEpochMilli(1);
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.time.Instant;

            class Test {
              public void t() {
                var now = Instant.ofEpochMilli(1);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void varUnused() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void trim(String string) {
                String unused = string.trim();
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public void trim(String string) {
                var unused = string.trim();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void varUnusedPrimitive() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void length(String string) {
                int unused = string.length();
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void assertThrows() {
    refactoringHelper
        .addInputLines(
            "Test.java",
"""
import static org.junit.Assert.assertThrows;

class Test {
  public void testFoo() {
    Object nil = null;
    NullPointerException thrown = assertThrows(NullPointerException.class, () -> nil.toString());
  }
}
""")
        .addOutputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            class Test {
              public void testFoo() {
                Object nil = null;
                var thrown = assertThrows(NullPointerException.class, () -> nil.toString());
              }
            }
            """)
        .doTest();
  }

  @Test
  public void mockito() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import static org.mockito.Mockito.mock;

            class Test {
              public void testFoo() {
                NullPointerException npe = mock(NullPointerException.class);
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void constructorReceiver_positive() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              class Builder {
                Builder setX(int x) {
                  return this;
                }

                Test build() {
                  return new Test();
                }
              }

              void test() {
                Test test = new Test.Builder().setX(1).build();
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              class Builder {
                Builder setX(int x) {
                  return this;
                }

                Test build() {
                  return new Test();
                }
              }

              void test() {
                var test = new Test.Builder().setX(1).build();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void constructorReceiver_negative() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              class Builder {
                Builder setX(int x) {
                  return this;
                }

                String build() {
                  return "";
                }
              }

              void test() {
                String test = new Test.Builder().setX(1).build();
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void varUnnamed() {
    assume().that(Runtime.version().feature()).isAtLeast(22);
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void trim(String string) {
                String _ = string.trim();
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public void trim(String string) {
                var _ = string.trim();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void varUnnamedPrimitive() {
    assume().that(Runtime.version().feature()).isAtLeast(22);
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void length(String string) {
                int _ = string.length();
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void typeUseAnnotationOnArray() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.lang.annotation.ElementType;
            import java.lang.annotation.Target;

            class Test<V> {
              @Target(ElementType.TYPE_USE)
              @interface Nullable {}

              @SuppressWarnings("unchecked")
              public void t() {
                @Nullable V[] oldValue = (V[]) new Object[1];
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void typeUseAnnotationOnTypeArgument() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.lang.annotation.ElementType;
            import java.lang.annotation.Target;
            import java.util.List;

            class Test {
              @Target(ElementType.TYPE_USE)
              @interface Nullable {}

              public void t() {
                List<@Nullable String> xs = List.of("a");
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void typeUseAnnotationOnArrayDimension() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.lang.annotation.ElementType;
            import java.lang.annotation.Target;

            class Test {
              @Target(ElementType.TYPE_USE)
              @interface Nullable {}

              public void t(Object o) {
                String @Nullable [] xs = (String[]) o;
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void declarationAnnotationAllowed() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.List;

            class Test {
              public void t(Object o) {
                @SuppressWarnings("unchecked")
                List<String> xs = (List<String>) o;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.util.List;

            class Test {
              public void t(Object o) {
                @SuppressWarnings("unchecked")
                var xs = (List<String>) o;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void factoryMethodWithLambda() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.List;
            import java.util.function.UnaryOperator;

            class Test {
              public void t() {
                List<UnaryOperator<String>> extractors = List.of(s -> s.trim(), String::toLowerCase);
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void factoryMethodWithLambdaAndTypeWitness() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.List;
            import java.util.function.UnaryOperator;

            class Test {
              public void t() {
                List<UnaryOperator<String>> extractors =
                    List.<UnaryOperator<String>>of(s -> s.trim(), String::toLowerCase);
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.util.List;
            import java.util.function.UnaryOperator;

            class Test {
              public void t() {
                var extractors = List.<UnaryOperator<String>>of(s -> s.trim(), String::toLowerCase);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void builderWithLambda() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.function.Function;

            class Test {
              static class Cache<K, V> {
                static Builder<Object, Object> newBuilder() {
                  return new Builder<>();
                }

                static class Builder<K, V> {
                  <K1 extends K, V1 extends V> Cache<K1, V1> build(Function<K1, V1> loader) {
                    return new Cache<>();
                  }
                }
              }

              public void t() {
                Cache<Integer, Integer> cache = Cache.newBuilder().build(k -> -k);
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void unusedWithLambda() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void t() {
                Runnable unused = () -> {};
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }
}

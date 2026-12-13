/*
 * Copyright 2025 The Error Prone Authors.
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

import com.google.errorprone.BugCheckerRefactoringTestHelper;
import com.google.errorprone.CompilationTestHelper;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

@RunWith(JUnit4.class)
public final class ExplicitArrayForVarargsTest {
  private final CompilationTestHelper helper =
      CompilationTestHelper.newInstance(ExplicitArrayForVarargs.class, getClass());
  private final BugCheckerRefactoringTestHelper refactoringHelper =
      BugCheckerRefactoringTestHelper.newInstance(ExplicitArrayForVarargs.class, getClass());

  @Test
  public void positive() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              void test() {
                // BUG: Diagnostic contains: String.format("foo %s", "foo")
                String a = String.format("foo %s", new Object[] {"foo"});
                // BUG: Diagnostic contains: String.format("foo %s")
                String b = String.format("foo %s", new Object[] {});
              }
            }
            """)
        .doTest();
  }

  @Test
  public void multidimensionalArray() {
    helper
        .addSourceLines(
            "Test.java",
            """
            import java.util.Arrays;
            import java.util.List;

            class Test {
              List<Object[]> test() {
                return Arrays.asList(new Object[][] {{1, 2}, {3, 4}});
              }
            }
            """)
        .doTest();
  }

  @Test
  public void notFinalArgument() {
    helper
        .addSourceLines(
            "Test.java",
            """
            import java.util.Arrays;
            import java.util.List;

            class Test {
              List<Object[]> test() {
                return Arrays.asList(new Object[] {1, 2}, new Object[] {3, 4});
              }
            }
            """)
        .doTest();
  }

  @Test
  public void emptyInitializers() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.Arrays;
            import java.util.List;

            class Test {
              List<Object> empty() {
                return Arrays.asList(new Object[0]);
              }

              String multiArg() {
                return String.format("foo", new Object[0]);
              }

              void primitiveVarargs(int... xs) {}

              void callPrimitive() {
                primitiveVarargs(new int[0]);
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.util.Arrays;
            import java.util.List;

            class Test {
              List<Object> empty() {
                return Arrays.asList();
              }

              String multiArg() {
                return String.format("foo");
              }

              void primitiveVarargs(int... xs) {}

              void callPrimitive() {
                primitiveVarargs();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void nonZeroSizedArray_unchanged() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.Arrays;
            import java.util.List;

            class Test {
              List<Object> one() {
                return Arrays.asList(new Object[1]);
              }

              List<Object> two() {
                return Arrays.asList(new Object[2]);
              }

              List<Object> large() {
                return Arrays.asList(new Object[100]);
              }

              List<Object> negative() {
                return Arrays.asList(new Object[-1]);
              }

              void primitiveVarargs(int... xs) {}

              void callPrimitive() {
                primitiveVarargs(new int[2]);
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void primitiveArrayForObjectVarargs_unchanged() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.Arrays;
            import java.util.List;

            class Test {
              List<int[]> emptySized() {
                return Arrays.asList(new int[0]);
              }

              List<int[]> emptyInitializer() {
                return Arrays.asList(new int[] {});
              }

              List<int[]> nonEmptyInitializer() {
                return Arrays.asList(new int[] {1, 2});
              }

              String format() {
                return String.format("%s", new int[0]);
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void arrayAsSingleVarargsElement_unchanged() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.io.Serializable;
            import java.util.Arrays;
            import java.util.List;

            class Test {
              Test(String[]... xs) {}

              void arrayVarargs(String[]... xs) {}

              void serializableVarargs(Serializable... xs) {}

              static class Box<T> {
                void add(T... xs) {}
              }

              void test(Box<String[]> box) {
                arrayVarargs(new String[0]);
                arrayVarargs(new String[] {"a", "b"});
                new Test(new String[0]);
                new Test(new String[] {"a", "b"});
                box.add(new String[0]);
                List<String[]> a = Arrays.<String[]>asList(new String[0]);
                List<String[]> b = Arrays.<String[]>asList(new String[] {"a"});
                serializableVarargs(new Object[0]);
                serializableVarargs(new Object[] {"a", "b"});
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void singleElementWouldBecomeVarargsArray_unchanged() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.Arrays;
            import java.util.List;

            class Test {
              void test(String[] arr, List<? extends String[]> wildcardList) {
                List<String> a = Arrays.asList(new String[] {null});
                List<Object> b = Arrays.asList(new Object[] {(String[]) null});
                String c = String.format("%s", new Object[] {null});
                String d = String.format("%s", new Object[] {arr});
                String e = String.format("%s", new Object[] {new String[] {"a"}});
                List<Object> f = Arrays.asList(new Object[] {arr});
                List<Object> g = Arrays.asList(new Object[] {new int[] {1, 2}});
                String h = String.format("%s", new Object[] {wildcardList.get(0)});
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void singleElementCastToObject_unwrapped() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.Arrays;
            import java.util.List;

            class Test {
              void test(String[] arr) {
                List<Object> a = Arrays.asList(new Object[] {(Object) null});
                String b = String.format("%s", new Object[] {(Object) arr});
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.util.Arrays;
            import java.util.List;

            class Test {
              void test(String[] arr) {
                List<Object> a = Arrays.asList((Object) null);
                String b = String.format("%s", (Object) arr);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void singleUnconstrainedGenericCall_unchanged() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.Arrays;
            import java.util.List;

            class Test {
              static <T> T get() {
                return null;
              }

              void test(boolean cond, int x) {
                String a = String.format("%s", new Object[] {get()});
                List<String> b = Arrays.asList(new String[] {get()});
                String c = String.format("%s", new Object[] {(get())});
                String d = String.format("%s", new Object[] {cond ? get() : null});
                String e =
                    String.format(
                        "%s",
                        new Object[] {
                          switch (x) {
                            case 0 -> get();
                            default -> null;
                          }
                        });
                String f =
                    String.format(
                        "%s",
                        new Object[] {
                          switch (x) {
                            case 0 -> {
                              yield get();
                            }
                            default -> null;
                          }
                        });
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void singleExplicitTypeArgGenericCall_unwrapped() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.Arrays;
            import java.util.List;

            class Test {
              static <T> T get() {
                return null;
              }

              void test() {
                String a = String.format("%s", new Object[] {Test.<Object>get()});
                List<String> b = Arrays.asList(new String[] {Test.<String>get()});
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.util.Arrays;
            import java.util.List;

            class Test {
              static <T> T get() {
                return null;
              }

              void test() {
                String a = String.format("%s", Test.<Object>get());
                List<String> b = Arrays.asList(Test.<String>get());
              }
            }
            """)
        .doTest();
  }

  @Test
  public void primitiveNarrowingInInitializer_unchanged() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              void takeBytes(byte... xs) {}

              void takeShorts(short... xs) {}

              void takeChars(char... xs) {}

              void takeBoxedBytes(Byte... xs) {}

              void takeBoxedShorts(Short... xs) {}

              void takeBoxedChars(Character... xs) {}

              void takeObjects(Object... xs) {}

              void test() {
                takeBytes(new byte[] {1, 2});
                takeShorts(new short[] {1, 2});
                takeShorts(new short[] {'a'});
                takeChars(new char[] {65});
                takeBoxedBytes(new Byte[] {1, 2});
                takeBoxedShorts(new Short[] {1, 2});
                takeBoxedChars(new Character[] {65});
                takeObjects(new Byte[] {1, 2});
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void primitiveNonNarrowingInInitializer_unwrapped() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              void takeBytes(byte... xs) {}

              void takeShorts(short... xs) {}

              void test(byte b, Byte boxed) {
                takeBytes(new byte[] {b, boxed});
                takeShorts(new short[] {b});
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              void takeBytes(byte... xs) {}

              void takeShorts(short... xs) {}

              void test(byte b, Byte boxed) {
                takeBytes(b, boxed);
                takeShorts(b);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void lambdaOrMethodRefWithDifferentVarargsType_unchanged() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.Arrays;
            import java.util.List;

            class Test {
              void takeObjects(Object... xs) {}

              void run() {}

              void test(boolean cond, int x) {
                takeObjects(new Runnable[] {() -> {}});
                takeObjects(new Runnable[] {(() -> {})});
                takeObjects(new Runnable[] {this::run});
                takeObjects(new Runnable[] {cond ? () -> {} : this::run});
                takeObjects(
                    new Runnable[] {
                      switch (x) {
                        case 0 -> () -> {};
                        default -> this::run;
                      }
                    });
                takeObjects(
                    new Runnable[] {
                      switch (x) {
                        case 0 -> {
                          yield () -> {};
                        }
                        default -> this::run;
                      }
                    });
                List<Runnable> xs = Arrays.asList(new Runnable[] {() -> {}});
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void lambdaOrMethodRefWithMatchingVarargsType_unwrapped() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              void takeRunnables(Runnable... rs) {}

              void run() {}

              void test() {
                takeRunnables(new Runnable[] {() -> {}, this::run});
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              void takeRunnables(Runnable... rs) {}

              void run() {}

              void test() {
                takeRunnables(() -> {}, this::run);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void refactoringWouldCauseRecursion() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              Test() {
                this(new String[0]);
              }

              protected Test(String... xs) {}
            }
            """)
        .doTest();
  }
}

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

package com.google.errorprone.bugpatterns;

import com.google.errorprone.BugCheckerRefactoringTestHelper;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

/// [AssertThrowsBlockToExpression]Test
@RunWith(JUnit4.class)
public class AssertThrowsBlockToExpressionTest {

  private final BugCheckerRefactoringTestHelper compilationHelper =
      BugCheckerRefactoringTestHelper.newInstance(AssertThrowsBlockToExpression.class, getClass());

  @Test
  public void refactoring() {
    compilationHelper
        .addInputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            class Test {
              void f() {
                assertThrows(
                    IllegalStateException.class,
                    () -> {
                      System.err.println();
                    });
                assertThrows(IllegalStateException.class, () -> System.err.println());
                assertThrows(
                    IllegalStateException.class,
                    () -> {
                      int x = 1;
                      System.err.println(x);
                    });
                assertThrows(
                    IllegalStateException.class,
                    () -> {
                      if (true) {}
                    });
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            class Test {
              void f() {
                assertThrows(IllegalStateException.class, () -> System.err.println());
                assertThrows(IllegalStateException.class, () -> System.err.println());
                assertThrows(
                    IllegalStateException.class,
                    () -> {
                      int x = 1;
                      System.err.println(x);
                    });
                assertThrows(
                    IllegalStateException.class,
                    () -> {
                      if (true) {}
                    });
              }
            }
            """)
        .allowFormattingErrors()
        .doTest();
  }

  @Test
  public void comments() {
    compilationHelper
        .addInputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            class Test {
              void f() {
                assertThrows(
                    IllegalStateException.class,
                    () -> {
                      // comment1
                      System.err.println();
                      // comment2
                    });
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            class Test {
              void f() {
                assertThrows(
                    IllegalStateException.class,
                    () ->
                        // comment1
                        System.err.println()
                    // comment2
                    );
              }
            }
            """)
        .allowFormattingErrors()
        .doTest();
  }

  @Test
  public void variableDeclaration() {
    compilationHelper
        .addInputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            class Test {
              int getAge() {
                return 42;
              }

              void f() {
                assertThrows(
                    IllegalArgumentException.class,
                    () -> {
                      var unused = getAge();
                    });
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            class Test {
              int getAge() {
                return 42;
              }

              void f() {
                assertThrows(IllegalArgumentException.class, () -> getAge());
              }
            }
            """)
        .doTest();
  }

  @Test
  public void nonStatementExpressionVariableInitializer() {
    compilationHelper
        .addInputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            class Test {
              int getAge() {
                return 42;
              }

              void f(int x, boolean flag) {
                assertThrows(
                    IllegalArgumentException.class,
                    () -> {
                      var unused =
                          switch (x) {
                            case 1 -> getAge();
                            default -> 0;
                          };
                    });
                assertThrows(
                    IllegalArgumentException.class,
                    () -> {
                      var unused = flag ? getAge() : 0;
                    });
                assertThrows(
                    IllegalArgumentException.class,
                    () -> {
                      var unused = (getAge());
                    });
                assertThrows(
                    IllegalArgumentException.class,
                    () -> {
                      var unused = getAge() + 1;
                    });
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void junit5() {
    compilationHelper
        .addInputLines(
            "org/junit/jupiter/api/function/Executable.java",
            """
            package org.junit.jupiter.api.function;

            @FunctionalInterface
            public interface Executable {
              void execute() throws Throwable;
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "org/junit/jupiter/api/Assertions.java",
            """
            package org.junit.jupiter.api;

            import java.util.function.Supplier;
            import org.junit.jupiter.api.function.Executable;

            public class Assertions {
              public static <T extends Throwable> T assertThrows(Class<T> expectedType, Executable executable) {
                return null;
              }

              public static <T extends Throwable> T assertThrows(
                  Class<T> expectedType, Executable executable, String message) {
                return null;
              }

              public static <T extends Throwable> T assertThrows(
                  Class<T> expectedType, Executable executable, Supplier<String> messageSupplier) {
                return null;
              }

              public static <T extends Throwable> T assertThrowsExactly(
                  Class<T> expectedType, Executable executable) {
                return null;
              }

              public static <T extends Throwable> T assertThrowsExactly(
                  Class<T> expectedType, Executable executable, String message) {
                return null;
              }

              public static <T extends Throwable> T assertThrowsExactly(
                  Class<T> expectedType, Executable executable, Supplier<String> messageSupplier) {
                return null;
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Test.java",
            """
            import static org.junit.jupiter.api.Assertions.assertThrows;
            import static org.junit.jupiter.api.Assertions.assertThrowsExactly;

            class Test {
              int getAge() {
                return 42;
              }

              void f() {
                assertThrows(
                    IllegalStateException.class,
                    () -> {
                      System.err.println();
                    });
                assertThrows(
                    IllegalStateException.class,
                    () -> {
                      System.err.println();
                    },
                    "message");
                assertThrows(
                    IllegalStateException.class,
                    () -> {
                      System.err.println();
                    },
                    () -> {
                      return "message";
                    });
                assertThrows(
                    IllegalStateException.class,
                    () -> System.err.println(),
                    () -> {
                      System.err.println();
                      return "message";
                    });
                assertThrowsExactly(
                    IllegalStateException.class,
                    () -> {
                      System.err.println();
                    });
                assertThrowsExactly(
                    IllegalArgumentException.class,
                    () -> {
                      var unused = getAge();
                    },
                    () -> "message");
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import static org.junit.jupiter.api.Assertions.assertThrows;
            import static org.junit.jupiter.api.Assertions.assertThrowsExactly;

            class Test {
              int getAge() {
                return 42;
              }

              void f() {
                assertThrows(IllegalStateException.class, () -> System.err.println());
                assertThrows(IllegalStateException.class, () -> System.err.println(), "message");
                assertThrows(
                    IllegalStateException.class,
                    () -> System.err.println(),
                    () -> {
                      return "message";
                    });
                assertThrows(
                    IllegalStateException.class,
                    () -> System.err.println(),
                    () -> {
                      System.err.println();
                      return "message";
                    });
                assertThrowsExactly(IllegalStateException.class, () -> System.err.println());
                assertThrowsExactly(IllegalArgumentException.class, () -> getAge(), () -> "message");
              }
            }
            """)
        .doTest();
  }
}

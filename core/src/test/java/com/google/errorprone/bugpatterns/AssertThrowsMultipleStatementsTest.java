/*
 * Copyright 2018 The Error Prone Authors.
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

/// [AssertThrowsMultipleStatements]Test
@RunWith(JUnit4.class)
public class AssertThrowsMultipleStatementsTest {

  private final BugCheckerRefactoringTestHelper refactoringHelper =
      BugCheckerRefactoringTestHelper.newInstance(AssertThrowsMultipleStatements.class, getClass());

  private final CompilationTestHelper compilationHelper =
      CompilationTestHelper.newInstance(AssertThrowsMultipleStatements.class, getClass());

  @Test
  public void ignoreInThrowingRunnables() {
    refactoringHelper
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
                IllegalStateException e =
                    assertThrows(
                        IllegalStateException.class,
                        () -> {
                          System.err.println(1);
                          System.err.println(2);
                        });
                assertThrows(
                    IllegalStateException.class,
                    () -> {
                      int x = 2;
                      int y = x;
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
                    () -> {
                      System.err.println();
                    });
                System.err.println(1);
                IllegalStateException e =
                    assertThrows(IllegalStateException.class, () -> System.err.println(2));
                int x = 2;
                assertThrows(
                    IllegalStateException.class,
                    () -> {
                      int y = x;
                    });
              }
            }
            """)
        .doTest();
  }

  @Test
  public void complexSingleStatementLambdas() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            class Test {
              void f() {
                assertThrows(IllegalStateException.class, () -> {});
                assertThrows(
                    IllegalStateException.class,
                    () -> {
                      System.err.println();
                    });
                assertThrows(
                    IllegalStateException.class,
                    () -> {
                      int x = 1;
                    });
                assertThrows(
                    IllegalStateException.class,
                    () -> {
                      // BUG: Diagnostic contains:
                      if (true) {
                        System.err.println();
                      }
                    });
                assertThrows(
                    IllegalStateException.class,
                    () -> {
                      // BUG: Diagnostic contains:
                      try {
                        System.err.println();
                      } catch (Exception e) {
                      }
                    });
                assertThrows(
                    IllegalStateException.class,
                    () -> {
                      // BUG: Diagnostic contains:
                      {
                        System.err.println();
                      }
                    });
                assertThrows(
                    IllegalStateException.class,
                    () -> {
                      // BUG: Diagnostic contains:
                      return;
                    });
              }
            }
            """)
        .doTest();
  }

  private static final String JUNIT5_EXECUTABLE_STUB =
      """
      package org.junit.jupiter.api.function;

      @FunctionalInterface
      public interface Executable {
        void execute() throws Throwable;
      }
      """;

  private static final String JUNIT5_ASSERTIONS_STUB =
      """
      package org.junit.jupiter.api;

      import java.util.function.Supplier;
      import org.junit.jupiter.api.function.Executable;

      public class Assertions {
        public static <T extends Throwable> T assertThrows(
            Class<T> expectedType, Executable executable) {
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
      """;

  @Test
  public void junit5Assertions() {
    refactoringHelper
        .addInputLines("org/junit/jupiter/api/function/Executable.java", JUNIT5_EXECUTABLE_STUB)
        .expectUnchanged()
        .addInputLines("org/junit/jupiter/api/Assertions.java", JUNIT5_ASSERTIONS_STUB)
        .expectUnchanged()
        .addInputLines(
            "Test.java",
            """
            import static org.junit.jupiter.api.Assertions.assertThrows;
            import static org.junit.jupiter.api.Assertions.assertThrowsExactly;

            class Test {
              void f() {
                assertThrows(
                    IllegalStateException.class,
                    () -> {
                      System.err.println();
                    });
                assertThrows(
                    IllegalStateException.class,
                    () -> System.err.println(),
                    () -> {
                      int x = 1;
                      return "msg " + x;
                    });
                IllegalStateException e =
                    assertThrows(
                        IllegalStateException.class,
                        () -> {
                          System.err.println(1);
                          System.err.println(2);
                        });
                assertThrows(
                    IllegalStateException.class,
                    () -> {
                      System.err.println(1);
                      System.err.println(2);
                    },
                    "message");
                assertThrows(
                    IllegalStateException.class,
                    () -> {
                      System.err.println(1);
                      System.err.println(2);
                    },
                    () -> {
                      return "message";
                    });
                assertThrowsExactly(
                    IllegalStateException.class,
                    () -> {
                      int x = 2;
                      int y = x;
                    });
                assertThrowsExactly(
                    IllegalStateException.class,
                    () -> {
                      System.err.println(1);
                      System.err.println(2);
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
              void f() {
                assertThrows(
                    IllegalStateException.class,
                    () -> {
                      System.err.println();
                    });
                assertThrows(
                    IllegalStateException.class,
                    () -> System.err.println(),
                    () -> {
                      int x = 1;
                      return "msg " + x;
                    });
                System.err.println(1);
                IllegalStateException e =
                    assertThrows(IllegalStateException.class, () -> System.err.println(2));
                System.err.println(1);
                assertThrows(IllegalStateException.class, () -> System.err.println(2), "message");
                System.err.println(1);
                assertThrows(
                    IllegalStateException.class,
                    () -> System.err.println(2),
                    () -> {
                      return "message";
                    });
                int x = 2;
                assertThrowsExactly(
                    IllegalStateException.class,
                    () -> {
                      int y = x;
                    });
                System.err.println(1);
                assertThrowsExactly(IllegalStateException.class, () -> System.err.println(2), () -> "message");
              }
            }
            """)
        .doTest();
  }

  @Test
  public void junit5ComplexSingleStatementLambdas() {
    compilationHelper
        .addSourceLines("org/junit/jupiter/api/function/Executable.java", JUNIT5_EXECUTABLE_STUB)
        .addSourceLines("org/junit/jupiter/api/Assertions.java", JUNIT5_ASSERTIONS_STUB)
        .addSourceLines(
            "Test.java",
            """
            import static org.junit.jupiter.api.Assertions.assertThrows;
            import static org.junit.jupiter.api.Assertions.assertThrowsExactly;

            class Test {
              void f() {
                assertThrows(
                    IllegalStateException.class,
                    () -> {
                      // BUG: Diagnostic contains:
                      if (true) {
                        System.err.println();
                      }
                    },
                    "message");
                assertThrowsExactly(
                    IllegalStateException.class,
                    () -> {
                      // BUG: Diagnostic contains:
                      try {
                        System.err.println();
                      } catch (Exception e) {
                      }
                    });
              }
            }
            """)
        .doTest();
  }
}

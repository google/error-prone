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

@RunWith(JUnit4.class)
public class AssertThrowsJupiterTest {

  private BugCheckerRefactoringTestHelper helper(Class<? extends BugChecker> checker) {
    return BugCheckerRefactoringTestHelper.newInstance(checker, getClass())
        .addInputLines(
            "org/junit/jupiter/api/function/Executable.java",
            """
            package org.junit.jupiter.api.function;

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
              public static void assertThrows(Class<?> type, Executable executable) {}
              public static void assertThrows(Class<?> type, Executable executable, String message) {}
              public static void assertThrowsExactly(
                  Class<?> type, Executable executable, Supplier<String> message) {}
            }
            """)
        .expectUnchanged();
  }

  @Test
  public void blockToExpression() {
    helper(AssertThrowsBlockToExpression.class)
        .addInputLines(
            "Test.java",
            """
            import static org.junit.jupiter.api.Assertions.assertThrows;

            class Test {
              void f() {
                assertThrows(Exception.class, () -> { run(); });
              }
              void run() {}
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import static org.junit.jupiter.api.Assertions.assertThrows;

            class Test {
              void f() {
                assertThrows(Exception.class, () -> run());
              }
              void run() {}
            }
            """)
        .doTest();
  }

  @Test
  public void multipleStatementsWithMessageSupplier() {
    helper(AssertThrowsMultipleStatements.class)
        .addInputLines(
            "Test.java",
            """
            import static org.junit.jupiter.api.Assertions.assertThrowsExactly;

            class Test {
              void f() {
                assertThrowsExactly(
                    Exception.class, () -> { setup(); run(); }, () -> "message");
                assertThrowsExactly(
                    Exception.class, this::run, () -> { setup(); return "message"; });
              }
              void setup() {}
              void run() {}
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import static org.junit.jupiter.api.Assertions.assertThrowsExactly;

            class Test {
              void f() {
                setup();
                assertThrowsExactly(Exception.class, () -> run(), () -> "message");
                assertThrowsExactly(
                    Exception.class, this::run, () -> { setup(); return "message"; });
              }
              void setup() {}
              void run() {}
            }
            """)
        .doTest();
  }

  @Test
  public void minimizerWithMessage() {
    helper(AssertThrowsMinimizer.class)
        .addInputLines(
            "Test.java",
            """
            import static org.junit.jupiter.api.Assertions.assertThrows;

            class Test {
              void f() {
                assertThrows(IllegalStateException.class, () -> run(new Object()), "message");
              }
              void run(Object value) {}
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import static org.junit.jupiter.api.Assertions.assertThrows;

            class Test {
              void f() {
                Object value = new Object();
                assertThrows(IllegalStateException.class, () -> run(value), "message");
              }
              void run(Object value) {}
            }
            """)
        .doTest();
  }
}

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

package com.google.errorprone.bugpatterns.javadoc;

import static com.google.common.truth.TruthJUnit.assume;

import com.google.errorprone.BugCheckerRefactoringTestHelper;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

/// Unit tests for [InvalidThrows] bug pattern.
@RunWith(JUnit4.class)
public final class InvalidThrowsLinkTest {
  private final BugCheckerRefactoringTestHelper refactoring =
      BugCheckerRefactoringTestHelper.newInstance(InvalidThrowsLink.class, getClass());

  @Test
  public void positive() {
    refactoring
        .addInputLines(
            "Test.java",
            """
            import java.io.IOException;

            interface Test {
              /**
               * @throws {@link IOException} when failed
               * @throws {@code IllegalArgumentException} if a < 0
               */
              void foo(int a, int b) throws IOException;
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.io.IOException;

            interface Test {
              /**
               * @throws IOException when failed
               * @throws IllegalArgumentException if a < 0
               */
              void foo(int a, int b) throws IOException;
            }
            """)
        .doTest();
  }

  @Test
  public void negative() {
    refactoring
        .addInputLines(
            "Test.java",
            """
            import java.io.IOException;

            interface Test {
              /**
               * @throws IOException when failed
               */
              void foo(int a, int b) throws IOException;
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void positive_markdown() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    refactoring
        .addInputLines(
            "Test.java",
            """
            import java.io.IOException;

            interface Test {
              /// @throws {@link IOException} when failed
              /// @throws {@code IllegalArgumentException} if a < 0
              void foo(int a, int b) throws IOException;
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.io.IOException;

            interface Test {
              /// @throws IOException when failed
              /// @throws IllegalArgumentException if a < 0
              void foo(int a, int b) throws IOException;
            }
            """)
        .doTest();
  }

  @Test
  public void negative_markdown() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    refactoring
        .addInputLines(
            "Test.java",
            """
            import java.io.IOException;

            interface Test {
              /// @throws IOException when failed
              void foo(int a, int b) throws IOException;
            }
            """)
        .expectUnchanged()
        .doTest();
  }
}

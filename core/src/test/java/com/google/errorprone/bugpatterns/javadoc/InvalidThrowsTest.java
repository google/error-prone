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
public final class InvalidThrowsTest {
  private final BugCheckerRefactoringTestHelper refactoring =
      BugCheckerRefactoringTestHelper.newInstance(InvalidThrows.class, getClass());

  @Test
  public void positive() {
    refactoring
        .addInputLines(
            "Test.java",
            """
            import java.io.IOException;

            interface Test {
              /**
               * @throws IOException when failed
               */
              void foo(int a, int b);
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.io.IOException;

            interface Test {
              /** */
              void foo(int a, int b);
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
              void bar(int a, int b) throws IOException;

              /**
               * @throws IOException when failed
               */
              void baz(int a, int b) throws Exception;
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void unrecognisedException_noComplaint() {
    refactoring
        .addInputLines(
            "Test.java",
            """
            interface Test {
              /**
               * @throws com.google.UnknownRuntimeException when failed
               */
              void bar(int a, int b);
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void throwsInvalidType() {
    refactoring
        .addInputLines(
            "Test.java",
            """
            interface Test {
              /**
               * @throws bar when failed
               */
              void foo();

              void bar();
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void markdown_trailingLink() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    refactoring
        .addInputLines(
            "Test.java",
            """
            import java.io.IOException;

            interface Test {
              /// Summary.
              ///
              /// @throws IOException when [String]
              void shortcutLink();

              /// Summary.
              ///
              /// @throws IOException when [the string][String]
              void labeledLink();

              /// Summary.
              ///
              /// @throws IOException when [String][]
              void collapsedLink();

              /// Summary.
              ///
              /// @throws IOException when [Test#helper(
              ///   int, int)]
              void wrappedLink();

              /// Summary.
              ///
              /// @throws IOException when [String]
              /// @param a the value
              void followedByAnotherTag(int a);

              void helper(int a, int b);
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.io.IOException;

            interface Test {
              /// Summary.
              void shortcutLink();

              /// Summary.
              void labeledLink();

              /// Summary.
              void collapsedLink();

              /// Summary.
              void wrappedLink();

              /// Summary.
              ///
              /// @param a the value
              void followedByAnotherTag(int a);

              void helper(int a, int b);
            }
            """)
        .doTest();
  }
}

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
import com.google.errorprone.CompilationTestHelper;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

/// Unit tests for [InvalidBlockTag] bug pattern.
@RunWith(JUnit4.class)
public final class InvalidBlockTagTest {
  private final BugCheckerRefactoringTestHelper refactoring =
      BugCheckerRefactoringTestHelper.newInstance(InvalidBlockTag.class, getClass());

  private final CompilationTestHelper helper =
      CompilationTestHelper.newInstance(InvalidBlockTag.class, getClass());

  @Test
  public void typo() {
    // common_typos_disable
    refactoring
        .addInputLines(
            "Test.java",
            """
            interface Test {
              /**
               * @returns anything
               */
              void foo();
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            interface Test {
              /**
               * @return anything
               */
              void foo();
            }
            """)
        .doTest();
    // common_typos_enable
  }

  @Test
  public void veryBadTypo_noSuggestion() {
    refactoring
        .addInputLines(
            "Test.java",
            """
            interface Test {
              /**
               * @returnFnargleBlargle anything
               */
              void foo();
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void otherAcceptedTags() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              /** @hide */
              void test() {}
            }
            """)
        .doTest();
  }

  @Test
  @SuppressWarnings("MisformattedTestData")
  public void inHtml() {
    refactoring
        .addInputLines(
            "Test.java",
            """
            interface Test {
              /**
               * <code>
               *    @Override
               *    boolean equals(Object o);
               *  </code>
               * @See Test
               * <pre>
               *    @Override
               *    boolean equals(Object o);
               *  </pre>
               */
              void bar();
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            interface Test {
              /**
               * <code>
               *    {@literal @}Override
               *    boolean equals(Object o);
               *  </code>
               * @see Test
               * <pre>
               *    {@literal @}Override
               *    boolean equals(Object o);
               *  </pre>
               */
              void bar();
            }
            """)
        .doTest();
  }

  @Test
  public void parameterBlockTag() {
    refactoring
        .addInputLines(
            "Test.java",
            """
            interface Test {
              /**
               * @a blah
               */
              void foo(int a);
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            interface Test {
              /**
               * @param a blah
               */
              void foo(int a);
            }
            """)
        .doTest();
  }

  @Test
  @SuppressWarnings("MisformattedTestData")
  public void parameterBlockTag_finding() {
    helper
        .addSourceLines(
            "Test.java",
            """
            interface Test {
              /**
               * // BUG: Diagnostic contains: {@code a}
               * @a blah
               */
              void foo(int a);
            }
            """)
        .doTest();
  }

  @Test
  public void inheritDoc() {
    refactoring
        .addInputLines(
            "Test.java",
            """
            interface Test {
              /**
               * @inheritDoc
               */
              void frobnicate(String foo);
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            interface Test {
              /** {@inheritDoc} */
              void frobnicate(String foo);
            }
            """)
        .doTest();
  }

  @Test
  public void java8Tags() {
    helper
        .addSourceLines(
            "Test.java",
            """
            /**
             * @apiNote does nothing
             * @implNote not implemented
             */
            class Test {}
            """)
        .doTest();
  }

  @Test
  @SuppressWarnings("MisformattedTestData") // asserting the line the bug is on becomes inconvenient
  public void returnOnClass() {
    helper
        .addSourceLines(
            "Test.java",
            """
            // BUG: Diagnostic contains:
            /** @return anything */
            interface Test {
              void foo();
            }
            """)
        .doTest();
  }

  @Test
  public void customTag() {
    helper
        .addSourceLines(
            "Test.java",
            """
            /**
             * @customTag1 {@arbitraryInlineTag}
             * @customTag2 this is a custom tag
             */
            class Test {}
            """)
        .setArgs("-XepOpt:Javadoc:customBlockTags=customTag1,customTag2")
        .doTest();
  }

  @Test
  public void returnOnClass_markdown_trailingLink() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    refactoring
        .addInputLines(
            "Test.java",
            """
            class Test {
              /// Summary.
              ///
              /// @return [String]
              interface ShortcutLink {}

              /// Summary.
              ///
              /// @return [the string][String]
              interface LabeledLink {}
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              /// Summary.
              interface ShortcutLink {}

              /// Summary.
              interface LabeledLink {}
            }
            """)
        .doTest();
  }

  @Test
  public void standardBlockTags() {
    helper
        .addSourceLines(
            "Test.java",
            """
            /**
             * Documents the type.
             * @hidden
             * @spec https://example.com Title
             * @serial include
             */
            class Test {
              /**
               * Hides this type.
               * @hidden
               */
              static class Nested {}

              /** @hidden */
              void method() {}

              /** @hidden */
              int field;
            }
            """)
        .doTest();
  }

  @Test
  public void rejectedBlockTags() {
    helper
        .addSourceLines(
            "Test.java",
            """
            // BUG: Diagnostic contains: @provides
            /** @provides com.example.Service */
            class Provides {}

            // BUG: Diagnostic contains: @uses
            /** @uses com.example.Service */
            class Uses {}

            // BUG: Diagnostic contains: @index is not a valid block tag
            /** @index term */
            class Index {}

            // BUG: Diagnostic contains: @return
            /** {@return nope} */
            class ReturnOnType {}
            """)
        .doTest();
  }
}

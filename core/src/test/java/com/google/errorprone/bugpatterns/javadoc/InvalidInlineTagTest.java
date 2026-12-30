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
import static org.junit.Assert.assertEquals;

import com.google.errorprone.BugCheckerRefactoringTestHelper;
import com.google.errorprone.CompilationTestHelper;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

/// Unit tests for [InvalidInlineTag] bug pattern.
@RunWith(JUnit4.class)
public final class InvalidInlineTagTest {
  private final BugCheckerRefactoringTestHelper refactoring =
      BugCheckerRefactoringTestHelper.newInstance(InvalidInlineTag.class, getClass());

  private final CompilationTestHelper helper =
      CompilationTestHelper.newInstance(InvalidInlineTag.class, getClass());

  @Test
  public void typo() {
    refactoring
        .addInputLines(
            "Test.java",
            """
            interface Test {
              /**
               * @return anything {@lnk #foo}
               */
              void foo();
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            interface Test {
              /**
               * @return anything {@link #foo}
               */
              void foo();
            }
            """)
        .doTest();
  }

  @Test
  public void outsideEditDistanceLimit() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              // BUG: Diagnostic contains:
              /** {@SoFarOutsideEditLimit} */
              void test() {}
            }
            """)
        .doTest();
  }

  @Test
  public void isAType() {
    refactoring
        .addInputLines(
            "SomeType.java",
            """
            interface SomeType {
              /** {@SomeType} {@com.google.common.labs.ClearlyAType} */
              void foo();
            }
            """)
        .addOutputLines(
            "SomeType.java",
            """
            interface SomeType {
              /** {@link SomeType} {@link com.google.common.labs.ClearlyAType} */
              void foo();
            }
            """)
        .doTest();
  }

  @Test
  public void isAQualifiedType() {
    refactoring
        .addInputLines(
            "SomeType.java",
            """
            interface SomeType {
              /** {@SomeType.A} */
              void foo();

              interface A {}
            }
            """)
        .addOutputLines(
            "SomeType.java",
            """
            interface SomeType {
              /** {@link SomeType.A} */
              void foo();

              interface A {}
            }
            """)
        .doTest();
  }

  @Test
  public void parameterInlineTag() {
    refactoring
        .addInputLines(
            "Test.java",
            """
            interface Test {
              /** Provide an {@a} */
              void foo(int a);
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            interface Test {
              /** Provide an {@code a} */
              void foo(int a);
            }
            """)
        .doTest();
  }

  @Test
  public void improperParam() {
    refactoring
        .addInputLines(
            "Test.java",
            """
            interface Test {
              /** Blah {@param a}, {@param b} */
              void foo(int a);
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            interface Test {
              /** Blah {@code a}, {@param b} */
              void foo(int a);
            }
            """)
        .doTest();
  }

  @Test
  public void inlineParam() {
    helper
        .addSourceLines(
            "Test.java",
            """
            interface Test {
              // BUG: Diagnostic contains:
              /** Frobnicates a @param foo. */
              void frobnicate(String foo);
            }
            """)
        .doTest();
  }

  @Test
  public void inlineParamIncorrectlyWrapped() {
    refactoring
        .addInputLines(
            "Test.java",
            """
            interface Test {
              /** Frobnicates a @code{foo}. */
              void frobnicate(String foo);
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            interface Test {
              /** Frobnicates a {@code foo}. */
              void frobnicate(String foo);
            }
            """)
        .doTest();
  }

  @Test
  public void parensRatherThanCurlies() {
    helper
        .addSourceLines(
            "Test.java",
            """
            interface Test {
              // BUG: Diagnostic contains: tags: {@code
              /** Frobnicates a (@code foo). */
              void frobnicate(String foo);
            }
            """)
        .doTest();
  }

  @Test
  public void parensRatherThanCurliesRefactoring() {
    refactoring
        .addInputLines(
            "Test.java",
            """
            interface Test {
              /** Frobnicates a (@code foo). */
              void frobnicate(String foo);
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            interface Test {
              /** Frobnicates a {@code foo}. */
              void frobnicate(String foo);
            }
            """)
        .doTest();
  }

  @Test
  public void parensRatherThanCurly_matchesBraces() {
    refactoring
        .addInputLines(
            "Test.java",
            """
            interface Test {
              /** Frobnicates a (@link #foo()). */
              void frobnicate(String foo);
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            interface Test {
              /** Frobnicates a {@link #foo()}. */
              void frobnicate(String foo);
            }
            """)
        .doTest();
  }

  @Test
  public void erroneousTag_doesNotMungeEntireJavadoc() {
    refactoring
        .addInputLines(
            "Test.java",
            """
            interface Test {
              /**
               * Frobnicates a {@code foo).
               * @param foo {@link #foo}
               */
              void frobnicate(String foo);
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void invalidTagMessage() {
    assertEquals(
        "@type is not a valid tag, but is a parameter name. Use {@code type} to refer to parameter"
            + " names inline.",
        InvalidInlineTag.getMessageForInvalidTagInTraditionalJavadoc("type"));
  }

  @Test
  public void customTag() {
    helper
        .addSourceLines(
            "Test.java",
            """
            /**
             * {@customTag1} {@customTag2 this is a custom tag}
             *
             * @arbitraryBlockTag
             */
            class Test {}
            """)
        .setArgs("-XepOpt:Javadoc:customInlineTags=customTag1,customTag2")
        .doTest();
  }

  @Test
  public void blockTagUsedInline() {
    helper
        .addSourceLines(
            "Test.java",
            """
            interface Test {
              // BUG: Diagnostic contains: Tag name `see` is not a valid inline tag, but it is a valid block
              // tag.
              /** Provide an {@see #foo} */
              void foo(int a);

              // BUG: Diagnostic contains: Tag name `author` is not a valid inline tag, but it is a valid block
              // tag.
              /** {@author ghm} */
              int bar();

              // BUG: Diagnostic contains: Tag name `since` is not a valid inline tag, but it is a valid block
              // tag.
              /** {@since 1.0} */
              void baz();
            }
            """)
        .doTest();
  }

  // TODO(b/601601091): Suggest `[Test]` instead of `{@link Test}` in Markdown Javadoc.
  @Test
  public void markdown_malformedAndIncorrectParens() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    refactoring
        .addInputLines(
            "Test.java",
            """
            interface Test {
              /// Frobnicates — a @code{foo}.
              void malformed(String foo);

              /// Frobnicates a (@code foo) and (@link #parens(String)).
              void parens(String foo);

              /// Frobnicates a @param foo.
              void danglingParam(String foo);

              /// Provide an {@a}, {@param a}, {@param b}, {@lnk #unknownTags(int)}, and {@Test}.
              void unknownTags(int a);
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            interface Test {
              /// Frobnicates — a {@code foo}.
              void malformed(String foo);

              /// Frobnicates a {@code foo} and {@link #parens(String)}.
              void parens(String foo);

              /// Frobnicates a `foo`.
              void danglingParam(String foo);

              /// Provide an `a`, `a`, {@param b}, {@link #unknownTags(int)}, and {@link Test}.
              void unknownTags(int a);
            }
            """)
        .doTest();
  }

  @Test
  public void markdown_ignoresCodeSpansAndBlocks() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    refactoring
        .addInputLines(
            "Test.java",
            """
            interface Test {
              /// Do not write `@code{foo}`, `(@code foo)`, or `@param foo`.
              ///
              /// ```
              /// @code{foo}
              /// (@code foo)
              /// @param foo
              /// ```
              ///
              ///     @code{foo}
              ///     (@code foo)
              ///     @param foo
              void frobnicate(String foo);
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void markdown_mixedCodeSpanAndProse() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    refactoring
        .addInputLines(
            "Test.java",
            """
            interface Test {
              /// Ignore `@param foo` in code and fix @param foo in prose.
              ///
              /// @return the `@param foo` and @param foo
              String frobnicate(String foo);
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            interface Test {
              /// Ignore `@param foo` in code and fix `foo` in prose.
              ///
              /// @return the `@param foo` and `foo`
              String frobnicate(String foo);
            }
            """)
        .doTest();
  }

  @Test
  public void markdown_diagnosticMessages() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    helper
        .addSourceLines(
            "Test.java",
            """
            interface Test {
              // BUG: Diagnostic contains: Use `a` to refer to parameter names inline.
              /// Provide an {@a}
              void paramAsTag(int a);

              // BUG: Diagnostic contains: `a` is recommended
              /// Provide {@param a}
              void inlineParamTag(int a);

              // BUG: Diagnostic contains: tags: {@code
              /// Frobnicates a (@code foo).
              void parens(String foo);
            }
            """)
        .doTest();
  }

  // TODO(b/601601091): InvalidInlineTag should exclude HTML blocks, link reference definitions, and
  // link destinations/titles when checking Markdown prose.
  @Test
  public void markdown_htmlBlockAndLinkDestination() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    refactoring
        .addInputLines(
            "Test.java",
            """
            interface Test {
              /// <!-- @param foo -->
              ///
              /// See [docs](https://example.com/@param foo).
              void frobnicate(String foo);
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            interface Test {
              /// <!-- `foo` -->
              ///
              /// See [docs](https://example.com/`foo`).
              void frobnicate(String foo);
            }
            """)
        .doTest();
  }
}

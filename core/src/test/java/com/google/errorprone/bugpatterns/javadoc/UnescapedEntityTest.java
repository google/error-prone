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

/// Unit tests for [UnescapedEntity] bug pattern.
@RunWith(JUnit4.class)
public final class UnescapedEntityTest {
  private final CompilationTestHelper helper =
      CompilationTestHelper.newInstance(UnescapedEntity.class, getClass());
  private final BugCheckerRefactoringTestHelper refactoring =
      BugCheckerRefactoringTestHelper.newInstance(UnescapedEntity.class, getClass());

  @Test
  public void positive() {
    refactoring
        .addInputLines(
            "Test.java",
            """
            /** List<Foo>, Map<Foo, Bar> */
            interface Test {}
            """)
        .addOutputLines(
            "Test.java",
            """
            /** {@code List<Foo>}, {@code Map<Foo, Bar>} */
            interface Test {}
            """)
        .doTest();
  }

  @Test
  public void negative() {
    helper
        .addSourceLines(
            "Test.java",
            """
            /** {@code List<Foo>, Map<Foo, Bar>} */
            interface Test {}
            """)
        .doTest();
  }

  @Test
  public void unescapedEntities_off() {
    refactoring
        .addInputLines(
            "Test.java",
            """
            /** Foo & bar < */
            interface Test {}
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void withinPre() {
    refactoring
        .addInputLines(
            "Test.java",
            """
            /**
             * <pre>Foo</pre>
             *
             * <pre>Use an ImmutableMap<String,Object> please</pre>
             *
             * <pre>bar</pre>
             */
            interface Test {}
            """)
        .addOutputLines(
            "Test.java",
            """
            /**
             * <pre>Foo</pre>
             *
             * <pre>{@code Use an ImmutableMap<String,Object> please}</pre>
             *
             * <pre>bar</pre>
             */
            interface Test {}
            """)
        .doTest();
  }

  @Test
  public void withinPre_singleChar() {
    refactoring
        .addInputLines(
            "Test.java",
            """
            /** <pre>n < 3</pre> */
            interface Test {}
            """)
        .addOutputLines(
            "Test.java",
            """
            /** <pre>{@code n < 3}</pre> */
            interface Test {}
            """)
        .doTest();
  }

  @Test
  public void withinPre_alreadyEscaped() {
    assume()
        .that(Runtime.version().feature())
        .isLessThan(15); // https://bugs.openjdk.java.net/browse/JDK-8241780
    refactoring
        .addInputLines(
            "Test.java",
            """
            /** <pre>Use an ImmutableMap<String, Object> not a Map&lt;String, Object&gt;</pre> */
            interface Test {}
            """)
        .addOutputLines(
            "Test.java",
            """
            /** <pre>Use an ImmutableMap&lt;String, Object&gt; not a Map&lt;String, Object&gt;</pre> */
            interface Test {}
            """)
        .doTest();
  }

  @Test
  public void withinPre_hasAnnotations() {
    assume()
        .that(Runtime.version().feature())
        .isLessThan(15); // https://bugs.openjdk.java.net/browse/JDK-8241780
    refactoring
        .addInputLines(
            "Test.java",
            """
            /**
             * Foo
             *
             * <pre>
             *   @Override
             *   ImmutableMap<String, Object>
             * </pre>
             */
            interface Test {}
            """)
        .addOutputLines(
            "Test.java",
            """
            /**
             * Foo
             *
             * <pre>
             *   @Override
             *   ImmutableMap&lt;String, Object&gt;
             * </pre>
             */
            interface Test {}
            """)
        .doTest();
  }

  @Test
  public void escapesWithoutAddingCodeBlock_withinPreBlockWithAnnotation() {
    assume()
        .that(Runtime.version().feature())
        .isLessThan(15); // https://bugs.openjdk.java.net/browse/JDK-8241780
    refactoring
        .addInputLines(
            "Test.java",
            """
            /**
             * Foo
             *
             * <pre>
             *  {@literal @}Override
             *   ImmutableMap<String, Object>
             * </pre>
             */
            interface Test {}
            """)
        .addOutputLines(
            "Test.java",
            """
            /**
             * Foo
             *
             * <pre>
             *  {@literal @}Override
             *   ImmutableMap&lt;String, Object&gt;
             * </pre>
             */
            interface Test {}
            """)
        .doTest();
  }

  @Test
  public void correctFindingPosition_withinPreBlock() {
    helper
        .addSourceLines(
            "Test.java",
            """
            /**
             * Foo
             *
             * <pre>
             *  {@literal @}Override
             * // BUG: Diagnostic contains: UnescapedEntity
             *   ImmutableMap<String, Object>
             * </pre>
             */
            interface Test {}
            """)
        .doTest();
  }

  @Test
  public void withinLink() {
    helper
        .addSourceLines(
            "Test.java",
            """
            /** {@link List<Foo>} */
            interface Test {}
            """)
        .doTest();
  }

  @Test
  public void withinSee() {
    helper
        .addSourceLines(
            "Test.java",
            """
            import java.util.List;

            interface Test {
              /**
               * @see #foo(List<Integer>)
               */
              void foo(List<Integer> foos);
            }
            """)
        .doTest();
  }

  @Test
  public void badSee() {
    helper
        .addSourceLines(
            "Test.java",
            """
            import java.util.List;

            interface Test {
              /**
               * @see <a href="https://google.com">google</a>
               */
              void foo(List<Integer> foos);
            }
            """)
        .doTest();
  }

  @Test
  public void withinSnippet() {
    helper
        .addSourceLines(
            "Test.java",
            """
            /**
             * {@snippet :
             *    List<Foo>, Map<Foo, Bar>
             *  }
             */
            interface Test {}
            """)
        .doTest();
  }

  @Test
  public void withinSnippet_missingColon_positives() {
    // A missing colon means it's not interpreted as a proper @snippet tag, so the normal
    // refactoring applies.
    refactoring
        .addInputLines(
            "Test.java",
            """
            /**
             * {@snippet
             *    no colon
             *    List<Foo>, Map<Foo, Bar>
             *  }
             */
            interface Test {}
            """)
        .addOutputLines(
            "Test.java",
            """
            /**
             * {@snippet
             *    no colon
             *    {@code List<Foo>}, {@code Map<Foo, Bar>}
             *  }
             */
            interface Test {}
            """)
        .doTest();
  }

  @Test
  public void extraClosingTag() {
    refactoring
        .addInputLines(
            "Test.java",
            """
            /**
             * <pre>Foo List<Foo> bar</pre>
             *
             * </pre>
             */
            interface Test {}
            """)
        .addOutputLines(
            "Test.java",
            """
            /**
             * <pre>{@code Foo List<Foo> bar}</pre>
             *
             * </pre>
             */
            interface Test {}
            """)
        .doTest();
  }

  @Test
  public void nestedGenericType_properlyEscaped() {
    refactoring
        .addInputLines(
            "Test.java",
            """
            /** List<List<Integer>> */
            interface Test {}
            """)
        .addOutputLines(
            "Test.java",
            """
            /** {@code List<List<Integer>>} */
            interface Test {}
            """)
        .doTest();
  }

  @Test
  public void markdownJavadoc() {
    assume().that(Runtime.version().feature()).isAtLeast(23); // Markdown Javadoc is JDK 23+
    refactoring
        .addInputLines(
            "Test.java",
            """
            /// A command-line flag that parses arguments into a byte size represented as a `Flag<Long>`.
            interface Test {}
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void markdownJavadocCodeBlock() {
    assume().that(Runtime.version().feature()).isAtLeast(23); // Markdown Javadoc is JDK 23+
    refactoring
        .addInputLines(
            "Test.java",
            """
            /// ```java
            /// List<String> list;
            /// ```
            interface Test {}
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void markdownJavadocUnmatchedBacktick() {
    assume().that(Runtime.version().feature()).isAtLeast(23); // Markdown Javadoc is JDK 23+
    refactoring
        .addInputLines(
            "Test.java",
            """
            /// List<String> ` unmatched
            interface Test {}
            """)
        .addOutputLines(
            "Test.java",
            """
            /// `List<String>` ` unmatched
            interface Test {}
            """)
        .doTest();
  }

  @Test
  public void markdownJavadocTildeCodeBlock() {
    assume().that(Runtime.version().feature()).isAtLeast(23); // Markdown Javadoc is JDK 23+
    refactoring
        .addInputLines(
            "Test.java",
            """
            /// ~~~java
            /// List<String> list;
            /// ~~~
            interface Test {}
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void markdownJavadocRawHtml() {
    assume().that(Runtime.version().feature()).isAtLeast(23); // Markdown Javadoc is JDK 23+
    refactoring
        .addInputLines(
            "Test.java",
            """
            /// <code>List<String></code>
            interface Test {}
            """)
        .addOutputLines(
            "Test.java",
            """
            /// <code>`List<String>`</code>
            interface Test {}
            """)
        .doTest();
  }

  @Test
  public void markdownJavadocSingleTildeNotCode() {
    assume().that(Runtime.version().feature()).isAtLeast(23); // Markdown Javadoc is JDK 23+
    refactoring
        .addInputLines(
            "Test.java",
            """
            /// ~List<String>~
            interface Test {}
            """)
        .addOutputLines(
            "Test.java",
            """
            /// ~`List<String>`~
            interface Test {}
            """)
        .doTest();
  }

  // Intentional line break inside a multi-line code span.
  @SuppressWarnings("MisformattedTestData")
  @Test
  public void markdownJavadocMultipleCodeSpans() {
    assume().that(Runtime.version().feature()).isAtLeast(23); // Markdown Javadoc is JDK 23+
    refactoring
        .addInputLines(
            "Test.java",
            """
            /// `List<String>`, `` `Map<String, Integer>` ``, and `List<
            /// List<Integer>>`
            interface Test {}
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void markdownJavadocMixedCodeSpanAndRawGeneric() {
    assume().that(Runtime.version().feature()).isAtLeast(23); // Markdown Javadoc is JDK 23+
    refactoring
        .addInputLines(
            "Test.java",
            """
            /// `List<String>` but raw Map<String, Integer>
            interface Test {}
            """)
        .addOutputLines(
            "Test.java",
            """
            /// `List<String>` but raw `Map<String, Integer>`
            interface Test {}
            """)
        .doTest();
  }

  @Test
  public void markdownJavadocEscapedBacktick() {
    assume().that(Runtime.version().feature()).isAtLeast(23); // Markdown Javadoc is JDK 23+
    refactoring
        .addInputLines(
            "Test.java",
            """
            /// A literal backtick \\` and raw List<String> \\` more
            interface Test {}
            """)
        .addOutputLines(
            "Test.java",
            """
            /// A literal backtick \\` and raw `List<String>` \\` more
            interface Test {}
            """)
        .doTest();
  }

  @Test
  public void nestedHtmlTagsInCodeHtml() {
    refactoring
        .addInputLines(
            "Test.java",
            """
            /** <code>List<String> <b>bold</b></code> */
            interface Test {}
            """)
        // TODO(b/530215233): This should be expectUnchanged() because we shouldn't wrap
        // nested HTML tags in {@code} which would escape them.
        .addOutputLines(
            "Test.java",
            """
            /** <code>{@code List<String> <b>bold</b>}</code> */
            interface Test {}
            """)
        .doTest();
  }

  @Test
  public void markdownJavadocNestedHtmlTagsInCodeHtml() {
    assume().that(Runtime.version().feature()).isAtLeast(23); // Markdown Javadoc is JDK 23+
    refactoring
        .addInputLines(
            "Test.java",
            """
            /// <code>List<String> <b>bold</b></code>
            interface Test {}
            """)
        .addOutputLines(
            "Test.java",
            """
            /// <code>`List<String>` <b>bold</b></code>
            interface Test {}
            """)
        .doTest();
  }

  @Test
  public void markdownJavadocIndentedCodeBlock() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    refactoring
        .addInputLines(
            "Test.java",
            """
            /// Example:
            ///
            ///     List<String> list;
            interface Test {}
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void markdownJavadocHtmlBlocks() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    refactoring
        .addInputLines(
            "Test.java",
            """
            /// <pre>
            ///   {@literal @}Override
            ///   ImmutableMap<String, Object>
            /// </pre>
            ///
            /// <code>
            /// List<List<Integer>>
            /// </code>
            ///
            /// <div>List<String> <b>bold</b></div>
            interface Test {}
            """)
        .addOutputLines(
            "Test.java",
            """
            /// <pre>
            ///   {@literal @}Override
            ///   {@code ImmutableMap<String, Object>}
            /// </pre>
            ///
            /// <code>
            /// {@code List<List<Integer>>}
            /// </code>
            ///
            /// <div>{@code List<String>} <b>bold</b></div>
            interface Test {}
            """)
        .doTest();
  }

  @Test
  public void markdownJavadocHtmlCommentsAndAttributes() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    refactoring
        .addInputLines(
            "Test.java",
            """
            /// <!-- List<String> -->
            ///
            /// Link <a title="List<String>">Map<K, V></a>.
            interface Test {}
            """)
        .addOutputLines(
            "Test.java",
            """
            /// <!-- List<String> -->
            ///
            /// Link <a title="List<String>">`Map<K, V>`</a>.
            interface Test {}
            """)
        .doTest();
  }

  // Intentional inline HTML comment; google-java-format breaks lines around HTML comments.
  @SuppressWarnings("MisformattedTestData")
  @Test
  public void markdownJavadocInlineHtmlComment() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    refactoring
        .addInputLines(
            "Test.java",
            """
            /// Inline <!-- List<String> --> and Map<K, V>.
            interface Test {}
            """)
        .addOutputLines(
            "Test.java",
            """
            /// Inline <!-- List<String> --> and `Map<K, V>`.
            interface Test {}
            """)
        .doTest();
  }

  @Test
  public void markdownJavadocLinksAndImages() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    refactoring
        .addInputLines(
            "Test.java",
            """
            /// See List<Foo> and [String], [Map<K, V>](https://example.com "List<String>").
            ///
            /// Empty link: [](https://example.com/a "List<String>").
            ///
            /// Image: ![Set<String>](https://example.com/b.png "List<String>").
            ///
            /// [ref]: https://example.com "List<String>"
            interface Test {}
            """)
        .addOutputLines(
            "Test.java",
            """
            /// See `List<Foo>` and [String], [`Map<K, V>`](https://example.com "List<String>").
            ///
            /// Empty link: [](https://example.com/a "List<String>").
            ///
            /// Image: ![`Set<String>`](https://example.com/b.png "List<String>").
            ///
            /// [ref]: https://example.com "List<String>"
            interface Test {}
            """)
        .doTest();
  }

  @Test
  public void markdownJavadocTablesAndBlockTags() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    refactoring
        .addInputLines(
            "Test.java",
            """
            import java.util.List;

            /// | Type | Note |
            /// | --- | --- |
            /// | List<String> | `Map<K, V>` |
            ///
            /// @param x a List<String> and `Map<K, V>`
            /// @see #foo(List<Integer>)
            interface Test {
              void foo(List<Integer> x);
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.util.List;

            /// | Type | Note |
            /// | --- | --- |
            /// | `List<String>` | `Map<K, V>` |
            ///
            /// @param x a `List<String>` and `Map<K, V>`
            /// @see #foo(List<Integer>)
            interface Test {
              void foo(List<Integer> x);
            }
            """)
        .doTest();
  }

  @Test
  public void markdownJavadocLinkTrailingLineBreak() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    refactoring
        .addInputLines(
            "Test.java",
            """
            /// See List<String> and [foo
            /// ](https://example.com "Map<K, V>").
            ///
            /// Also [List<Integer>
            /// ](https://example.com "Set<String>") and [
            /// ](https://example.com "Queue<String>").
            interface Test {}
            """)
        .addOutputLines(
            "Test.java",
            """
            /// See `List<String>` and [foo
            /// ](https://example.com "Map<K, V>").
            ///
            /// Also [`List<Integer>`
            /// ](https://example.com "Set<String>") and [
            /// ](https://example.com "Queue<String>").
            interface Test {}
            """)
        .doTest();
  }

  @Test
  public void markdownJavadocElementReferenceLinks() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    refactoring
        .addInputLines(
            "Test.java",
            """
            import java.util.List;

            /// See [#foo(List<Integer>)], [label][#foo(List<Integer>)],
            /// [List<String>][#foo(List<Integer>)], and [`List<String>`][#foo(List<Integer>)].
            interface Test {
              void foo(List<Integer> foos);
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.util.List;

            /// See [#foo(List<Integer>)], [label][#foo(List<Integer>)],
            /// [`List<String>`][#foo(List<Integer>)], and [`List<String>`][#foo(List<Integer>)].
            interface Test {
              void foo(List<Integer> foos);
            }
            """)
        .doTest();
  }

  @Test
  public void markdownJavadocNoGenerics() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    refactoring
        .addInputLines(
            "Test.java",
            """
            /// Foo & bar <
            interface Test {}
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void markdownJavadocDiagnosticMessages() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    helper
        .addSourceLines(
            "Test.java",
            """
            // BUG: Diagnostic contains: wrapping it in backticks
            /// Returns List<String>.
            interface Prose {}

            // BUG: Diagnostic contains: wrapping it in a {@code } tag
            /// <pre>Returns List<String>.</pre>
            interface HtmlBlockTest {}
            """)
        .doTest();
  }
}

/*
 * Copyright 2013 The Error Prone Authors.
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

import com.google.common.collect.ImmutableList;
import com.google.errorprone.CompilationTestHelper;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

@RunWith(JUnit4.class)
public class DepAnnTest {

  private final CompilationTestHelper compilationHelper =
      CompilationTestHelper.newInstance(DepAnn.class, getClass());

  private static final ImmutableList<String> JAVACOPTS = ImmutableList.of("-Xlint:-dep-ann");

  @Test
  public void positiveCase() {
    compilationHelper
        .setArgs(JAVACOPTS)
        .addSourceLines(
            "DepAnnPositiveCases.java",
            """
            package com.google.errorprone.bugpatterns.testdata;

            /**
             * @deprecated
             */
            // BUG: Diagnostic contains: @Deprecated
            public class DepAnnPositiveCases {

              /**
               * @deprecated
               */
              // BUG: Diagnostic contains: @Deprecated
              public DepAnnPositiveCases() {}

              /**
               * @deprecated
               */
              // BUG: Diagnostic contains: @Deprecated
              int myField;

              /**
               * @deprecated
               */
              // BUG: Diagnostic contains: @Deprecated
              enum Enum {
                VALUE,
              }

              /**
               * @deprecated
               */
              // BUG: Diagnostic contains: @Deprecated
              interface Interface {}

              /**
               * @deprecated
               */
              // BUG: Diagnostic contains: @Deprecated
              public void deprecatedMethood() {}
            }
            """)
        .doTest();
  }

  @Test
  public void negativeCase1() {
    compilationHelper
        .setArgs(JAVACOPTS)
        .addSourceLines(
            "DepAnnNegativeCase1.java",
            """
            package com.google.errorprone.bugpatterns.testdata;

            /**
             * @deprecated
             */
            @Deprecated
            public class DepAnnNegativeCase1 {

              /**
               * @deprecated
               */
              @Deprecated
              public DepAnnNegativeCase1() {}

              /**
               * @deprecated
               */
              @Deprecated int myField;

              /**
               * @deprecated
               */
              @Deprecated
              enum Enum {
                VALUE,
              }

              /**
               * @deprecated
               */
              @Deprecated
              interface Interface {}

              /**
               * @deprecated
               */
              @Deprecated
              public void deprecatedMethood() {}

              @Deprecated
              public void deprecatedMethoodWithoutComment() {}

              /** deprecated */
              public void deprecatedMethodWithMalformedComment() {}

              /**
               * @deprecated
               */
              @SuppressWarnings("dep-ann")
              public void suppressed() {}

              public void newMethod() {}
            }
            """)
        .doTest();
  }

  @Test
  public void negativeCase2() {
    compilationHelper
        .setArgs(JAVACOPTS)
        .addSourceLines(
            "DepAnnNegativeCase2.java",
            """
            package com.google.errorprone.bugpatterns.testdata;

            /**
             * @deprecated
             */
            @Deprecated
            public class DepAnnNegativeCase2 {

              abstract class Builder2<P> {
                class SummaryRowKey<P> {}

                @Deprecated
                /**
                 * @deprecated use {@link Selector.Builder#withSummary()}
                 */
                public abstract void withSummaryRowKeys(int summaryRowKeys);

                /**
                 * @deprecated use {@link Selector.Builder#withSummary()}
                 */
                @Deprecated
                public abstract void m1();

                public abstract void m2();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void disableable() {
    compilationHelper
        .setArgs(ImmutableList.of("-Xlint:-dep-ann", "-Xep:DepAnn:OFF"))
        .expectNoDiagnostics()
        .addSourceLines(
            "DepAnnPositiveCases.java",
            """
            package com.google.errorprone.bugpatterns.testdata;

            /**
             * @deprecated
             */
            // BUG: Diagnostic contains: @Deprecated
            public class DepAnnPositiveCases {

              /**
               * @deprecated
               */
              // BUG: Diagnostic contains: @Deprecated
              public DepAnnPositiveCases() {}

              /**
               * @deprecated
               */
              // BUG: Diagnostic contains: @Deprecated
              int myField;

              /**
               * @deprecated
               */
              // BUG: Diagnostic contains: @Deprecated
              enum Enum {
                VALUE,
              }

              /**
               * @deprecated
               */
              // BUG: Diagnostic contains: @Deprecated
              interface Interface {}

              /**
               * @deprecated
               */
              // BUG: Diagnostic contains: @Deprecated
              public void deprecatedMethood() {}
            }
            """)
        .doTest();
  }

  // javac does not check for @deprecated in Markdown (///) doc comments (JEP 467), so DepAnn
  // inspects Markdown doc comments directly when @Deprecated is missing.
  @Test
  public void markdownJavadoc() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    compilationHelper
        .setArgs(JAVACOPTS)
        .addSourceLines(
            "DepAnnMarkdownJavadoc.java",
            """
            package com.google.errorprone.bugpatterns.testdata;

            /// @deprecated
            // BUG: Diagnostic contains: DepAnn
            public class DepAnnMarkdownJavadoc {

              /// @deprecated
              // BUG: Diagnostic contains: DepAnn
              public DepAnnMarkdownJavadoc() {}

              /// @deprecated
              // BUG: Diagnostic contains: DepAnn
              int myField;

              /// @deprecated
              // BUG: Diagnostic contains: DepAnn
              enum Enum {
                VALUE,
              }

              /// @deprecated
              // BUG: Diagnostic contains: DepAnn
              interface Interface {}

              /// @deprecated
              // BUG: Diagnostic contains: DepAnn
              public void deprecatedMethod() {}

              /// Summary line.
              ///
              /// @deprecated use something else
              // BUG: Diagnostic contains: DepAnn
              public void deprecatedMethodWithSummary() {}
            }
            """)
        .doTest();
  }

  @Test
  public void markdownNegativeCase() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    compilationHelper
        .setArgs(JAVACOPTS)
        .addSourceLines(
            "DepAnnMarkdownNegativeCases.java",
            """
            package com.google.errorprone.bugpatterns.testdata;

            public class DepAnnMarkdownNegativeCases {

              /// @deprecated
              @Deprecated
              public void alreadyAnnotated() {}

              /// This method is not @deprecated, it just mentions the tag in prose.
              public void mentionedInProse() {}

              /// Use `@deprecated` when deprecating an API.
              public void mentionedInInlineCodeSpan() {}

              /// Inline code span at the start of a line.
              ///
              /// `@deprecated`
              public void codeSpanAtStartOfLine() {}

              /// Example in a backtick fenced code block:
              ///
              /// ```java
              /// @deprecated use something else
              /// ```
              public void mentionedInBacktickFencedCodeBlock() {}

              /// Example in a tilde fenced code block:
              ///
              /// ~~~java
              /// @deprecated use something else
              /// ~~~
              public void mentionedInTildeFencedCodeBlock() {}

              /// Example in an indented code block:
              ///
              ///     @deprecated use something else
              public void mentionedInIndentedCodeBlock() {}

              /// Escaped tag at the start of a line.
              ///
              /// @@deprecated not a tag
              public void escapedAtSign() {}

              /// Mentions `@deprecated` alongside another block tag.
              ///
              /// @see Object
              public void otherBlockTag() {}
            }
            """)
        .doTest();
  }

  @Test
  public void markdownCheckDisabledByFlag() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    compilationHelper
        .setArgs(ImmutableList.of("-Xlint:-dep-ann", "-XepOpt:DepAnn:CheckMarkdownJavadoc=false"))
        .addSourceLines(
            "Test.java",
            """
            public class Test {

              /// @deprecated
              public void markdownDeprecated() {}

              /**
               * @deprecated
               */
              // BUG: Diagnostic contains: DepAnn
              public void traditionalDeprecated() {}
            }
            """)
        .doTest();
  }
}

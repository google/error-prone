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

import static com.google.common.base.Preconditions.checkState;
import static com.google.errorprone.BugPattern.SeverityLevel.WARNING;
import static com.google.errorprone.util.ASTHelpers.getGeneratedBy;

import com.google.errorprone.BugCheckerRefactoringTestHelper;
import com.google.errorprone.BugPattern;
import com.google.errorprone.CompilationTestHelper;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker.ClassTreeMatcher;
import com.google.errorprone.matchers.Description;
import com.sun.source.tree.ClassTree;
import com.sun.tools.javac.tree.JCTree;
import com.sun.tools.javac.tree.JCTree.JCClassDecl;
import com.sun.tools.javac.tree.JCTree.JCMethodDecl;
import com.sun.tools.javac.tree.JCTree.JCVariableDecl;
import com.sun.tools.javac.util.ListBuffer;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

@RunWith(JUnit4.class)
public class UnnecessarySemicolonTest {
  private final BugCheckerRefactoringTestHelper testHelper =
      BugCheckerRefactoringTestHelper.newInstance(UnnecessarySemicolon.class, getClass());

  @Test
  public void positive() {
    testHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              private final Runnable r = () -> {};
              ;

              void f() {
                System.err.println();
                ;
              }
              ;
            }
            ;
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              private final Runnable r = () -> {};

              void f() {
                System.err.println();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void positiveSwitch() {
    testHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              void f(int i) {
                switch (i) {
                  case 1:
                    ;
                    break;
                  case 2:
                    break;
                  default:
                    ;
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              void f(int i) {
                switch (i) {
                  case 1:
                    break;
                  case 2:
                    break;
                  default:
                }
              }
            }
            """)
        .doTest();
  }

  @Test
  public void emptyBlock() {
    testHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              void f() {
                for (; ; ) {}
              }

              void g() {
                while (true)
                  ;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              void f() {
                for (; ; ) {}
              }

              void g() {
                while (true) {}
              }
            }
            """)
        .doTest();
  }

  @Test
  public void negativeEnum() {
    testHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              enum E {
                ONE,
                TWO;
              }

              enum F {
                ONE,
                TWO;
                int x;
              }

              enum G {
                ONE
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void multiVariable() {
    testHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              void f() {
                int x, y;
                ;
                int z;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              void f() {
                int x, y;
                int z;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void negativeLombokAccessors() {
    testHelper
        .setArgs("-proc:full")
        .addInputLines(
            "Test.java",
            """
            import lombok.Getter;
            import lombok.Setter;

            @Getter
            @Setter
            class Test {
              private String first = "";
              private String second = "";
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void positiveLombokTrailingSemicolon() {
    testHelper
        .setArgs("-proc:full")
        .addInputLines(
            "Test.java",
            """
            import lombok.Getter;
            import lombok.Setter;

            @Getter
            @Setter
            class Test {
              private String first = "";
              private String second = "";
              ;
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import lombok.Getter;
            import lombok.Setter;

            @Getter
            @Setter
            class Test {
              private String first = "";
              private String second = "";
            }
            """)
        .doTest();
  }

  @Test
  public void positiveLombokBetweenFields() {
    BugCheckerRefactoringTestHelper.newInstance(InterleavedGeneratedMemberChecker.class, getClass())
        .setArgs("-proc:full")
        .addInputLines(
            "Test.java",
            """
            import lombok.Getter;
            import lombok.Setter;

            @Getter
            @Setter
            class Test {
              private String first = "";
              ;
              private String second = "";
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import lombok.Getter;
            import lombok.Setter;

            @Getter
            @Setter
            class Test {
              private String first = "";
              private String second = "";
            }
            """)
        .doTest();
  }

  @Test
  public void negativeExplicitGeneratedField() {
    testHelper
        .addInputLines(
            "Test.java",
            """
            import javax.annotation.processing.Generated;

            class Test {
              int first;
              @Generated("test") int second;
              int third;
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void positiveLombokMultipleTrailingSemicolons() {
    testHelper
        .setArgs("-proc:full")
        .addInputLines(
            "Test.java",
            """
            import lombok.Getter;
            import lombok.Setter;

            @Getter
            @Setter
            class Test {
              private String first = "";
              private String second = "";
              ;
              ;
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import lombok.Getter;
            import lombok.Setter;

            @Getter
            @Setter
            class Test {
              private String first = "";
              private String second = "";
            }
            """)
        .doTest();
  }

  @Test
  public void positiveLombokFieldAndMethod() {
    testHelper
        .setArgs("-proc:full")
        .addInputLines(
            "Test.java",
            """
            import lombok.Getter;

            class Test {
              @Getter private int value;

              void f() {}
              ;
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import lombok.Getter;

            class Test {
              @Getter private int value;

              void f() {}
            }
            """)
        .doTest();
  }

  @Test
  public void negativeLombokEnum() {
    testHelper
        .setArgs("-proc:full")
        .addInputLines(
            "Test.java",
            """
            import lombok.Getter;

            @Getter
            enum Test {
              ONE;

              private int value;
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void positiveLombokMultiVariable() {
    testHelper
        .setArgs("-proc:full")
        .addInputLines(
            "Test.java",
            """
            import lombok.Getter;

            @Getter
            class Test {
              private int first, second;
              ;
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import lombok.Getter;

            @Getter
            class Test {
              private int first, second;
            }
            """)
        .doTest();
  }

  @Test
  public void negativeExplicitGeneratedMethod() {
    testHelper
        .addInputLines(
            "Test.java",
            """
            import javax.annotation.processing.Generated;

            class Test {
              int first;

              @Generated("test")
              void f() {
                System.err.println();
              }

              int last;
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void positiveBeforeExplicitGeneratedField() {
    testHelper
        .addInputLines(
            "Test.java",
            """
            import javax.annotation.processing.Generated;

            class Test {
              int first;
              ;
              @Generated("test") int second;
              int third;
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import javax.annotation.processing.Generated;

            class Test {
              int first;
              @Generated("test") int second;
              int third;
            }
            """)
        .doTest();
  }

  @Test
  public void diagnosticLombokTrailingSemicolon() {
    CompilationTestHelper.newInstance(UnnecessarySemicolon.class, getClass())
        .setArgs("-proc:full")
        .addSourceLines(
            "Test.java",
            """
            import lombok.Getter;
            import lombok.Setter;

            @Getter
            @Setter
            class Test {
              private String first = "";
              // BUG: Diagnostic contains: Unnecessary semicolons should be omitted
              private String second = "";
              ;
            }
            """)
        .doTest();
  }

  @Test
  public void diagnosticAfterExplicitGeneratedFields() {
    CompilationTestHelper.newInstance(UnnecessarySemicolon.class, getClass())
        .setArgs("-proc:full")
        .addSourceLines(
            "Test.java",
            """
            import javax.annotation.processing.Generated;
            import lombok.Getter;

            @Getter
            class Test {
              // BUG: Diagnostic contains: Unnecessary semicolons should be omitted
              @Generated("test") private int first;
              ;
              // BUG: Diagnostic contains: Unnecessary semicolons should be omitted
              @lombok.Generated private int last;
              ;
            }
            """)
        .doTest();
  }

  @Test
  public void diagnosticLombokBetweenFields() {
    CompilationTestHelper.newInstance(InterleavedGeneratedMemberChecker.class, getClass())
        .setArgs("-proc:full")
        .addSourceLines(
            "Test.java",
            """
            import lombok.Getter;
            import lombok.Setter;

            @Getter
            @Setter
            class Test {
              // BUG: Diagnostic contains: Unnecessary semicolons should be omitted
              private String first = "";
              ;
              private String second = "";
            }
            """)
        .doTest();
  }

  // Lombok normally appends accessors. Move one into the gap under test to reproduce the
  // reviewer's interleaved-member scenario deterministically, without changing production code.
  @BugPattern(
      name = "UnnecessarySemicolon",
      summary = "Test-only interleaved generated member checker",
      severity = WARNING)
  public static final class InterleavedGeneratedMemberChecker extends BugChecker
      implements ClassTreeMatcher {
    @Override
    public Description matchClass(ClassTree tree, VisitorState state) {
      JCClassDecl declaration = (JCClassDecl) tree;
      var originalMembers = declaration.defs;
      JCMethodDecl accessor =
          originalMembers.stream()
              .filter(JCMethodDecl.class::isInstance)
              .map(JCMethodDecl.class::cast)
              .filter(method -> method.name.contentEquals("getFirst"))
              .findFirst()
              .orElseThrow();
      checkState(!getGeneratedBy(accessor.sym).isEmpty());
      ListBuffer<JCTree> members = new ListBuffer<>();
      boolean inserted = false;
      for (JCTree member : originalMembers) {
        if (member == accessor) {
          continue;
        }
        members.append(member);
        if (member instanceof JCVariableDecl variable && variable.name.contentEquals("first")) {
          members.append(accessor);
          inserted = true;
        }
      }
      checkState(inserted);
      declaration.defs = members.toList();
      try {
        return new UnnecessarySemicolon().matchClass(tree, state);
      } finally {
        declaration.defs = originalMembers;
      }
    }
  }
}

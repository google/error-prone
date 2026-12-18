/*
 * Copyright 2023 The Error Prone Authors.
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

import static com.google.common.truth.Truth.assertThat;
import static java.nio.charset.StandardCharsets.ISO_8859_1;

import com.google.errorprone.CompilationTestHelper;
import com.sun.tools.javac.api.JavacTool;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

@RunWith(JUnit4.class)
public class OverridingMethodInconsistentArgumentNamesCheckerTest {
  @Rule public final TemporaryFolder tempFolder = new TemporaryFolder();

  private final CompilationTestHelper testHelper =
      CompilationTestHelper.newInstance(
          OverridingMethodInconsistentArgumentNamesChecker.class, getClass());

  @Test
  public void positiveSwap() {
    testHelper
        .addSourceLines(
            "A.java",
            """
            class A {
              void m(int p1, int p2) {}
            }
            """)
        .addSourceLines(
            "B.java",
            """
            class B extends A {
              @Override
              // BUG: Diagnostic contains: A consistent order would be: m(p1, p2)
              void m(int p2, int p1) {}
            }
            """)
        .doTest();
  }

  @Test
  public void positivePermutation() {
    testHelper
        .addSourceLines(
            "A.java",
            """
            class A {
              void m(int p1, int p2, int p3) {}
            }
            """)
        .addSourceLines(
            "B.java",
            """
            class B extends A {
              @Override
              // BUG: Diagnostic contains: A consistent order would be: m(p1, p2, p3)
              void m(int p3, int p1, int p2) {}
            }
            """)
        .doTest();
  }

  @Test
  public void positiveMatchOnlyAtFirstParameter() {
    testHelper
        .addSourceLines(
            "A.java",
            """
            class A {
              void m(int p1, int p2, int p3) {}
            }
            """)
        .addSourceLines(
            "B.java",
            """
            class B extends A {
              @Override
              // BUG: Diagnostic contains: A consistent order would be: m(p1, p2, p3)
              void m(int p2, int x, int p1) {}
            }
            """)
        .doTest();
  }

  @Test
  public void negative() {
    testHelper
        .addSourceLines(
            "A.java",
            """
            class A {
              void m(int p1, int p2) {}
            }
            """)
        .addSourceLines(
            "B.java",
            """
            class B extends A {
              @Override
              void m(int p1, int p2) {}
            }
            """)
        .doTest();
  }

  @Test
  public void negative2() {
    testHelper
        .addSourceLines(
            "A.java",
            """
            class A {
              void m(int p1, int p2) {}
            }
            """)
        .addSourceLines(
            "B.java",
            """
            class B extends A {
              @Override
              void m(int p1, int p3) {}
            }
            """)
        .doTest();
  }

  @Test
  public void negativeRenamedShift() {
    testHelper
        .addSourceLines(
            "A.java",
            """
            class A {
              void m(int p1, int p2) {}
            }
            """)
        .addSourceLines(
            "B.java",
            """
            class B extends A {
              @Override
              void m(int p2, int p3) {}
            }
            """)
        .doTest();
  }

  @Test
  public void negativeVarArgs() {
    testHelper
        .addSourceLines(
            "A.java",
            """
            class A {
              void m(int p1, int[] p2) {}

              void n(int p1, int... p2) {}
            }
            """)
        .addSourceLines(
            "B.java",
            """
            class B extends A {
              @Override
              void m(int p2, int... p1) {}

              @Override
              void n(int p2, int[] p1) {}
            }
            """)
        .doTest();
  }

  // Regression test for https://github.com/google/error-prone/issues/5398
  @Test
  public void duplicateSuperParameterNamesInBytecode() throws IOException {
    Path srcDir = tempFolder.newFolder("src").toPath();
    Path classesDir = tempFolder.newFolder("classes").toPath();
    Path superSource = srcDir.resolve("A.java");
    Files.writeString(
        superSource,
        """
        class A {
          void m(int param1, int param2) {}

          void n(int param1, int other1, int param2) {}
        }
        """);
    assertThat(
            JavacTool.create()
                .run(
                    /* in= */ null,
                    /* out= */ null,
                    /* err= */ null,
                    "-g",
                    "-d",
                    classesDir.toString(),
                    superSource.toString()))
        .isEqualTo(0);

    // Mangle the bytecode LVT so `param2` is renamed to `param1`, producing duplicate parameter
    // names as seen in obfuscated bytecode.
    Path classFile = classesDir.resolve("A.class");
    String classBytes = Files.readString(classFile, ISO_8859_1);
    assertThat(classBytes).contains("param2");
    Files.writeString(classFile, classBytes.replace("param2", "param1"), ISO_8859_1);

    testHelper
        .setArgs("-cp", classesDir.toString())
        .addSourceLines(
            "B.java",
            """
            class B extends A {
              @Override
              void m(int a, int b) {}

              @Override
              void n(int other1, int param1, int c) {}
            }
            """)
        .addSourceLines(
            "C.java",
            """
            class C extends A {
              @Override
              void m(int param1, int b) {}
            }
            """)
        .addSourceLines(
            "D.java",
            """
            class D extends A {
              @Override
              void m(int a, int param1) {}
            }
            """)
        .doTest();
  }
}

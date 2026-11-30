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

import com.google.errorprone.CompilationTestHelper;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

@RunWith(JUnit4.class)
public class OutputStreamSlowMultibyteWriteTest {
  private final CompilationTestHelper compilationHelper =
      CompilationTestHelper.newInstance(OutputStreamSlowMultibyteWrite.class, getClass());

  @Test
  public void outputStreamOnlyWriteInt() {
    compilationHelper
        .addSourceLines(
            "TestClass.java",
            """
            import java.io.*;
            class TestClass extends OutputStream {
              private final OutputStream out;
              TestClass(OutputStream out) {
                this.out = out;
              }
              // BUG: Diagnostic contains: write(byte[], int, int)
              public void write(int b) throws IOException {
                out.write(b);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void filterOutputStreamOnlyFlush() {
    compilationHelper
        .addSourceLines(
            "TestClass.java",
            """
            import java.io.*;
            // BUG: Diagnostic contains: write(byte[], int, int)
            class TestClass extends FilterOutputStream {
              TestClass(OutputStream out) {
                super(out);
              }
              @Override
              public void flush() {}
            }
            """)
        .doTest();
  }

  @Test
  public void overridesMultiByteWrite() {
    compilationHelper
        .addSourceLines(
            "TestClass.java",
            """
            import java.io.*;
            class TestClass extends OutputStream {
              public void write(int b) {}
              public void write(byte[] b, int off, int len) {}
            }
            """)
        .doTest();
  }

  @Test
  public void filterOutputStreamOverridesMultiByteWrite() {
    compilationHelper
        .addSourceLines(
            "TestClass.java",
            """
            import java.io.*;
            class TestClass extends FilterOutputStream {
              TestClass(OutputStream out) {
                super(out);
              }
              @Override
              public void write(byte[] b, int off, int len) throws IOException {
                out.write(b, off, len);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void inJUnitTest() {
    compilationHelper
        .addSourceLines(
            "TestClass.java",
            """
            import java.io.*;
            import org.junit.Test;
            import org.junit.runner.RunWith;
            import org.junit.runners.JUnit4;
            @RunWith(JUnit4.class)
            public class TestClass {
              @Test
              public void test() {
                new OutputStream() {
                  public void write(int b) {}
                };
              }
            }
            """)
        .doTest();
  }

  @Test
  public void inheritedBulkWrite() {
    compilationHelper
        .addSourceLines(
            "TestClass.java",
            """
            import java.io.ByteArrayOutputStream;

            class TestClass extends ByteArrayOutputStream {
              @Override
              public void write(int b) {
                super.write(b);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void suppressedOnWriteInt() {
    compilationHelper
        .addSourceLines(
            "TestClass.java",
            """
            import java.io.OutputStream;

            class TestClass extends OutputStream {
              @Override
              @SuppressWarnings("OutputStreamSlowMultibyteWrite")
              public void write(int b) {}
            }
            """)
        .doTest();
  }
}

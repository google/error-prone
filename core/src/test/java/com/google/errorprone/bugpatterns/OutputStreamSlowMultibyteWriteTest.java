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
  public void ignoresAbstractOutputStream() {
    compilationHelper
        .addSourceLines(
            "TestClass.java",
            """
            import java.io.OutputStream;

            abstract class TestClass extends OutputStream {
              @Override
              public abstract void write(int b);
            }
            """)
        .doTest();
  }

  @Test
  public void outputStreamWithAbstractBase() {
    compilationHelper
        .addSourceLines(
            "TestClass.java",
            """
            import java.io.IOException;
            import java.io.OutputStream;

            abstract class BaseStream extends OutputStream {
              final OutputStream out;

              BaseStream(OutputStream out) {
                this.out = out;
              }

              @Override
              public void write(int b) throws IOException {
                out.write(b);
              }
            }

            // BUG: Diagnostic contains: write(byte[], int, int)
            final class SlowStream extends BaseStream {
              SlowStream(OutputStream out) {
                super(out);
              }
            }

            final class BulkStream extends BaseStream {
              BulkStream(OutputStream out) {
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
  public void filterOutputStreamWithAbstractBase() {
    compilationHelper
        .addSourceLines(
            "TestClass.java",
            """
            import java.io.FilterOutputStream;
            import java.io.IOException;
            import java.io.OutputStream;

            abstract class BaseFilter extends FilterOutputStream {
              BaseFilter(OutputStream out) {
                super(out);
              }
            }

            // BUG: Diagnostic contains: write(byte[], int, int)
            final class SlowFilter extends BaseFilter {
              SlowFilter(OutputStream out) {
                super(out);
              }
            }

            final class BulkFilter extends BaseFilter {
              BulkFilter(OutputStream out) {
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
  public void suppressedOnInheritedWriteInt() {
    compilationHelper
        .addSourceLines(
            "TestClass.java",
            """
            import java.io.OutputStream;

            abstract class BaseStream extends OutputStream {
              @Override
              @SuppressWarnings("OutputStreamSlowMultibyteWrite")
              public void write(int b) {}
            }

            final class TestClass extends BaseStream {}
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

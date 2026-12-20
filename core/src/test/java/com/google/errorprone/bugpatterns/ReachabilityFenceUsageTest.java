/*
 * Copyright 2017 The Error Prone Authors.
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

/// [ReachabilityFenceUsage]Test
@RunWith(JUnit4.class)
public final class ReachabilityFenceUsageTest {

  private final CompilationTestHelper compilationTestHelper =
      CompilationTestHelper.newInstance(ReachabilityFenceUsage.class, getClass());

  @Test
  public void positive() {
    compilationTestHelper
        .addSourceLines(
            "Test.java",
            """
            import java.lang.ref.Reference;

            class Test {
              public void run() {
                // BUG: Diagnostic contains:
                Reference.reachabilityFence(this);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void positive_try() {
    compilationTestHelper
        .addSourceLines(
            "Test.java",
            """
            import java.lang.ref.Reference;

            class Test {
              public void run() {
                try {
                  // BUG: Diagnostic contains:
                  Reference.reachabilityFence(this);
                } catch (Exception e) {
                }
              }
            }
            """)
        .doTest();
  }

  @Test
  public void negative() {
    compilationTestHelper
        .addSourceLines(
            "Test.java",
            """
            import java.lang.ref.Reference;

            class Test {
              public void run() {
                try {
                } finally {
                  Reference.reachabilityFence(this);
                }
              }
            }
            """)
        .doTest();
  }

  @Test
  public void positive_customStatic() {
    compilationTestHelper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              static void reachabilityFence(Object o) {}

              public void run() {
                // BUG: Diagnostic contains:
                reachabilityFence(this);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void positive_customInstance() {
    compilationTestHelper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              void reachabilityFence() {}

              public void run() {
                // BUG: Diagnostic contains:
                reachabilityFence();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void negative_customInFinally() {
    compilationTestHelper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              static void reachabilityFence(Object o) {}

              void reachabilityFence() {}

              public void run() {
                try {
                } finally {
                  reachabilityFence(this);
                  reachabilityFence();
                }
              }
            }
            """)
        .doTest();
  }

  @Test
  public void negative_insideReachabilityFenceMethod() {
    compilationTestHelper
        .addSourceLines(
            "Test.java",
            """
            import java.lang.ref.Reference;

            class Test {
              static void reachabilityFence(Object o) {
                Reference.reachabilityFence(o);
              }

              void reachabilityFence() {
                reachabilityFence(this);
              }
            }
            """)
        .doTest();
  }
}

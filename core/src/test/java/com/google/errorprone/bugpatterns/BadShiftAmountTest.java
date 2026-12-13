/*
 * Copyright 2012 The Error Prone Authors.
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

import com.google.errorprone.BugCheckerRefactoringTestHelper;
import com.google.errorprone.CompilationTestHelper;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

/// @author Bill Pugh (bill.pugh@gmail.com)
@RunWith(JUnit4.class)
public class BadShiftAmountTest {

  private final CompilationTestHelper compilationHelper =
      CompilationTestHelper.newInstance(BadShiftAmount.class, getClass());

  private final BugCheckerRefactoringTestHelper refactoringHelper =
      BugCheckerRefactoringTestHelper.newInstance(BadShiftAmount.class, getClass());

  @Test
  public void positiveCase() {
    compilationHelper
        .addSourceLines(
            "BadShiftAmountPositiveCases.java",
            """
            package com.google.errorprone.bugpatterns.testdata;

            /**
             * @author Bill Pugh (bill.pugh@gmail.com)
             */
            public class BadShiftAmountPositiveCases {

              public void foo() {
                int x = 0;
                long result = 0;

                // BUG: Diagnostic contains: (long) x >> 32
                result += x >> 32;
                // BUG: Diagnostic contains: (long) x << 32
                result += x << 32;
                // BUG: Diagnostic contains: (long) x >>> 32
                result += x >>> 32;
                // BUG: Diagnostic contains: (long) x >> 40
                result += x >> 40;
                // BUG: Diagnostic contains: (long) (x & 255) >> 40
                result += (x & 255) >> 40;

                // BUG: Diagnostic contains: 1L << 48
                result += 1 << 48;

                // BUG: Diagnostic contains: x >> 4
                result += x >> 100;
                // BUG: Diagnostic contains: x >> 31
                result += x >> -1;

                byte b = 0;
                char c = 'a';

                // BUG: Diagnostic contains: (long) b >> 32
                result += b >> 32;
                // BUG: Diagnostic contains: (long) b << 32
                result += b << 32;
                // BUG: Diagnostic contains: (long) c >> 32
                result += c >> 32;
                // BUG: Diagnostic contains: (long) c >>> 32
                result += c >>> 32;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void negativeCase() {
    compilationHelper
        .addSourceLines(
            "BadShiftAmountNegativeCases.java",
            """
            package com.google.errorprone.bugpatterns.testdata;

            /**
             * @author Bill Pugh (bill.pugh@gmail.com)
             */
            public class BadShiftAmountNegativeCases {

              public void foo() {
                int x = 0;
                long result = 0;

                result += (long) x >> 3;
                result += x << 3;
                result += x >>> 3;
                result += (long) (x & 0xff) >> 40;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void constantExpressions() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              private static final int BITS = 32;
              private static final int HUNDRED = 100;
              private static final int ONE = 1;
              private static final long LONG_BITS = 32L;
              private static final long HUGE = 1L << 32;

              long foo(int x) {
                long result = 0;
                result += x << BITS;
                result += 1 << BITS;
                result += x >> Integer.SIZE;
                result += x >>> (16 + 16);
                result += x >> HUNDRED;
                result += x >> -ONE;
                result += x << LONG_BITS;
                result += x << HUGE;
                return result;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              private static final int BITS = 32;
              private static final int HUNDRED = 100;
              private static final int ONE = 1;
              private static final long LONG_BITS = 32L;
              private static final long HUGE = 1L << 32;

              long foo(int x) {
                long result = 0;
                result += (long) x << BITS;
                result += 1L << BITS;
                result += (long) x >> Integer.SIZE;
                result += (long) x >>> (16 + 16);
                result += x >> 4;
                result += x >> 31;
                result += (long) x << LONG_BITS;
                result += x << 0;
                return result;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void constantExpressions_negative() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              private static final int IN_RANGE = 31;
              private static final int BITS = 32;

              long foo(int x, int nonConst) {
                long result = 0;
                result += x << IN_RANGE;
                result += x >> (16 + 15);
                result += x << nonConst;
                result += (long) x << BITS;
                return result;
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void checkConstantExpressionsDisabled() {
    compilationHelper
        .setArgs("-XepOpt:BadShiftAmount:CheckConstantExpressions=false")
        .addSourceLines(
            "Test.java",
            """
            class Test {
              private static final int BITS = 32;

              long foo(int x) {
                long result = 0;
                // BUG: Diagnostic contains: (long) x << 32
                result += x << 32;
                result += x << BITS;
                return result;
              }
            }
            """)
        .doTest();
  }
}

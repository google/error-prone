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
public final class EqualsUnrelatedTypeTest {
  private final CompilationTestHelper helper =
      CompilationTestHelper.newInstance(EqualsUnrelatedType.class, getClass());

  @Test
  public void siblingClassGuard() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Colour {
              @Override
              public boolean equals(Object other) {
                return other instanceof Colour;
              }
            }

            class Hsl extends Colour {}

            class Hwb extends Colour {
              private int whiteness;

              @Override
              public boolean equals(Object other) {
                if (!super.equals(other)) {
                  return false;
                }
                // BUG: Diagnostic contains: unrelated class
                if (!(other instanceof Hsl)) {
                  return false;
                }
                return whiteness == ((Hwb) other).whiteness;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void bindingPatternOnParenthesisedParameter() {
    helper
        .addSourceLines(
            "Test.java",
            """
            record Receipt(int amount) {}

            record Invoice(int amount) {
              @Override
              public boolean equals(Object other) {
                // BUG: Diagnostic contains: unrelated class Receipt
                return (other) instanceof Receipt receipt && amount == receipt.amount();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void recordPattern() {
    helper
        .addSourceLines(
            "Test.java",
            """
            record Receipt(int amount) {}

            record Invoice(int amount) {
              @Override
              public boolean equals(Object other) {
                // BUG: Diagnostic contains: unrelated class Receipt
                return other instanceof Receipt(int otherAmount) && amount == otherAmount;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void relatedClassesAndInterfaces() {
    helper
        .addSourceLines(
            "Test.java",
            """
            interface ColourLike {}

            class Colour implements ColourLike {
              @Override
              public boolean equals(Object other) {
                return other instanceof Colour
                    || other instanceof Hwb
                    || other instanceof ColourLike;
              }
            }

            class Hwb extends Colour {
              @Override
              public boolean equals(Object other) {
                return other instanceof Colour;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void otherOperandsAndEnclosingScopes() {
    helper
        .addSourceLines(
            "Test.java",
            """
            import java.util.function.BooleanSupplier;

            class Test {
              private Object value;

              @Override
              public boolean equals(Object other) {
                class Helper {
                  final boolean stringArgument = other instanceof String;
                }
                BooleanSupplier check = () -> other instanceof String;
                return value instanceof String
                    && new Helper().stringArgument
                    && check.getAsBoolean();
              }

              public boolean matches(Object other) {
                return other instanceof String;
              }
            }
            """)
        .doTest();
  }
}

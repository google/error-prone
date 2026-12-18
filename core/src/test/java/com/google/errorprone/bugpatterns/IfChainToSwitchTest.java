/*
 * Copyright 2025 The Error Prone Authors.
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
import static com.google.common.truth.TruthJUnit.assume;

import com.google.errorprone.BugCheckerRefactoringTestHelper;
import com.google.errorprone.CompilationTestHelper;
import com.google.errorprone.fixes.Fix;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

/// Tests for [IfChainToSwitch].
@RunWith(JUnit4.class)
public final class IfChainToSwitchTest {
  private static final String SUIT =
      """
      enum Suit {
        HEART,
        SPADE,
        DIAMOND,
        CLUB
      };
      """;
  private static final String ENABLE_MAIN = "-XepOpt:IfChainToSwitch:EnableMain";
  private static final String DISABLE_SAFE = "-XepOpt:IfChainToSwitch:EnableSafe=false";
  private static final String ENABLE_SAFE = "-XepOpt:IfChainToSwitch:EnableSafe";
  private static final String ENABLE_SAFE_TRUE = "-XepOpt:IfChainToSwitch:EnableSafe=true";
  private static final String MIN_CHAIN_LENGTH_3 = "-XepOpt:IfChainToSwitch:MinChainLength=3";
  private final CompilationTestHelper helper =
      CompilationTestHelper.newInstance(IfChainToSwitch.class, getClass())
          .addSourceLines("Suit.java", SUIT);
  private final BugCheckerRefactoringTestHelper refactoringHelper =
      BugCheckerRefactoringTestHelper.newInstance(IfChainToSwitch.class, getClass())
          .addInputLines("Suit.java", SUIT)
          .expectUnchanged();

  @Test
  public void ifChain_nameInvariance_error() {
    // Different ways of referencing the same symbol should not matter
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              private Object suit;

              public void foo(Suit s) {
                this.suit = s;
                System.out.println("yo");
                if (this./* hi */ suit instanceof String) {
                  System.out.println("It's a string!");
                } else if (suit instanceof Number) {
                  System.out.println("It's a number!");
                } else if (suit instanceof Suit) {
                  System.out.println("It's a Suit!");
                } else if (this./* hello */ suit == null) {
                  System.out.println("It's null!");
                } else throw new AssertionError();
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
                """
                class Test {
                  private Object suit;

                  public void foo(Suit s) {
                    this.suit = s;
                    System.out.println("yo");
                    switch (suit) {
                      case String unused ->
                          /* hi */
                          System.out.println("It's a string!");
                      case Number unused -> System.out.println("It's a number!");
                      case Suit unused -> System.out.println("It's a Suit!");
                      case null ->
                          /* hello */
                          System.out.println("It's null!");
                      default -> throw new AssertionError();
                    }
                  }
                }
                """))
        .allowFormattingErrors()
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_doubleNull_noError() {
    // Switches cannot contain duplicate `case null` clauses
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              private Object suit;

              public void foo(Suit s) {
                this.suit = s;
                System.out.println("yo");
                if (this./* hi */ suit instanceof String) {
                  System.out.println("It's a string!");
                } else if (suit == null) {
                  System.out.println("It's null 1!");
                } else if (suit instanceof Number) {
                  System.out.println("It's a number!");
                } else if (suit instanceof Suit) {
                  System.out.println("It's a Suit!");
                } else if (this.suit == null) {
                  System.out.println("It's null 2!");
                } else throw new AssertionError();
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_removesTrailing_error() {
    // Removal of unreachable code after the final branch
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              private Object suit;

              public void foo(Suit s) {
                this.suit = s;
                System.out.println("yo");
                if (this.suit instanceof String) {
                  throw new RuntimeException("It's a string!");
                } else if (suit instanceof Number) {
                  return;
                } else if (suit instanceof Object) {
                  throw new RuntimeException("It's an object!");
                } else if (suit == null) {
                  throw new RuntimeException("It's null!");
                }
                // Farewell to this comment
                System.out.println("Delete me");
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
                """
                class Test {
                  private Object suit;

                  public void foo(Suit s) {
                    this.suit = s;
                    System.out.println("yo");
                    switch (suit) {
                      case String unused -> throw new RuntimeException("It's a string!");
                      case Number unused -> {
                        return;
                      }
                      case Object unused -> throw new RuntimeException("It's an object!");
                      case null -> throw new RuntimeException("It's null!");
                    }
                  }
                }
                """))
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_removesTrailingButKeepsInterestingComments_error() {
    // Interesting comments should be preserved
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              private Object suit;

              public void foo(Suit s) {
                this.suit = s;
                System.out.println("yo");
                if (this.suit instanceof String) {
                  throw new RuntimeException("It's a string!");
                } else if (suit instanceof Number) {
                  return;
                } else if (suit instanceof Object) {
                  throw new RuntimeException("It's an object!");
                } else if (suit == null) {
                  throw new RuntimeException("It's null!");
                }
                // LINT.Something(...)

                System.out.println("Delete me");
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
                """
                class Test {
                  private Object suit;

                  public void foo(Suit s) {
                    this.suit = s;
                    System.out.println("yo");
                    switch (suit) {
                      case String unused -> throw new RuntimeException("It's a string!");
                      case Number unused -> {
                        return;
                      }
                      case Object unused -> throw new RuntimeException("It's an object!");
                      case null -> throw new RuntimeException("It's null!");
                    }
                    // LINT.Something(...)

                  }
                }
                """))
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_booleanSwitch_noError() {
    // Boolean switch is not supported by this tool
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Boolean b = s == null;
                if (b == true) {
                  System.out.println("It's true");
                } else if (b == false) {
                  System.out.println("It's false");
                } else if (b instanceof Boolean boo) {
                  throw new RuntimeException("It's a boolean that's neither true nor false");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_longSwitch_noError() {
    // Switch on long is not supported by this tool
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                long l = s == null ? 1 : 2;
                if (l == 23l) {
                  System.out.println("It's 23");
                } else if (l == 45l) {
                  System.out.println("It's 45");
                } else if (l == 67l) {
                  System.out.println("It's neither 23 nor 45");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_longSwitchExpression_noError() {
    // Similar to ifChain_longSwitch_noError, but constants are ints instead of longs
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                long l = s == null ? 1 : 2;
                if (l == 23) {
                  System.out.println("It's 23");
                } else if (l == 45) {
                  System.out.println("It's 45");
                } else if (l == 67) {
                  System.out.println("It's 67");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_intSwitch_error() {
    // Switch on int is supported
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                int i = s == null ? 1 : 2;
                if (i == 23) {
                  System.out.println("It's 23");
                } else if (i == 45) {
                  System.out.println("It's 45");
                } else if (i == 67) {
                  System.out.println("It's 67");
                } else {
                  System.out.println("None of the above");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                int i = s == null ? 1 : 2;
                switch (i) {
                  case 23 -> System.out.println("It's 23");
                  case 45 -> System.out.println("It's 45");
                  case 67 -> System.out.println("It's 67");
                  default -> System.out.println("None of the above");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_dontAlwaysPullUp_error() {
    // Pull up should not occur if it would result in a conflict
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Object suit = s;
                System.out.println("yo");
                if (suit instanceof String) {
                  System.out.println("It's a string!");
                } else if (suit instanceof Number) {
                  System.out.println("It's a number!");
                } else if (suit instanceof Suit) {
                  System.out.println("It's a Suit!");
                } else if (suit instanceof Object o) {
                  System.out.println("It's an object!");
                }
                throw new AssertionError();
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
                """
                class Test {
                  public void foo(Suit s) {
                    Object suit = s;
                    System.out.println("yo");
                    switch (suit) {
                      case String unused -> System.out.println("It's a string!");
                      case Number unused -> System.out.println("It's a number!");
                      case Suit unused -> System.out.println("It's a Suit!");
                      case Object o -> System.out.println("It's an object!");
                    }
                    throw new AssertionError();
                  }
                }
                """))
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_dontAlwaysPullUpSafe_error() {
    // Pull up should not occur if it would result in a conflict
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Object suit = s;
                System.out.println("yo");
                if (suit instanceof String) {
                  System.out.println("It's a string!");
                } else if (suit instanceof Number) {
                  System.out.println("It's a number!");
                } else if (suit instanceof Suit) {
                  System.out.println("It's a Suit!");
                } else if (suit instanceof Object o) {
                  System.out.println("It's an object!");
                }
                throw new AssertionError();
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
                """
                class Test {
                  public void foo(Suit s) {
                    Object suit = s;
                    System.out.println("yo");
                    switch (suit) {
                      case String unused -> System.out.println("It's a string!");
                      case Number unused -> System.out.println("It's a number!");
                      case Suit unused -> System.out.println("It's a Suit!");
                      case Object o -> System.out.println("It's an object!");
                      case null -> {}
                    }
                    throw new AssertionError();
                  }
                }
                """))
        .setArgs(ENABLE_MAIN, ENABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_nonexhausivePattern_noError() {
    // Pulling up the throw would change semantics
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              private Object suit;

              public void foo(Suit s) {
                this.suit = null;
                System.out.println("yo");
                if (this.suit instanceof String) {
                  System.out.println("It's a string!");
                } else if (suit instanceof Number) {
                  System.out.println("It's a number!");
                } else if (suit instanceof Suit) {
                  System.out.println("It's a Suit!");
                }
                throw new AssertionError();
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_twoLinesAfterDefault_error() {
    // Convert but don't delete following lines if they remain reachable
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              private Object suit;

              public void foo(Suit s) {
                this.suit = s;
                System.out.println("yo");
                if (this.suit instanceof String) {
                  System.out.println("It's a string!");
                } else if (suit instanceof Number) {
                  System.out.println("It's a number!");
                } else if (suit instanceof Object) {
                  System.out.println("It's an object!");
                } else if (suit == null) {
                  System.out.println("It's null!");
                }
                System.out.println("Don't delete me!");
                System.out.println("Don't delete me either!");
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
                """
                class Test {
                  private Object suit;

                  public void foo(Suit s) {
                    this.suit = s;
                    System.out.println("yo");
                    switch (suit) {
                      case String unused -> System.out.println("It's a string!");
                      case Number unused -> System.out.println("It's a number!");
                      case Object unused -> System.out.println("It's an object!");
                      case null -> System.out.println("It's null!");
                    }
                    System.out.println("Don't delete me!");
                    System.out.println("Don't delete me either!");
                  }
                }
                """))
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_bindingPatternTree_error() {
    // Note `instanceof Number n`, otherwise same as ifChain_twoLinesAfterDefault_error
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              private Object suit;

              public void foo(Suit s) {
                this.suit = s;
                System.out.println("yo");
                if (this.suit instanceof String) {
                  System.out.println("It's a string!");
                } else if (suit instanceof Number n) {
                  System.out.println("It's a number!");
                } else if (suit instanceof Object) {
                  System.out.println("It's an object!");
                }
                System.out.println("Don't delete me!");
                System.out.println("Don't delete me either!");
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
                """
                class Test {
                  private Object suit;

                  public void foo(Suit s) {
                    this.suit = s;
                    System.out.println("yo");
                    switch (suit) {
                      case String unused -> System.out.println("It's a string!");
                      case Number n -> System.out.println("It's a number!");
                      case Object unused -> System.out.println("It's an object!");
                    }
                    System.out.println("Don't delete me!");
                    System.out.println("Don't delete me either!");
                  }
                }
                """))
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_bindingPatternTreeSafe_error() {
    // Note `instanceof Number n`, otherwise same as ifChain_twoLinesAfterDefault_error
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              private Object suit;

              public void foo(Suit s) {
                this.suit = s;
                System.out.println("yo");
                if (this.suit instanceof String) {
                  System.out.println("It's a string!");
                } else if (suit instanceof Number n) {
                  System.out.println("It's a number!");
                } else if (suit instanceof Object) {
                  System.out.println("It's an object!");
                }
                System.out.println("Don't delete me!");
                System.out.println("Don't delete me either!");
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
                """
                class Test {
                  private Object suit;

                  public void foo(Suit s) {
                    this.suit = s;
                    System.out.println("yo");
                    switch (suit) {
                      case String unused -> System.out.println("It's a string!");
                      case Number n -> System.out.println("It's a number!");
                      case Object unused -> System.out.println("It's an object!");
                      case null -> {}
                    }
                    System.out.println("Don't delete me!");
                    System.out.println("Don't delete me either!");
                  }
                }
                """))
        .setArgs(ENABLE_MAIN, ENABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_removesParens_error() {
    // Removes redundant parens around if condition
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Object suit = s;
                System.out.println("yo");
                if (suit instanceof String) {
                  System.out.println("It's a string!");
                } else if ((suit instanceof Number)) {
                  System.out.println("It's a number!");
                } else if (suit instanceof Suit) {
                  System.out.println("It's a Suit!");
                } else throw new AssertionError();
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
                """
                class Test {
                  public void foo(Suit s) {
                    Object suit = s;
                    System.out.println("yo");
                    switch (suit) {
                      case String unused -> System.out.println("It's a string!");
                      case Number unused -> System.out.println("It's a number!");
                      case Suit unused -> System.out.println("It's a Suit!");
                      default -> throw new AssertionError();
                    }
                  }
                }
                """))
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_removesParensSafe_error() {
    // Removes redundant parens around if condition
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Object suit = s;
                System.out.println("yo");
                if (suit instanceof String) {
                  System.out.println("It's a string!");
                } else if ((suit instanceof Number)) {
                  System.out.println("It's a number!");
                } else if (suit instanceof Suit) {
                  System.out.println("It's a Suit!");
                } else throw new AssertionError();
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
                """
                class Test {
                  public void foo(Suit s) {
                    Object suit = s;
                    System.out.println("yo");
                    switch (suit) {
                      case String unused -> System.out.println("It's a string!");
                      case Number unused -> System.out.println("It's a number!");
                      case Suit unused -> System.out.println("It's a Suit!");
                      case null, default -> throw new AssertionError();
                    }
                  }
                }
                """))
        .setArgs(ENABLE_MAIN, ENABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_equality_error() {
    // Enum equality
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Object suit = s;
                System.out.println("yo");
                if (suit instanceof String) {
                  System.out.println("It's a string!");
                } else if (suit == Suit.DIAMOND) {
                  System.out.println("It's a diamond!");
                } else if ((suit instanceof Number)) {
                  System.out.println("It's a number!");
                } else if (suit instanceof Suit) {
                  System.out.println("It's a Suit!");
                } else throw new AssertionError();
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
                """
                class Test {
                  public void foo(Suit s) {
                    Object suit = s;
                    System.out.println("yo");
                    switch (suit) {
                      case String unused -> System.out.println("It's a string!");
                      case Suit.DIAMOND -> System.out.println("It's a diamond!");
                      case Number unused -> System.out.println("It's a number!");
                      case Suit unused -> System.out.println("It's a Suit!");
                      default -> throw new AssertionError();
                    }
                  }
                }
                """))
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_equalitySafe_error() {
    // Enum equality
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Object suit = s;
                System.out.println("yo");
                if (suit instanceof String) {
                  System.out.println("It's a string!");
                } else if (suit == Suit.DIAMOND) {
                  System.out.println("It's a diamond!");
                } else if ((suit instanceof Number)) {
                  System.out.println("It's a number!");
                } else if (suit instanceof Suit) {
                  System.out.println("It's a Suit!");
                } else throw new AssertionError();
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
                """
                class Test {
                  public void foo(Suit s) {
                    Object suit = s;
                    System.out.println("yo");
                    switch (suit) {
                      case String unused -> System.out.println("It's a string!");
                      case Suit.DIAMOND -> System.out.println("It's a diamond!");
                      case Number unused -> System.out.println("It's a number!");
                      case Suit unused -> System.out.println("It's a Suit!");
                      case null, default -> throw new AssertionError();
                    }
                  }
                }
                """))
        .setArgs(ENABLE_MAIN, ENABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_exhaustiveEnum_error() {
    // Enum equality
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit suit) {
                if (suit == Suit.CLUB) {
                  System.out.println("It's a club!");
                } else if (suit == Suit.DIAMOND) {
                  System.out.println("It's a diamond!");
                } else if ((suit == Suit.HEART)) {
                  System.out.println("It's a heart!");
                } else { // c1
                  {
                    System.out.println("It's a diamond!");
                  }
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit suit) {
                switch (suit) {
                  case Suit.CLUB -> System.out.println("It's a club!");
                  case Suit.DIAMOND -> System.out.println("It's a diamond!");
                  case Suit.HEART -> System.out.println("It's a heart!");
                  default ->
                      // c1
                      System.out.println("It's a diamond!");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_exhaustiveEnumSafe_error() {
    // Enum equality
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit suit) {
                if (suit == Suit.CLUB) {
                  System.out.println("It's a club!");
                } else if (suit == Suit.DIAMOND) {
                  System.out.println("It's a diamond!");
                } else if ((suit == Suit.HEART)) {
                  System.out.println("It's a heart!");
                } else { // c1
                  {
                    System.out.println("It's a diamond!");
                  }
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit suit) {
                switch (suit) {
                  case Suit.CLUB -> System.out.println("It's a club!");
                  case Suit.DIAMOND -> System.out.println("It's a diamond!");
                  case Suit.HEART -> System.out.println("It's a heart!");
                  case null, default ->
                      // c1
                      System.out.println("It's a diamond!");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, ENABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_equalityNull_error() {
    // Equality with null
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Object suit = s;
                System.out.println("yo");
                if (suit instanceof String) {
                  System.out.println("It's a string!");
                } else if (suit == null) {
                  System.out.println("It's a diamond!");
                } else if ((suit instanceof Number)) {
                  System.out.println("It's a number!");
                } else if (suit instanceof Suit) {
                  System.out.println("It's a Suit!");
                } else throw new AssertionError();
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
                """
                class Test {
                  public void foo(Suit s) {
                    Object suit = s;
                    System.out.println("yo");
                    switch (suit) {
                      case String unused -> System.out.println("It's a string!");
                      case Number unused -> System.out.println("It's a number!");
                      case Suit unused -> System.out.println("It's a Suit!");
                      case null -> System.out.println("It's a diamond!");
                      default -> throw new AssertionError();
                    }
                  }
                }
                """))
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_equalityNullAndNoExplicitDefault_error() {
    // Equality with null, and default must be synthesized
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Integer i = s == null ? 1 : 2;
                if (i == 1) {
                  System.out.println("s is null");
                } else if (i == null) {
                  System.out.println("a mystery");
                } else if (i == 2) {
                  System.out.println("s is non-null");
                } else if (i == 3) {
                  System.out.println("another mystery");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Integer i = s == null ? 1 : 2;
                switch (i) {
                  case 1 -> System.out.println("s is null");
                  case null -> System.out.println("a mystery");
                  case 2 -> System.out.println("s is non-null");
                  case 3 -> System.out.println("another mystery");
                  default -> {}
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_hashCode_noError() {
    // Switch on the result of a method; here `hashCode`.
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Object suit = s;
                Object suit2 = s;
                System.out.println("yo");
                if (suit.hashCode() == 213) {
                  System.out.println("It's a string!");
                } else if (suit.hashCode() == 456) {
                  System.out.println("It's a diamond!");
                } else if (suit.hashCode() == 789) {
                  System.out.println("It's a diamond!");
                }
                System.out.println("Don't delete me!");
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Object suit = s;
                Object suit2 = s;
                System.out.println("yo");
                switch (suit.hashCode()) {
                  case 213 -> System.out.println("It's a string!");
                  case 456 -> System.out.println("It's a diamond!");
                  case 789 -> System.out.println("It's a diamond!");
                  default -> {}
                }
                System.out.println("Don't delete me!");
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_returnPullUp_error() {
    // The last case can complete normally, so the return cannot be pulled up.
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit s) {
                int i = s == null ? 1 : 2;
                if (i == 1) {
                  return 1;
                } else if (i == 2) {
                  return 2;
                } else if (i == 3) {
                  if (i > 33) {
                    return 33;
                  }
                }
                return -1;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit s) {
                int i = s == null ? 1 : 2;
                switch (i) {
                  case 1 -> {
                    return 1;
                  }
                  case 2 -> {
                    return 2;
                  }
                  case 3 -> {
                    if (i > 33) {
                      return 33;
                    }
                  }
                  default -> {}
                }
                return -1;
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_proto_error() {
    // Switch on the result of a method; here a proto getter.
    helper
        .addSourceLines(
            "com/google/protobuf/GeneratedMessage.java",
            """
            package com.google.protobuf;

            public class GeneratedMessage {}
            """)
        .addSourceLines(
            "Proto.java",
            """
            public abstract class Proto extends com.google.protobuf.GeneratedMessage {
              public abstract Integer getMessage();
            }
            """)
        .addSourceLines(
            "Test.java",
            """
            class Test {
              boolean g(Proto proto, Suit s) {
                Object suit = s;
                Object suit2 = s;
                System.out.println("yo");
                // BUG: Diagnostic contains:
                if (proto.getMessage() == 1) {
                  System.out.println("It's red");
                } else if (proto.getMessage() == 2) {
                  System.out.println("It's yellow");
                } else if (proto.getMessage() == 3) {
                  System.out.println("It's red");
                } else throw new AssertionError();
                return true;
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_protoLongCaseConstant_noError() {
    // Although switching on an Integer is supported, one of the constants is 2l, which is a long,
    // which is not assignable to an Integer.
    helper
        .addSourceLines(
            "com/google/protobuf/GeneratedMessage.java",
            """
            package com.google.protobuf;

            public class GeneratedMessage {}
            """)
        .addSourceLines(
            "Proto.java",
            """
            public abstract class Proto extends com.google.protobuf.GeneratedMessage {
              public abstract Integer getMessage();
            }
            """)
        .addSourceLines(
            "Test.java",
            """
            class Test {
              boolean g(Proto proto, Suit s) {
                Object suit = s;
                Object suit2 = s;
                System.out.println("yo");
                if (proto.getMessage() == 1) {
                  System.out.println("It's red");
                } else if (proto.getMessage() == 2l) {
                  System.out.println("It's yellow");
                } else if (proto.getMessage() == 3) {
                  System.out.println("It's red");
                } else throw new AssertionError();
                return true;
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_protoLong_noError() {
    // Switching on a long is not supported
    helper
        .addSourceLines(
            "com/google/protobuf/GeneratedMessage.java",
            """
            package com.google.protobuf;

            public class GeneratedMessage {}
            """)
        .addSourceLines(
            "Proto.java",
            """
            public abstract class Proto extends com.google.protobuf.GeneratedMessage {
              public abstract Long getMessage();
            }
            """)
        .addSourceLines(
            "Test.java",
            """
            class Test {
              boolean g(Proto proto, Suit s) {
                Object suit = s;
                Object suit2 = s;
                System.out.println("yo");
                if (proto.getMessage() == 1l) {
                  System.out.println("It's red");
                } else if (proto.getMessage() == 2l) {
                  System.out.println("It's yellow");
                } else if (proto.getMessage() == 3l) {
                  System.out.println("It's red");
                } else throw new AssertionError();
                return true;
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_string_noError() {
    // Comparing strings with == is probably not what is intended
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit suit) {
                String s = suit == null ? "null" : "nonnull";
                if (s == "null") {
                  System.out.println("iffy way to compare strings");
                } else if (s == "nonnull") {
                  System.out.println("also this");
                } else if (s == "something else") {
                  System.out.println("unlikely");
                } else {
                  System.out.println("Probably landing here");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_legalDuplicate_error() {
    // Although the guard effectively duplicates the diamond constant case, this construction is
    // legal
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                if (s == Suit.DIAMOND) {
                  System.out.println("Diamond");
                } else if (s instanceof Suit r) {
                  System.out.println("It's some black suit");
                } else if (s == Suit.HEART) {
                  System.out.println("Heart");
                } else if (s instanceof Suit ss && ss == Suit.DIAMOND) {
                  System.out.println("Technically allowed");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
                """
                class Test {
                  public void foo(Suit s) {
                    switch (s) {
                      case Suit.DIAMOND -> System.out.println("Diamond");
                      case Suit.HEART -> System.out.println("Heart");
                      case Suit ss when ss == Suit.DIAMOND -> System.out.println("Technically allowed");
                      case Suit r -> System.out.println("It's some black suit");
                    }
                  }
                }
                """))
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_legalDuplicateSafe_noError() {
    // Cannot reorder cases to fix dominance when safe mode is enabled
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                if (s == Suit.DIAMOND) {
                  System.out.println("Diamond");
                } else if (s instanceof Suit r) {
                  System.out.println("It's some black suit");
                } else if (s == Suit.HEART) {
                  System.out.println("Heart");
                } else if (s instanceof Suit ss && ss == Suit.DIAMOND) {
                  System.out.println("Technically allowed");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, ENABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_dupePattern_noError() {
    // Duplicate unguarded pattern with `Suit`
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Object o = s;
                if (o == Suit.DIAMOND) {
                  System.out.println("Diamond");
                } else if (o instanceof Suit r) {
                  System.out.println("It's some black suit");
                } else if (Suit.HEART == o) {
                  System.out.println("Hearts");
                } else if (o == Suit.SPADE) {
                  System.out.println("Spade");
                } else if (o instanceof Suit su && (true)) {
                  System.out.println("Dupe");
                } else {
                  System.out.println("Something else");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_duplicateUnguardedPattern_noError() {
    // Duplicate unguarded pattern with `Suit`.  Note that one has a pattern variable, but this does
    // not change the fact that they are duplicates.
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Object o = s;
                if (o == Suit.DIAMOND) {
                  System.out.println("Diamond");
                } else if (o instanceof Suit su) {
                  System.out.println("Dupe");
                } else if (o instanceof Suit r) {
                  System.out.println("It's some black suit");
                } else if (Suit.HEART == o) {
                  System.out.println("Hearts");
                } else if (o == Suit.SPADE) {
                  System.out.println("Spade");
                } else if (o instanceof Suit) {
                  System.out.println("Dupe");
                } else {
                  System.out.println("Something else");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_duplicateGuardedPattern_noError() {
    // Duplicate pattern with `Suit` and a guard
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Object o = s;
                if (o == Suit.DIAMOND) {
                  System.out.println("Diamond");
                } else if (o instanceof Suit su && (su != null)) {
                  System.out.println("Dupe");
                } else if (o instanceof Suit r) {
                  System.out.println("It's some black suit");
                } else if (Suit.HEART == o) {
                  System.out.println("Hearts");
                } else if (o == Suit.SPADE) {
                  System.out.println("Spade");
                } else if (o instanceof Suit su && (su != null)) {
                  System.out.println("Dupe");
                } else {
                  System.out.println("Something else");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
                """
                class Test {
                  public void foo(Suit s) {
                    Object o = s;
                    switch (o) {
                      case Suit.DIAMOND -> System.out.println("Diamond");
                      case Suit su when (su != null) -> System.out.println("Dupe");
                      case Suit.HEART -> System.out.println("Hearts");
                      case Suit.SPADE -> System.out.println("Spade");
                      case Suit su when (su != null) -> System.out.println("Dupe");
                      case Suit r -> System.out.println("It's some black suit");
                      default -> System.out.println("Something else");
                    }
                  }
                }
                """))
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_enumConstantViaExpressionReceiver_noError() {
    // `computeSuit().DIAMOND` evaluates `computeSuit()`, which a `case DIAMOND` label would not
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              static Suit computeSuit() {
                throw new AssertionError();
              }

              public void foo(Suit suit) {
                if (suit == Suit.CLUB) {
                  System.out.println("club");
                } else if (suit == computeSuit().DIAMOND) {
                  System.out.println("diamond");
                } else if (suit == Suit.HEART) {
                  System.out.println("heart");
                } else {
                  System.out.println("other");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_enumConstantBySimpleName_error() {
    // Enum constants referenced by their simple names (`RED`) are valid `case` labels
    refactoringHelper
        .addInputLines(
            "Color.java",
            """
            enum Color {
              RED,
              GREEN,
              BLUE,
              YELLOW;

              static void foo(Color c) {
                if (c == RED) {
                  System.out.println("red");
                } else if (c == GREEN) {
                  System.out.println("green");
                } else if (BLUE == c) {
                  System.out.println("blue");
                } else {
                  System.out.println("other");
                }
              }
            }
            """)
        .addOutputLines(
            "Color.java",
            """
            enum Color {
              RED,
              GREEN,
              BLUE,
              YELLOW;

              static void foo(Color c) {
                switch (c) {
                  case RED -> System.out.println("red");
                  case GREEN -> System.out.println("green");
                  case BLUE -> System.out.println("blue");
                  default -> System.out.println("other");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_dupeEnum_noError() {
    // Duplicate enum
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                if (s == Suit.DIAMOND) {
                  System.out.println("Diamond");
                } else if (s instanceof Suit r) {
                  System.out.println("It's some black suit");
                } else if (Suit.HEART == s) {
                  System.out.println("Hearts");
                } else if (Suit.DIAMOND == s) {
                  System.out.println("Uh oh, diamond again");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_loopContext_noError() {
    // Wrapping in a switch will change the meaning of the break
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                while (true) {
                  if (s == Suit.DIAMOND) {
                    System.out.println("Diamond");
                  } else if (s instanceof Suit r) {
                    System.out.println("It's some black suit");
                    break;
                  } else if (Suit.HEART == s) {
                    System.out.println("Hearts");
                  } else if (Suit.SPADE == s) {
                    System.out.println("Spade");
                  }
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_loopContextYieldOut_noError() {
    // Putting a switch in another switch would change the meaning of the `yield`
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                int q =
                    switch (s) {
                      default -> {
                        if (s == Suit.DIAMOND) {
                          throw new AssertionError("Diamond");
                        } else if (s instanceof Suit r) {
                          throw new AssertionError("Club");
                        } else if (Suit.HEART == s) {
                          throw new AssertionError("Heart");
                        } else if (Suit.SPADE == s) {
                          System.out.println("Spade");
                          yield 4;
                        }
                        throw new AssertionError();
                      }
                    };
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_loopContextYield_error() {
    // So long as the yield is internal to an if block, it's OK.
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                switch (s) {
                  default -> {
                    if (s == Suit.DIAMOND) {
                      throw new AssertionError("Diamond");
                    } else if (s instanceof Suit r) {
                      throw new AssertionError("Club");
                    } else if (Suit.HEART == s) {
                      throw new AssertionError("Heart");
                    } else if (Suit.SPADE == s) {
                      int x =
                          switch (s) {
                            case Suit.SPADE -> {
                              yield 1;
                            }
                            default -> throw new AssertionError("Default");
                          };
                      System.out.println("Spade " + x);
                    }
                  }
                }
                ;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                switch (s) {
                  default -> {
                    switch (s) {
                      case Suit.DIAMOND -> throw new AssertionError("Diamond");
                      case Suit.HEART -> throw new AssertionError("Heart");
                      case Suit.SPADE -> {
                        int x =
                            switch (s) {
                              case Suit.SPADE -> {
                                yield 1;
                              }
                              default -> throw new AssertionError("Default");
                            };
                        System.out.println("Spade " + x);
                      }
                      case Suit r -> throw new AssertionError("Club");
                    }
                  }
                }
                ;
              }
            }
            """)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_loopContextPullUp_noError() {
    // Can't pull up break into switch context
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                while (true) {
                  if (s == Suit.DIAMOND) {
                    System.out.println("Diamond");
                  } else if (s instanceof Suit r) {
                    System.out.println("It's some black suit");
                    break;
                  } else if (Suit.HEART == s) {
                    System.out.println("Hearts");
                  } else if (Suit.SPADE == s) {
                    System.out.println("Spade");
                  }
                  break;
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_loopContextHasBreakOut_noError() {
    // Can't break out from within if-chain
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                while (true) {
                  if (s == Suit.DIAMOND) {
                    System.out.println("Diamond");
                  } else if (s instanceof Suit r) {
                    System.out.println("It's some black suit");
                    break;
                  } else if (Suit.HEART == s) {
                    System.out.println("Hearts");
                  } else if (Suit.SPADE == s) {
                    System.out.println("Spade");
                  }
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_loopContextHasLabelledBreakOut_noError() {
    // Can't labelled break out from within if-chain
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                a:
                while (true) {
                  b:
                  if (s == Suit.DIAMOND) {
                    System.out.println("Diamond");
                  } else if (s instanceof Suit r) {
                    System.out.println("It's some black suit");
                    break b;
                  } else if (Suit.HEART == s) {
                    System.out.println("Hearts");
                  } else if (Suit.SPADE == s) {
                    System.out.println("Spade");
                  }
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_loopContextHasInternalBreak_error() {
    // As long as control is transferred inside the same if block, break is OK
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                while (true) {
                  if (s == Suit.DIAMOND) {
                    System.out.println("Diamond");
                  } else if (s instanceof Suit r) {
                    for (int i = 0; i < 10; i++) {
                      System.out.println("It's some black suit");
                      if (true) {
                        break;
                      }
                    }
                  } else if (Suit.HEART == s) {
                    System.out.println("Hearts");
                  } else if (Suit.SPADE == s) {
                    System.out.println("Spade");
                  }
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
                """
                class Test {
                  public void foo(Suit s) {
                    while (true) {
                      switch (s) {
                        case Suit.DIAMOND -> System.out.println("Diamond");
                        case Suit.HEART -> System.out.println("Hearts");
                        case Suit.SPADE -> System.out.println("Spade");
                        case Suit r -> {
                          for (int i = 0; i < 10; i++) {
                            System.out.println("It's some black suit");
                            if (true) {
                              break;
                            }
                          }
                        }
                      }
                    }
                  }
                }
                """))
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_loopContextHasInternalLabelledBreak_error() {
    // As long as control is transferred inside the same if block, break is OK
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                a:
                while (true) {
                  if (s == Suit.DIAMOND) {
                    System.out.println("Diamond");
                  } else if (s instanceof Suit r) {
                    b:
                    for (int i = 0; i < 10; i++) {
                      System.out.println("It's some black suit");
                      c:
                      for (int j = 0; j < 10; j++) {
                        if (true) {
                          break b;
                        }
                      }
                    }
                  } else if (Suit.HEART == s) {
                    System.out.println("Hearts");
                  } else if (Suit.SPADE == s) {
                    System.out.println("Spade");
                  }
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
                """
                class Test {
                  public void foo(Suit s) {
                    a:
                    while (true) {
                      switch (s) {
                        case Suit.DIAMOND -> System.out.println("Diamond");
                        case Suit.HEART -> System.out.println("Hearts");
                        case Suit.SPADE -> System.out.println("Spade");
                        case Suit r -> {
                          b:
                          for (int i = 0; i < 10; i++) {
                            System.out.println("It's some black suit");
                            c:
                            for (int j = 0; j < 10; j++) {
                              if (true) {
                                break b;
                              }
                            }
                          }
                        }
                      }
                    }
                  }
                }
                """))
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_dupeConstant_noError() {
    // Duplicate int constant
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Integer i = s == null ? 1 : 2;
                if (i == 1) {
                  System.out.println("1");
                } else if (i == 2) {
                  System.out.println("2");
                } else if (i instanceof Integer) {
                  System.out.println("Integer");
                } else if (1 == i) {
                  System.out.println("Uh oh, 1 again");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_record_noError() {
    // Don't attempt to convert record types (unsupported)
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {

              record Person(String name, int age) {}

              public void foo(Object o) {
                if (o instanceof Person(String name, int age)) {
                  System.out.println("generic person");
                } else if (o instanceof Person(String name, int age) && name.equals("alice") && age == 20) {
                  System.out.println("alice20");
                } else if (o instanceof Person(String name, int age) && name.equals("bob") && age == 21) {
                  System.out.println("bob21");
                } else if (o instanceof Object obj) {
                  System.out.println("make exhaustive");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_nonVarSubject_noError() {
    // Should not merely compare method name (e.g. `hashCode`)
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Object suit = s;
                Object suit2 = s;
                System.out.println("yo");
                if (suit.hashCode() == 13242) {
                  System.out.println("It's a string!");
                } else if (suit2.hashCode() == 23) {
                  System.out.println("Weird");
                } else throw new AssertionError();
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_equalityAlone_noError() {
    // Can't use guard with equality
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Object suit = s;
                System.out.println("yo");
                if (suit.hashCode() == 13242 && suit.hashCode() > 0) {
                  System.out.println("It's a string!");
                } else if (suit.hashCode() == 23) {
                  System.out.println("Weird");
                } else throw new AssertionError();
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_nested_error() {
    // Only report on the outermost if-chain
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.math.BigDecimal;
            import java.time.Duration;
            import java.time.Instant;
            import java.util.Date;
            import java.util.Optional;

            class Test {
              public void foo(Suit s) {
                Object[] parts = {s, s};
                for (Object o : parts) {
                  Optional<Integer> c = Optional.empty();
                  if (o instanceof Number) {
                    System.out.println("It's a number!");
                  }
                  if (o instanceof Number) {
                    if (o instanceof Integer) {
                      System.out.println("It's an integer!");
                    } else if (o instanceof Long) {
                      System.out.println("It's a long!");
                    } else if (o instanceof Double) {
                      System.out.println("It's a double!");
                    } else if (o instanceof Float) {
                      System.out.println("It's a float!");
                    } else if (o instanceof BigDecimal) {
                      System.out.println("It's a BigDecimal!");
                    } else {
                      throw new IllegalArgumentException("Weird number type");
                    }
                  } else if (o instanceof String) {
                    System.out.println("It's a string!");
                  } else if (o instanceof byte[]) {
                    System.out.println("It's a byte array!");
                  } else if (o instanceof int[][] ii) {
                    System.out.println("It's an int array array");
                  } else if (o instanceof Boolean) {
                    System.out.println("It's a Boolean!");
                  } else if (o == null) {
                    System.out.println("It's null!");
                  } else if (o instanceof Instant[][]) {
                    System.out.println("It's an Instant array array");
                  } else if (o instanceof Duration[] d) {
                    System.out.println("It's a Duration array");
                  } else if (o instanceof Date) {
                    System.out.println("It's a Date!");
                  } else {
                    throw new IllegalArgumentException("Some unexpected type");
                  }
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
                """
                import java.math.BigDecimal;
                import java.time.Duration;
                import java.time.Instant;
                import java.util.Date;
                import java.util.Optional;

                class Test {
                  public void foo(Suit s) {
                    Object[] parts = {s, s};
                    for (Object o : parts) {
                      Optional<Integer> c = Optional.empty();
                      if (o instanceof Number) {
                        System.out.println("It's a number!");
                      }
                      switch (o) {
                        case Number unused -> {
                          if (o instanceof Integer) {
                            System.out.println("It's an integer!");
                          } else if (o instanceof Long) {
                            System.out.println("It's a long!");
                          } else if (o instanceof Double) {
                            System.out.println("It's a double!");
                          } else if (o instanceof Float) {
                            System.out.println("It's a float!");
                          } else if (o instanceof BigDecimal) {
                            System.out.println("It's a BigDecimal!");
                          } else {
                            throw new IllegalArgumentException("Weird number type");
                          }
                        }
                        case String unused -> System.out.println("It's a string!");
                        case byte[] unused -> System.out.println("It's a byte array!");
                        case int[][] ii -> System.out.println("It's an int array array");
                        case Boolean unused -> System.out.println("It's a Boolean!");
                        case Instant[][] unused -> System.out.println("It's an Instant array array");
                        case Duration[] d -> System.out.println("It's a Duration array");
                        case Date unused -> System.out.println("It's a Date!");
                        case null -> System.out.println("It's null!");
                        default -> throw new IllegalArgumentException("Some unexpected type");
                      }
                    }
                  }
                }
                """))
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_elseBecomesDefault_error() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Object suit = s;
                if (suit instanceof String) {
                  System.out.println("It's a string!");
                } else if (suit == Suit.DIAMOND) {
                  System.out.println("It's a diamond!");
                } else if ((suit instanceof Number)) {
                  System.out.println("It's a number!");
                } else if (suit instanceof Suit) {
                  System.out.println("It's a Suit!");
                } else {
                  throw new AssertionError();
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
                """
                class Test {
                  public void foo(Suit s) {
                    Object suit = s;
                    switch (suit) {
                      case String unused -> System.out.println("It's a string!");
                      case Suit.DIAMOND -> System.out.println("It's a diamond!");
                      case Number unused -> System.out.println("It's a number!");
                      case Suit unused -> System.out.println("It's a Suit!");
                      default -> throw new AssertionError();
                    }
                  }
                }
                """))
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_elseBecomesDefaultSafe_error() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Object suit = s;
                if (suit instanceof String) {
                  System.out.println("It's a string!");
                } else if (suit == Suit.DIAMOND) {
                  System.out.println("It's a diamond!");
                } else if ((suit instanceof Number)) {
                  System.out.println("It's a number!");
                } else if (suit instanceof Suit) {
                  System.out.println("It's a Suit!");
                } else {
                  throw new AssertionError();
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
                """
                class Test {
                  public void foo(Suit s) {
                    Object suit = s;
                    switch (suit) {
                      case String unused -> System.out.println("It's a string!");
                      case Suit.DIAMOND -> System.out.println("It's a diamond!");
                      case Number unused -> System.out.println("It's a number!");
                      case Suit unused -> System.out.println("It's a Suit!");
                      case null, default -> throw new AssertionError();
                    }
                  }
                }
                """))
        .setArgs(ENABLE_MAIN, ENABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_commentHandling_error() {

    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Object suit = s;
                System.out.println("yo");
                // alpha
                /* beta */ if /* gamma */ (suit /* delta */ instanceof String /* epsilon */) {
                  // zeta
                  return;
                  /* eta */
                } /* nu */ else /* theta */ if (suit == /* iota */ Suit.DIAMOND) {
                  /* kappa */ {
                    return; // lambda
                  }
                } else if (((suit instanceof Number) /* tao */)) {
                  // Square
                  throw new NullPointerException(/* chi */ );
                } else if (suit /* omicron */ instanceof Suit /* pi */) {
                  /* mu */
                  return;
                  /* nu */
                }
                return;
                /* xi */
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
                """
                class Test {
                  public void foo(Suit s) {
                    Object suit = s;
                    System.out.println("yo");
                    // alpha
                    /* beta */ switch (suit) {
                      case String unused ->
                      /* gamma */
                      /* delta */
                      /* epsilon */
                      /* nu */
                      /* theta */
                      {
                        // zeta
                        return;
                        /* eta */
                      }
                      case Suit.DIAMOND ->
                      /* iota */
                      /* kappa */
                      {
                        return; // lambda
                      }
                      case Number unused ->
                          /* tao */
                          // Square
                          throw new NullPointerException(/* chi */ );
                      case Suit unused ->
                      /* omicron */
                      /* pi */
                      {
                        /* mu */
                        return;
                        /* nu */
                      }
                      default -> {
                        return;
                      }
                    }

                    /* xi */
                  }
                }
                """))
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_commentHandlingSafe_error() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Object suit = s;
                System.out.println("yo");
                // alpha
                /* beta */ if /* gamma */ (suit /* delta */ instanceof String /* epsilon */) {
                  // zeta
                  return;
                  /* eta */
                } /* nu */ else /* theta */ if (suit == /* iota */ Suit.DIAMOND) {
                  /* kappa */ {
                    return; // lambda
                  }
                } else if (((suit instanceof Number) /* tao */)) {
                  // Square
                  throw new NullPointerException(/* chi */ );
                } else if (suit /* omicron */ instanceof Suit /* pi */) {
                  /* mu */
                  return;
                  /* nu */
                }
                return;
                /* xi */
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
                """
                class Test {
                  public void foo(Suit s) {
                    Object suit = s;
                    System.out.println("yo");
                    // alpha
                    /* beta */ switch (suit) {
                      case String unused ->
                      /* gamma */
                      /* delta */
                      /* epsilon */
                      /* nu */
                      /* theta */
                      {
                        // zeta
                        return;
                        /* eta */
                      }
                      case Suit.DIAMOND ->
                      /* iota */
                      /* kappa */
                      {
                        return; // lambda
                      }
                      case Number unused ->
                          /* tao */
                          // Square
                          throw new NullPointerException(/* chi */ );
                      case Suit unused ->
                      /* omicron */
                      /* pi */
                      {
                        /* mu */
                        return;
                        /* nu */
                      }
                      case null, default -> {
                        return;
                      }
                    }

                    /* xi */
                  }
                }
                """))
        .setArgs(ENABLE_MAIN, ENABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_pullUp_error() {

    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Object suit = s;
                System.out.println("yo");
                if (suit instanceof String) {
                  return;
                } else if (suit == Suit.DIAMOND) {
                  return;
                } else if ((suit instanceof Number)) {
                  return;
                } else if (suit instanceof Suit) {
                  return;
                }
                return;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
                """
                class Test {
                  public void foo(Suit s) {
                    Object suit = s;
                    System.out.println("yo");
                    switch (suit) {
                      case String unused -> {
                        return;
                      }
                      case Suit.DIAMOND -> {
                        return;
                      }
                      case Number unused -> {
                        return;
                      }
                      case Suit unused -> {
                        return;
                      }
                      default -> {
                        return;
                      }
                    }
                  }
                }
                """))
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_pullUpCompoundStatement_error() {
    // Each trailing statement has more than one child node, so scanning it for `break`, `yield`,
    // and `if` combines child results rather than just passing one through.  In `foo`, the
    // assignment contains none of those, so it is pulled up.  In `bar`, the `break` is found in
    // the `try` block (combined with the empty resources) and must still be reported when later
    // combined with the empty catches and the `finally` block.  Pulling it up into `default ->`
    // would make the `break` exit the switch rather than the loop, so it stays put.
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              int x;

              public void foo(int a) {
                if (a == 1) {
                  return;
                } else if (a == 2) {
                  return;
                } else if (a == 3) {
                  return;
                }
                x = a;
              }

              public void bar(int a) {
                while (true) {
                  if (a == 1) {
                    return;
                  } else if (a == 2) {
                    return;
                  } else if (a == 3) {
                    return;
                  }
                  try {
                    break;
                  } finally {
                    x = a;
                  }
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              int x;

              public void foo(int a) {
                switch (a) {
                  case 1 -> {
                    return;
                  }
                  case 2 -> {
                    return;
                  }
                  case 3 -> {
                    return;
                  }
                  default -> x = a;
                }
              }

              public void bar(int a) {
                while (true) {
                  switch (a) {
                    case 1 -> {
                      return;
                    }
                    case 2 -> {
                      return;
                    }
                    case 3 -> {
                      return;
                    }
                    default -> {}
                  }
                  try {
                    break;
                  } finally {
                    x = a;
                  }
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_pullUpHasExplicitNullCheck_error() {

    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Object suit = s;
                System.out.println("yo");
                if (suit == Suit.SPADE) {
                  return;
                } else if (suit == Suit.DIAMOND) {
                  return;
                } else if (suit == Suit.HEART) {
                  return;
                } else if (suit == null) {
                  throw new NullPointerException();
                }
                return;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Object suit = s;
                System.out.println("yo");
                switch (suit) {
                  case Suit.SPADE -> {
                    return;
                  }
                  case Suit.DIAMOND -> {
                    return;
                  }
                  case Suit.HEART -> {
                    return;
                  }
                  case null -> throw new NullPointerException();
                  default -> {
                    return;
                  }
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_pullUpHasExplicitNullCheckSafe_error() {

    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Object suit = s;
                System.out.println("yo");
                if (suit == Suit.SPADE) {
                  return;
                } else if (suit == Suit.DIAMOND) {
                  return;
                } else if (suit == Suit.HEART) {
                  return;
                } else if (suit == null) {
                  throw new NullPointerException();
                }
                return;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Object suit = s;
                System.out.println("yo");
                switch (suit) {
                  case Suit.SPADE -> {
                    return;
                  }
                  case Suit.DIAMOND -> {
                    return;
                  }
                  case Suit.HEART -> {
                    return;
                  }
                  case null -> throw new NullPointerException();
                  default -> {
                    return;
                  }
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, ENABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_guardFalse_noError() {
    // A guard cannot be the literal `false`.
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Object suit = s;
                System.out.println("yo");
                if (suit == Suit.SPADE) {
                  return;
                } else if (suit == Suit.DIAMOND) {
                  return;
                } else if (suit == Suit.HEART) {
                  return;
                } else if (suit instanceof Suit su && (false)) {
                  throw new NullPointerException();
                }
                return;
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_guardConstantFalseExpression_noError() {
    // A guard cannot be a non-literal constant expression with value `false`.
    // TODO(b/381096427): IfChainToSwitch only rejects literal `false` guards, so it emits an
    // invalid `switch` with constant-`false` guards (`FALSE_FLAG` and `!true`). This should be
    // expectUnchanged().
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              private static final boolean FALSE_FLAG = false;

              public void foo(Object o) {
                if (o instanceof String s && FALSE_FLAG) {
                  System.out.println("string");
                } else if (o instanceof Integer i) {
                  System.out.println("integer");
                } else if (o instanceof Double d) {
                  System.out.println("double");
                } else {
                  System.out.println("default");
                }
              }

              public void bar(Object o) {
                if (o instanceof String s && !true) {
                  System.out.println("string");
                } else if (o instanceof Integer i) {
                  System.out.println("integer");
                } else if (o instanceof Double d) {
                  System.out.println("double");
                } else {
                  System.out.println("default");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              private static final boolean FALSE_FLAG = false;

              public void foo(Object o) {
                switch (o) {
                  case String s when FALSE_FLAG -> System.out.println("string");
                  case Integer i -> System.out.println("integer");
                  case Double d -> System.out.println("double");
                  default -> System.out.println("default");
                }
              }

              public void bar(Object o) {
                switch (o) {
                  case String s when !true -> System.out.println("string");
                  case Integer i -> System.out.println("integer");
                  case Double d -> System.out.println("double");
                  default -> System.out.println("default");
                }
              }
            }
            """)
        // The output does not compile; see above.
        .allowBreakingChanges()
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_guardConstantTrueExpressionDominance_noError() {
    // A guard that is a constant expression with value `true` makes the pattern unguarded,
    // so it dominates a subsequent pattern of the same type.
    // TODO(b/381096427): IfChainToSwitch only treats literal `true` guards as unguarded, so it
    // emits a `switch` where `String s` dominates `String s2`. This should be expectUnchanged().
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              private static final boolean TRUE_FLAG = true;

              public void foo(Object o) {
                if (o instanceof String s && TRUE_FLAG) {
                  System.out.println("first");
                } else if (o instanceof String s2) {
                  System.out.println("second");
                } else if (o instanceof Integer i) {
                  System.out.println("integer");
                } else {
                  System.out.println("default");
                }
              }

              public void bar(Object o) {
                if (o instanceof String s && !false) {
                  System.out.println("first");
                } else if (o instanceof String s2) {
                  System.out.println("second");
                } else if (o instanceof Integer i) {
                  System.out.println("integer");
                } else {
                  System.out.println("default");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              private static final boolean TRUE_FLAG = true;

              public void foo(Object o) {
                switch (o) {
                  case String s when TRUE_FLAG -> System.out.println("first");
                  case String s2 -> System.out.println("second");
                  case Integer i -> System.out.println("integer");
                  default -> System.out.println("default");
                }
              }

              public void bar(Object o) {
                switch (o) {
                  case String s when !false -> System.out.println("first");
                  case String s2 -> System.out.println("second");
                  case Integer i -> System.out.println("integer");
                  default -> System.out.println("default");
                }
              }
            }
            """)
        // The output does not compile; see above.
        .allowBreakingChanges()
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_guardConstantTrueExpressionUnconditionalWithDefault_noError() {
    // An unconditional pattern with a constant `true` guard conflicts with `default`.
    // TODO(b/381096427): IfChainToSwitch only treats literal `true` guards as unguarded, so it
    // emits a `switch` with both an unconditional pattern and `default`. This should be
    // expectUnchanged().
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              private static final boolean TRUE_FLAG = true;

              public void foo(Object o) {
                if (o instanceof String s) {
                  System.out.println("string");
                } else if (o instanceof Integer i) {
                  System.out.println("integer");
                } else if (o instanceof Object obj && TRUE_FLAG) {
                  System.out.println("object");
                } else {
                  System.out.println("default");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              private static final boolean TRUE_FLAG = true;

              public void foo(Object o) {
                switch (o) {
                  case String s -> System.out.println("string");
                  case Integer i -> System.out.println("integer");
                  case Object obj when TRUE_FLAG -> System.out.println("object");
                  default -> System.out.println("default");
                }
              }
            }
            """)
        // The output does not compile; see above.
        .allowBreakingChanges()
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_guardConstantTrueExpressionReorderable_error() {
    // With reordering enabled, a more-specific pattern is moved before an unguarded supertype
    // pattern with a constant `true` guard.
    // TODO(b/381096427): IfChainToSwitch treats `when TRUE_FLAG` as guarded, so it leaves
    // `CharSequence` ahead of `String`, where `CharSequence` dominates `String`. `case String s`
    // should be reordered before `case CharSequence cs when TRUE_FLAG`.
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              private static final boolean TRUE_FLAG = true;

              public void foo(Object o) {
                if (o instanceof CharSequence cs && TRUE_FLAG) {
                  System.out.println("charseq");
                } else if (o instanceof String s) {
                  System.out.println("string");
                } else if (o instanceof Integer i) {
                  System.out.println("integer");
                } else {
                  System.out.println("default");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              private static final boolean TRUE_FLAG = true;

              public void foo(Object o) {
                switch (o) {
                  case CharSequence cs when TRUE_FLAG -> System.out.println("charseq");
                  case String s -> System.out.println("string");
                  case Integer i -> System.out.println("integer");
                  default -> System.out.println("default");
                }
              }
            }
            """)
        // The output does not compile; see above.
        .allowBreakingChanges()
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_guardEffectivelyFinal_noError() {
    // Local variables referenced in a guard must be effectively final.
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                int nonEffectivelyFinal = 0;
                nonEffectivelyFinal++;
                Object suit = s;
                System.out.println("yo");
                if (suit == Suit.SPADE) {
                  return;
                } else if (suit == Suit.DIAMOND) {
                  return;
                } else if (suit == Suit.HEART) {
                  return;
                } else if (suit instanceof Suit su && (Integer.valueOf(nonEffectivelyFinal) == 0)) {
                  throw new NullPointerException();
                }
                return;
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_guardEffectivelyFinalObject_noError() {
    // Local variables referenced in a guard must be effectively final.
    // Here the local variable is non-primitive.
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                String nonEffectivelyFinal = "hello";
                nonEffectivelyFinal = "world";
                Object suit = s;
                System.out.println("yo");
                if (suit == Suit.SPADE) {
                  return;
                } else if (suit == Suit.DIAMOND) {
                  return;
                } else if (suit == Suit.HEART) {
                  return;
                } else if (suit instanceof Suit su && (nonEffectivelyFinal.length() > 2)) {
                  throw new NullPointerException();
                }
                return;
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_pullUpSafe2_error() {

    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Object suit = s;
                System.out.println("yo");
                if (suit instanceof String) {
                  return;
                } else if (suit == Suit.DIAMOND) {
                  return;
                } else if ((suit instanceof Number)) {
                  return;
                } else if (suit instanceof Suit) {
                  return;
                }
                return;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
                """
                class Test {
                  public void foo(Suit s) {
                    Object suit = s;
                    System.out.println("yo");
                    switch (suit) {
                      case String unused -> {
                        return;
                      }
                      case Suit.DIAMOND -> {
                        return;
                      }
                      case Number unused -> {
                        return;
                      }
                      case Suit unused -> {
                        return;
                      }
                      case null, default -> {
                        return;
                      }
                    }
                  }
                }
                """))
        .setArgs(ENABLE_MAIN, ENABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_pullUpReachabilityUnchanged_error() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                {
                  Suit suit = s;
                  if (Suit.SPADE == suit) {
                    return;
                  } else if (suit == Suit.DIAMOND) {
                    return;
                  } else if (suit == Suit.HEART) {
                    return;
                  } else if (suit == Suit.CLUB) {
                    return;
                  }
                  System.out.println("this will remain reachable");
                  System.out.println("this will too");
                }
                System.out.println("this will too");
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                {
                  Suit suit = s;
                  switch (suit) {
                    case Suit.SPADE -> {
                      return;
                    }
                    case Suit.DIAMOND -> {
                      return;
                    }
                    case Suit.HEART -> {
                      return;
                    }
                    case Suit.CLUB -> {
                      return;
                    }
                  }
                  System.out.println("this will remain reachable");
                  System.out.println("this will too");
                }
                System.out.println("this will too");
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_pullUpReachabilityChanges_error() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                {
                  Suit suit = s;
                  if (Suit.SPADE == suit) {
                    return;
                  } else if (suit == Suit.DIAMOND) {
                    return;
                  } else if (suit == Suit.HEART) {
                    return;
                  } else if (suit == Suit.CLUB) {
                    return;
                  } else if (suit == null) {
                    return;
                  }
                  System.out.println("this will become unreachable");
                  System.out.println("this will too");
                }
                System.out.println("this will vanish");
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                {
                  Suit suit = s;
                  switch (suit) {
                    case Suit.SPADE -> {
                      return;
                    }
                    case Suit.DIAMOND -> {
                      return;
                    }
                    case Suit.HEART -> {
                      return;
                    }
                    case Suit.CLUB -> {
                      return;
                    }
                    case null -> {
                      return;
                    }
                  }
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_instanceOfWithGuardSafe_error() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Object suit = s;
                System.out.println("yo");
                if (suit instanceof String) {
                  System.out.println("It's a string!");
                } else if (suit instanceof Suit && suit == Suit.SPADE) {
                  System.out.println("It's a diamond!");
                } else if ((suit instanceof Number)) {
                  {
                    {
                      /* stay silent about numbers */
                    }
                  }
                } else if (suit instanceof Suit) {
                  System.out.println("It's a Suit!");
                } else throw new AssertionError();
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
                """
                class Test {
                  public void foo(Suit s) {
                    Object suit = s;
                    System.out.println("yo");
                    switch (suit) {
                      case String unused -> System.out.println("It's a string!");
                      case Suit unused when suit == Suit.SPADE -> System.out.println("It's a diamond!");
                      case Number unused -> {
                        /* stay silent about numbers */
                      }
                      case Suit unused -> System.out.println("It's a Suit!");
                      case null, default -> throw new AssertionError();
                    }
                  }
                }
                """))
        .setArgs(ENABLE_MAIN, ENABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_instanceOfWithGuard_error() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Object suit = s;
                System.out.println("yo");
                if (suit instanceof String) {
                  System.out.println("It's a string!");
                } else if (suit instanceof Suit && suit == Suit.SPADE) {
                  System.out.println("It's a diamond!");
                } else if ((suit instanceof Number)) {
                  {
                    {
                      /* stay silent about numbers */
                    }
                  }
                } else if (suit instanceof Suit) {
                  System.out.println("It's a Suit!");
                } else throw new AssertionError();
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
                """
                class Test {
                  public void foo(Suit s) {
                    Object suit = s;
                    System.out.println("yo");
                    switch (suit) {
                      case String unused -> System.out.println("It's a string!");
                      case Suit unused when suit == Suit.SPADE -> System.out.println("It's a diamond!");
                      case Number unused -> {
                        /* stay silent about numbers */
                      }
                      case Suit unused -> System.out.println("It's a Suit!");
                      default -> throw new AssertionError();
                    }
                  }
                }
                """))
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_tooShallow_noError() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Object suit = s;
                System.out.println("yo");
                if (suit instanceof String) {
                  System.out.println("It's a string!");
                } else throw new AssertionError();
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_lengthTwoWithMinChainLengthThree_noError() {
    // A chain of length two is below the minimum chain length
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Object suit = s;
                System.out.println("hello");
                if (suit instanceof String) {
                  System.out.println("It's a string!");
                } else if (suit instanceof Number) {
                  System.out.println("It's a number!");
                } else throw new AssertionError();
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_mismatchSubject_noError() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Object suit = s;
                Object suit2 = s;
                System.out.println("yo");
                if (suit instanceof String) {
                  System.out.println("It's a string!");
                } else if (suit2 instanceof Number) {
                  System.out.println("It's a number!");
                } else if (suit instanceof Suit) {
                  System.out.println("It's a Suit!");
                } else throw new AssertionError();
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_methodInvocation_error() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Object suit = s;
                if (suit.hashCode() == 1) {
                  System.out.println("Hash code 1");
                } else if (suit.hashCode() == 2) {
                  System.out.println("Hash code 2");
                } else if (suit.hashCode() == 3) {
                  System.out.println("Hash code 3");
                } else throw new AssertionError("Some other hash code");
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Object suit = s;
                switch (suit.hashCode()) {
                  case 1 -> System.out.println("Hash code 1");
                  case 2 -> System.out.println("Hash code 2");
                  case 3 -> System.out.println("Hash code 3");
                  default -> throw new AssertionError("Some other hash code");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_methodInvocationSafe_noError() {
    // Same code as ifChain_methodInvocation_error, but should not refactor in safe mode because the
    // subject is not the same variable.
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Object suit = s;
                if (suit.hashCode() == 1) {
                  System.out.println("Hash code 1");
                } else if (suit.hashCode() == 2) {
                  System.out.println("Hash code 2");
                } else if (suit.hashCode() == 3) {
                  System.out.println("Hash code 3");
                } else throw new AssertionError("Some other hash code");
              }
            }
            """)
        .setArgs(ENABLE_MAIN, ENABLE_SAFE_TRUE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_parameterizedTypeSafe_error() {
    // Raw types are converted to the wildcard type.
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.ArrayList;
            import java.util.List;

            class Test {
              public void foo(Suit s) {
                List<Integer> list = new ArrayList<>();
                if (list instanceof ArrayList<Integer> && list.size() == 0) {
                  System.out.println("int empty array list");
                } else if (list instanceof ArrayList && list.size() == 0) {
                  System.out.println("raw empty array list");
                } else if (list instanceof ArrayList<?> && list.size() == 1) {
                  System.out.println("wildcard element array list");
                } else if (list instanceof ArrayList<? extends Number> && list.size() == 1) {
                  System.out.println("number element array list");
                } else if (list instanceof List<Integer> l && l.hashCode() == 17) {
                  System.out.println("hash 17 list");
                } else if (list instanceof List l) {
                  System.out.println("list");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
"""
import java.util.ArrayList;
import java.util.List;

class Test {
  public void foo(Suit s) {
    List<Integer> list = new ArrayList<>();
    switch (list) {
      case ArrayList<Integer> unused when list.size() == 0 ->
          System.out.println("int empty array list");
      case ArrayList<?> unused when list.size() == 0 -> System.out.println("raw empty array list");
      case ArrayList<?> unused when list.size() == 1 ->
          System.out.println("wildcard element array list");
      case ArrayList<? extends Number> unused when list.size() == 1 ->
          System.out.println("number element array list");
      case List<Integer> l when l.hashCode() == 17 -> System.out.println("hash 17 list");
      case List<?> l -> System.out.println("list");
      case null -> {}
    }
  }
}
"""))
        .setArgs(ENABLE_MAIN, ENABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_parameterizedType_error() {
    // Raw types are converted to the wildcard type.
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.ArrayList;
            import java.util.List;

            class Test {
              public void foo(Suit s) {
                List<Integer> list = new ArrayList<>();
                if (list instanceof ArrayList<Integer> && list.size() == 0) {
                  System.out.println("int empty array list");
                } else if (list instanceof ArrayList && list.size() == 0) {
                  System.out.println("raw empty array list");
                } else if (list instanceof ArrayList<?> && list.size() == 1) {
                  System.out.println("wildcard element array list");
                } else if (list instanceof ArrayList<? extends Number> && list.size() == 1) {
                  System.out.println("number element array list");
                } else if (list instanceof List<Integer> l && l.hashCode() == 17) {
                  System.out.println("hash 17 list");
                } else if (list instanceof List l) {
                  System.out.println("list");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
"""
import java.util.ArrayList;
import java.util.List;

class Test {
  public void foo(Suit s) {
    List<Integer> list = new ArrayList<>();
    switch (list) {
      case ArrayList<Integer> unused when list.size() == 0 ->
          System.out.println("int empty array list");
      case ArrayList<?> unused when list.size() == 0 -> System.out.println("raw empty array list");
      case ArrayList<?> unused when list.size() == 1 ->
          System.out.println("wildcard element array list");
      case ArrayList<? extends Number> unused when list.size() == 1 ->
          System.out.println("number element array list");
      case List<Integer> l when l.hashCode() == 17 -> System.out.println("hash 17 list");
      case List<?> l -> System.out.println("list");
    }
  }
}
"""))
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_multiParameterizedTypeSafe_error() {
    // Raw types are converted to the wildcard type.
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.HashMap;
            import java.util.Map;

            class Test {
              public void foo(Suit s) {
                Map<Integer, String> map = new HashMap<>();
                if (map instanceof HashMap && map.size() == 0) {
                  System.out.println("empty hash map");
                } else if (map instanceof HashMap<Integer, String> && map.size() == 0) {
                  System.out.println("empty hash map with type parameters");
                } else if (map instanceof HashMap<?, String> && map.size() == 0) {
                  System.out.println("empty hash map with wildcard");
                } else if (map instanceof HashMap && map.size() == 1) {
                  System.out.println("one element hash map");
                } else if (map instanceof Map<Integer, ? extends Object> m && m.hashCode() == 17) {
                  System.out.println("hash 17");
                } else if (map instanceof Map m) {
                  System.out.println("map");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
"""
import java.util.HashMap;
import java.util.Map;

class Test {
  public void foo(Suit s) {
    Map<Integer, String> map = new HashMap<>();
    switch (map) {
      case HashMap<?, ?> unused when map.size() == 0 -> System.out.println("empty hash map");
      case HashMap<Integer, String> unused when map.size() == 0 ->
          System.out.println("empty hash map with type parameters");
      case HashMap<?, String> unused when map.size() == 0 ->
          System.out.println("empty hash map with wildcard");
      case HashMap<?, ?> unused when map.size() == 1 -> System.out.println("one element hash map");
      case Map<Integer, ? extends Object> m when m.hashCode() == 17 ->
          System.out.println("hash 17");
      case Map<?, ?> m -> System.out.println("map");
      case null -> {}
    }
  }
}
"""))
        .setArgs(ENABLE_MAIN, ENABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_multiParameterizedType_error() {
    // Raw types are converted to the wildcard type.
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.HashMap;
            import java.util.Map;

            class Test {
              public void foo(Suit s) {
                Map<Integer, String> map = new HashMap<>();
                if (map instanceof HashMap && map.size() == 0) {
                  System.out.println("empty hash map");
                } else if (map instanceof HashMap<Integer, String> && map.size() == 0) {
                  System.out.println("empty hash map with type parameters");
                } else if (map instanceof HashMap<?, String> && map.size() == 0) {
                  System.out.println("empty hash map with wildcard");
                } else if (map instanceof HashMap && map.size() == 1) {
                  System.out.println("one element hash map");
                } else if (map instanceof Map<Integer, ? extends Object> m && m.hashCode() == 17) {
                  System.out.println("hash 17");
                } else if (map instanceof Map m) {
                  System.out.println("map");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
"""
import java.util.HashMap;
import java.util.Map;

class Test {
  public void foo(Suit s) {
    Map<Integer, String> map = new HashMap<>();
    switch (map) {
      case HashMap<?, ?> unused when map.size() == 0 -> System.out.println("empty hash map");
      case HashMap<Integer, String> unused when map.size() == 0 ->
          System.out.println("empty hash map with type parameters");
      case HashMap<?, String> unused when map.size() == 0 ->
          System.out.println("empty hash map with wildcard");
      case HashMap<?, ?> unused when map.size() == 1 -> System.out.println("one element hash map");
      case Map<Integer, ? extends Object> m when m.hashCode() == 17 ->
          System.out.println("hash 17");
      case Map<?, ?> m -> System.out.println("map");
    }
  }
}
"""))
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_genericArrayType_error() {
    // Type arguments belong to the element type of an array, and must be preserved.  A generic
    // array type pattern empirically requires a modifier in order for javac to parse the `case`
    // label.
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.List;
            import java.util.Map;

            class Test {
              public void foo(Object o) {
                if (o instanceof List<?>[] a) {
                  System.out.println("list array " + a.length);
                } else if (o instanceof Map<?, ?>[] b) {
                  System.out.println("map array " + b.length);
                } else if (o instanceof String[][] c) {
                  System.out.println("string matrix " + c.length);
                } else if (o instanceof int[] d) {
                  System.out.println("int array " + d.length);
                } else {
                  System.out.println("other");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.util.List;
            import java.util.Map;

            class Test {
              public void foo(Object o) {
                switch (o) {
                  case final List<?>[] a -> System.out.println("list array " + a.length);
                  case final Map<?, ?>[] b -> System.out.println("map array " + b.length);
                  case String[][] c -> System.out.println("string matrix " + c.length);
                  case int[] d -> System.out.println("int array " + d.length);
                  default -> System.out.println("other");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_rawArrayType_error() {
    // A raw element type is converted to the wildcard type, just as for a non-array raw type.
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.List;
            import java.util.Map;

            class Test {
              public void foo(Object o) {
                if (o instanceof List[] a) {
                  System.out.println("list array " + a.length);
                } else if (o instanceof Map[][] b) {
                  System.out.println("map matrix " + b.length);
                } else if (o instanceof String[] c) {
                  System.out.println("string array " + c.length);
                } else {
                  System.out.println("other");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.util.List;
            import java.util.Map;

            class Test {
              public void foo(Object o) {
                switch (o) {
                  case final List<?>[] a -> System.out.println("list array " + a.length);
                  case final Map<?, ?>[][] b -> System.out.println("map matrix " + b.length);
                  case String[] c -> System.out.println("string array " + c.length);
                  default -> System.out.println("other");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_genericArrayTypePatternVariableReassigned_error() {
    // A pattern variable is an ordinary local variable, so `a` may be reassigned.  That rules out
    // the `final` modifier, and without a modifier the generic array type cannot be parsed, so the
    // element type's arguments are erased instead.  The decision is made per pattern variable: `b`
    // is never reassigned and so keeps both its `final` modifier and its type arguments.
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.List;
            import java.util.Map;

            class Test {
              public void foo(Object o) {
                if (o instanceof List<?>[] a) {
                  a = null;
                  System.out.println("list array " + a);
                } else if (o instanceof Map<?, ?>[] b) {
                  System.out.println("map array " + b.length);
                } else if (o instanceof String[] c) {
                  System.out.println("string array " + c.length);
                } else {
                  System.out.println("other");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.util.List;
            import java.util.Map;

            class Test {
              public void foo(Object o) {
                switch (o) {
                  case List[] a -> {
                    a = null;
                    System.out.println("list array " + a);
                  }
                  case final Map<?, ?>[] b -> System.out.println("map array " + b.length);
                  case String[] c -> System.out.println("string array " + c.length);
                  default -> System.out.println("other");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_genericArrayTypePatternVariableElementAssigned_error() {
    // Assigning to an *element* of the array does not reassign the pattern variable itself, so it
    // remains effectively final and the `final` modifier may still be applied.
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.List;

            class Test {
              public void foo(Object o) {
                if (o instanceof List<?>[] a) {
                  a[0] = null;
                  System.out.println("list array " + a.length);
                } else if (o instanceof String[] b) {
                  System.out.println("string array " + b.length);
                } else if (o instanceof int[] c) {
                  System.out.println("int array " + c.length);
                } else {
                  System.out.println("other");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.util.List;

            class Test {
              public void foo(Object o) {
                switch (o) {
                  case final List<?>[] a -> {
                    a[0] = null;
                    System.out.println("list array " + a.length);
                  }
                  case String[] b -> System.out.println("string array " + b.length);
                  case int[] c -> System.out.println("int array " + c.length);
                  default -> System.out.println("other");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_concreteTypeArgumentArrayPattern_error() {
    // Type arguments are preserved verbatim, not just the unbounded wildcards of the preceding
    // tests.  A concrete type argument is only expressible when the subject's static type is
    // checked cast convertible to the pattern's type (JLS 21 § 14.30.3 and 5.5), which it is here
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.ArrayList;
            import java.util.LinkedList;
            import java.util.List;
            import java.util.Vector;

            class Test {
              public void foo(List<String>[] o) {
                if (o instanceof ArrayList<String>[] a) {
                  a = null;
                  System.out.println("array list " + a);
                } else if (o instanceof LinkedList<String>[] b) {
                  System.out.println("linked " + b.length);
                } else if (o instanceof Vector<String>[] c) {
                  System.out.println("vector " + c.length);
                } else {
                  System.out.println("other");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.util.ArrayList;
            import java.util.LinkedList;
            import java.util.List;
            import java.util.Vector;

            class Test {
              public void foo(List<String>[] o) {
                switch (o) {
                  case ArrayList[] a -> {
                    a = null;
                    System.out.println("array list " + a);
                  }
                  case final LinkedList<String>[] b -> System.out.println("linked " + b.length);
                  case final Vector<String>[] c -> System.out.println("vector " + c.length);
                  default -> System.out.println("other");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_nonArrayGenericPatternVariableReassigned_error() {
    // A non-array generic type pattern parses without any modifier, so reassignment has no bearing
    // on it: the type arguments are retained even though `a` is reassigned.
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.List;

            class Test {
              public void foo(Object o) {
                if (o instanceof List<?> a) {
                  a = null;
                  System.out.println("list " + a);
                } else if (o instanceof String b) {
                  System.out.println("string " + b);
                } else if (o instanceof Integer c) {
                  System.out.println("integer " + c);
                } else {
                  System.out.println("other");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.util.List;

            class Test {
              public void foo(Object o) {
                switch (o) {
                  case List<?> a -> {
                    a = null;
                    System.out.println("list " + a);
                  }
                  case String b -> System.out.println("string " + b);
                  case Integer c -> System.out.println("integer " + c);
                  default -> System.out.println("other");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_siblingConvertibleChain_error() {
    // The single statement following the first chain is itself a convertible chain.  Pulling it up
    // would delete source that the second chain's own fix replaces, and applying both throws.
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(int a, int b) {
                if (a == 1) {
                  return;
                } else if (a == 2) {
                  return;
                } else if (a == 3) {
                  return;
                }
                if (b == 1) {
                  System.out.println("x");
                } else if (b == 2) {
                  System.out.println("y");
                } else if (b == 3) {
                  System.out.println("z");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public void foo(int a, int b) {
                switch (a) {
                  case 1 -> {
                    return;
                  }
                  case 2 -> {
                    return;
                  }
                  case 3 -> {
                    return;
                  }
                  default -> {}
                }
                switch (b) {
                  case 1 -> System.out.println("x");
                  case 2 -> System.out.println("y");
                  case 3 -> System.out.println("z");
                  default -> {}
                }
              }
            }
            """)
        .allowFormattingErrors()
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_pullUpBlockContainingChain_error() {
    // As in `ifChain_siblingConvertibleChain_error`, but the convertible chain is nested inside the
    // trailing statement rather than being it, so the deletion range strictly contains the other
    // fix's range
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(int a, int b) {
                if (a == 1) {
                  return;
                } else if (a == 2) {
                  return;
                } else if (a == 3) {
                  return;
                }
                {
                  if (b == 1) {
                    System.out.println("x");
                  } else if (b == 2) {
                    System.out.println("y");
                  } else if (b == 3) {
                    System.out.println("z");
                  }
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public void foo(int a, int b) {
                switch (a) {
                  case 1 -> {
                    return;
                  }
                  case 2 -> {
                    return;
                  }
                  case 3 -> {
                    return;
                  }
                  default -> {}
                }
                {
                  switch (b) {
                    case 1 -> System.out.println("x");
                    case 2 -> System.out.println("y");
                    case 3 -> System.out.println("z");
                    default -> {}
                  }
                }
              }
            }
            """)
        .allowFormattingErrors()
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_deadCodeRegionContainsChain_error() {
    // Two trailing statements, so pull-up declines and the dead-code deletion would fire.  That
    // code cannot be left in place (it would be unreachable), so the conversion of the first chain
    // is declined and only the second chain is converted.  (However, if the user were to apply the
    // fix and then run the checker again against the updated code, the finding for the first
    // if-chain would then be reported.  So, this limitation just adds an extra step.)
    assume().that(Runtime.version().feature()).isAtLeast(22);
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Object o, int b) {
                if (o instanceof Integer) {
                  throw new AssertionError();
                } else if (o instanceof String) {
                  throw new AssertionError();
                } else if (o instanceof Object) {
                  throw new AssertionError();
                }
                System.out.println("dead");
                if (b == 1) {
                  System.out.println("x");
                } else if (b == 2) {
                  System.out.println("y");
                } else if (b == 3) {
                  System.out.println("z");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public void foo(Object o, int b) {
                if (o instanceof Integer) {
                  throw new AssertionError();
                } else if (o instanceof String) {
                  throw new AssertionError();
                } else if (o instanceof Object) {
                  throw new AssertionError();
                }
                System.out.println("dead");
                switch (b) {
                  case 1 -> System.out.println("x");
                  case 2 -> System.out.println("y");
                  case 3 -> System.out.println("z");
                  default -> {}
                }
              }
            }
            """)
        .allowFormattingErrors()
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_deadCodeRegionContainsLoneIf_noError() {
    // The dead region holds a lone `if` that is not itself convertible, so no conflicting fix is
    // possible.  hasIfInTree matches any `if` rather than trying to predict matchability, so the
    // conversion is declined.  This could be improved by deeper examination of the if-chain to be
    // deleted.
    assume().that(Runtime.version().feature()).isAtLeast(22);
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Object o, int b) {
                if (o instanceof Integer) {
                  throw new AssertionError();
                } else if (o instanceof String) {
                  throw new AssertionError();
                } else if (o instanceof Object) {
                  throw new AssertionError();
                }
                System.out.println("dead");
                if (b == 1) {
                  System.out.println("x");
                }
              }
            }
            """)
        .expectUnchanged()
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_duplicateConstant_noError() {
    // Duplicate constant
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Integer i = s == null ? 0 : 1;
                if (i == 88) {
                  System.out.println("i is 88");
                } else if (i instanceof Integer) {
                  System.out.println("It's a integer!");
                } else if (i == 88) {
                  System.out.println("i is once again 88");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_domination1Safe_noError() {
    // Domination violation, but safe mode enabled, so no error
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Object suit = s;
                System.out.println("yo");
                if (suit instanceof String) {
                  System.out.println("It's a string!");
                } else if (suit instanceof Suit) {
                  System.out.println("It's a diamond!");
                } else if ((suit instanceof Number)) {
                  System.out.println("It's a number!");
                } else if (suit instanceof Suit && suit == Suit.DIAMOND) {
                  System.out.println("It's a Suit!");
                } else if (suit instanceof Suit suity && suit == Suit.SPADE) {
                  System.out.println("It's a Suity!");
                } else throw new AssertionError();
              }
            }
            """)
        .setArgs(ENABLE_MAIN, ENABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_domination1_error() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Object suit = s;
                System.out.println("yo");
                if (suit instanceof String) {
                  System.out.println("It's a string!");
                } else if (suit instanceof Suit) {
                  System.out.println("It's a diamond!");
                } else if ((suit instanceof Number)) {
                  System.out.println("It's a number!");
                } else if (suit instanceof Suit && suit == Suit.DIAMOND) {
                  System.out.println("It's a Suit!");
                } else if (suit instanceof Suit suity && suit == Suit.SPADE) {
                  System.out.println("It's a Suity!");
                } else throw new AssertionError();
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
                """
                class Test {
                  public void foo(Suit s) {
                    Object suit = s;
                    System.out.println("yo");
                    switch (suit) {
                      case String unused -> System.out.println("It's a string!");
                      case Suit unused when suit == Suit.DIAMOND -> System.out.println("It's a Suit!");
                      case Suit suity when suit == Suit.SPADE -> System.out.println("It's a Suity!");
                      case Suit unused -> System.out.println("It's a diamond!");
                      case Number unused -> System.out.println("It's a number!");
                      default -> throw new AssertionError();
                    }
                  }
                }
                """))
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_domination2_error() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Integer i = s == null ? 0 : 1;
                if (i instanceof Integer) {
                  System.out.println("It's a integer!");
                } else if (i == 0) {
                  System.out.println("It's 0!");
                } else if (i instanceof Integer o && o.hashCode() == 17) {
                  System.out.println("Its hashcode is 17");
                } else if (i == 23) {
                  System.out.println("It's a 23");
                } else if (i instanceof Integer in && i > 348) {
                  System.out.println("It's a big integer!");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
"""
class Test {
  public void foo(Suit s) {
    Integer i = s == null ? 0 : 1;
    switch (i) {
      case 0 -> System.out.println("It's 0!");
      case Integer o when o.hashCode() == 17 -> System.out.println("Its hashcode is 17");
      case 23 -> System.out.println("It's a 23");
      case Integer in when i > 348 -> System.out.println("It's a big integer!");
      case Integer unused -> System.out.println("It's a integer!");
    }
  }
}
"""))
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_conflictingUnguardedTypePatterns_noError() {
    // Integer and Number are conflicting; both unconditional for Integer
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Integer i = s == null ? 0 : 1;
                if (i instanceof Number n) {
                  System.out.println("It's a number!");
                } else if (i == null) {
                  System.out.println("It's 0!");
                } else if (i instanceof Object o && o.hashCode() == 17) {
                  System.out.println("Its hashcode is 17");
                } else if (i == 23) {
                  System.out.println("It's a 23");
                } else if (i instanceof Integer) {
                  System.out.println("It's a integer!");
                } else if (i instanceof Integer in && i > 348) {
                  System.out.println("It's a big integer!");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_conflictingUnguardedTypePatternsShort_noError() {
    // Number and Integer are conflicting; both unconditional for Integer
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Integer i = s == null ? 0 : 1;
                if (i instanceof Number n) {
                  System.out.println("It's a number!");
                } else if (i == 88) {
                  System.out.println("i is 88");
                } else if (i instanceof Integer) {
                  System.out.println("It's a integer!");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_dominationDefaultAndUnconditionalConflict_noError() {
    // Both a default and unconditional conflict
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Integer i = s == null ? 0 : 1;
                if (i == 123) {
                  System.out.println("i is 123");
                } else if (i == 456) {
                  System.out.println("i is 456");
                } else if (i instanceof Integer) {
                  System.out.println("Some other int!");
                } else {
                  System.out.println("not possible to have default and unconditional");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_dominationWithTrueGuard_error() {
    // Guard of `true` must be treated as unguarded, causing case to be pulled up
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Integer i = s == null ? 0 : 1;
                if (i == 0) {
                  System.out.println("It's 0!");
                } else if (i instanceof Integer o && o.hashCode() == 17) {
                  System.out.println("Its hashcode is 17");
                } else if (i instanceof Integer in && (true)) {
                  System.out.println("It's unguarded");
                } else if (i == 23) {
                  System.out.println("It's a 23");
                } else if (i instanceof Integer in && i > 348) {
                  System.out.println("It's a big integer!");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
"""
class Test {
  public void foo(Suit s) {
    Integer i = s == null ? 0 : 1;
    switch (i) {
      case 0 -> System.out.println("It's 0!");
      case Integer o when o.hashCode() == 17 -> System.out.println("Its hashcode is 17");
      case 23 -> System.out.println("It's a 23");
      case Integer in when i > 348 -> System.out.println("It's a big integer!");
      case Integer in when (true) -> System.out.println("It's unguarded");
    }
  }
}
"""))
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_dominationWithTrivialGuardSwitchExpressionAssignable_error() {
    // Future Java versions will define domination to include when the switch expression is always
    // assignable to the type of the pattern expression (see JEP 530).  The code this checker emits
    // conforms to this convention, even for earlier source versions.  This test specifically tests
    // when the pattern expression has a trivial guard (`true`)
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              interface A {}

              interface B {}

              static class C implements A {}

              public void foo(Suit s) {
                A a = s == null ? null : new C();
                if (a instanceof A && true) {
                  System.out.println("It's an A!");
                } else if (a instanceof B b && true) {
                  System.out.println("It's a B!");
                } else if (a == null) {
                  System.out.println("It's null!");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
"""
class Test {
  interface A {}

  interface B {}

  static class C implements A {}

  public void foo(Suit s) {
    A a = s == null ? null : new C();
    switch (a) {
      case B b when true -> System.out.println("It's a B!");
      case A unused when true -> System.out.println("It's an A!");
      case null -> System.out.println("It's null!");
    }
  }
}
"""))
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_dominationWithSwitchExpressionAssignable_error() {
    // Future Java versions will define domination to include when the switch expression is always
    // assignable to the type of the pattern expression (see JEP 530).  The code this checker emits
    // conforms to this convention, even for earlier source versions.
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              interface A {}

              interface B {}

              static class C implements A {}

              public void foo(Suit s) {
                A a = s == null ? null : new C();
                if (a instanceof A) {
                  System.out.println("It's an A!");
                } else if (a instanceof B b) {
                  System.out.println("It's a B!");
                } else if (a == null) {
                  System.out.println("It's null!");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
"""
class Test {
  interface A {}

  interface B {}

  static class C implements A {}

  public void foo(Suit s) {
    A a = s == null ? null : new C();
    switch (a) {
      case B b -> System.out.println("It's a B!");
      case A unused -> System.out.println("It's an A!");
      case null -> System.out.println("It's null!");
    }
  }
}
"""))
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_dominationWithSwitchExpressionAssignable26PreviewEnabled_error() {
    // Executes ifChain_dominationWithSwitchExpressionAssignable_error under Java 26+ with optional
    // features enabled (covers JEP 530)
    assume().that(Runtime.version().feature()).isAtLeast(26);

    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              interface A {}

              interface B {}

              static class C implements A {}

              public void foo(Suit s) {
                A a = s == null ? null : new C();
                if (a instanceof A) {
                  System.out.println("It's an A!");
                } else if (a instanceof B b) {
                  System.out.println("It's a B!");
                } else if (a == null) {
                  System.out.println("It's null!");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
"""
class Test {
  interface A {}

  interface B {}

  static class C implements A {}

  public void foo(Suit s) {
    A a = s == null ? null : new C();
    switch (a) {
      case B b -> System.out.println("It's a B!");
      case A unused -> System.out.println("It's an A!");
      case null -> System.out.println("It's null!");
    }
  }
}
"""))
        .setArgs(
            ENABLE_MAIN,
            DISABLE_SAFE,
            MIN_CHAIN_LENGTH_3,
            "--enable-preview",
            "--release",
            Integer.toString(Runtime.version().feature()))
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_javadocEnum_error() {
    // This example appears in the documentation for IfChainToSwitch
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              private void foo(Suit suit) {
                if (suit == Suit.SPADE) {
                  System.out.println("spade");
                } else if (suit == Suit.HEART || suit == Suit.DIAMOND) {
                  System.out.println("red suit");
                } else if (suit == Suit.CLUB) {
                  System.out.println("club");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              private void foo(Suit suit) {
                switch (suit) {
                  case Suit.SPADE -> System.out.println("spade");
                  case Suit.HEART, Suit.DIAMOND -> System.out.println("red suit");
                  case Suit.CLUB -> System.out.println("club");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_javadocOrdering_error() {
    // This example appears in the documentation for IfChainToSwitch
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Object obj) {
                if (obj instanceof Object) {
                  System.out.println("It's an object!");
                } else if (obj instanceof Number n) {
                  System.out.println("It's a number!");
                } else if (obj instanceof String) {
                  System.out.println("It's a string!");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
                """
                class Test {
                  public void foo(Object obj) {
                    switch (obj) {
                      case Number n -> System.out.println("It's a number!");
                      case String unused -> System.out.println("It's a string!");
                      case Object unused -> System.out.println("It's an object!");
                    }
                  }
                }
                """))
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_grouping_error() {
    // This checker doesn't attempt to sort grouped constants
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Integer i = s == null ? 0 : 1;
                if (i == -1) {
                  System.out.println("It's negative");
                } else if (i == 0) {
                  System.out.println("It's 0!");
                  System.out.println("More zero stuff");
                } else if (i == 13 || i == 14 || (i == 15) || i == 16 || i == 17 || (i == 19 || i == 18)) {
                  System.out.println("It's a teen");
                } else if (i instanceof Integer in && i > 348) {
                  System.out.println("It's a big integer!");
                } else {
                  System.out.println("It's something else!");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
"""
class Test {
  public void foo(Suit s) {
    Integer i = s == null ? 0 : 1;
    switch (i) {
      case -1 -> System.out.println("It's negative");
      case 0 -> {
        System.out.println("It's 0!");
        System.out.println("More zero stuff");
      }
      case 13, 14, 15, 16, 17, 19, 18 -> System.out.println("It's a teen");
      case Integer in when i > 348 -> System.out.println("It's a big integer!");
      default -> System.out.println("It's something else!");
    }
  }
}
"""))
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_nonAssignable_error() {
    // Integer and char can be compared thanks to binary numeric promotion (see JLS 21 §5.1.2, 5.2),
    // but not in the context of a switch.  (A char cannot be assigned to an Integer.)
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Integer i = s == null ? 0 : 1;
                if (i == -1) {
                  System.out.println("It's negative");
                } else if (i == 0) {
                  System.out.println("It's 0!");
                  System.out.println("More zero stuff");
                } else if (i == 13) {
                  System.out.println("It's 13");
                } else if (i instanceof Integer in && i > 348) {
                  System.out.println("It's a big integer!");
                } else if (i == 'ま') {
                  System.out.println("It's a glyph");
                } else {
                  System.out.println("It's something else!");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_groupingPrimitive_error() {
    // Switch on a primitive
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                int i = s == null ? 0 : 1;
                if (i == -1) {
                  System.out.println("It's negative");
                } else if (i == 0) {
                  System.out.println("It's 0!");
                } else if (i == 13 || i == 14 || (i == 15) || i == 16 || i == 17 || (i == 19 || i == 18)) {
                  System.out.println("It's a teen");
                } else {
                  System.out.println("It's something else!");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                int i = s == null ? 0 : 1;
                switch (i) {
                  case -1 -> System.out.println("It's negative");
                  case 0 -> System.out.println("It's 0!");
                  case 13, 14, 15, 16, 17, 19, 18 -> System.out.println("It's a teen");
                  default -> System.out.println("It's something else!");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_groupingInvalidSubtree_error() {
    // != does not qualify
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                int i = s == null ? 0 : 1;
                if (i == -1) {
                  System.out.println("It's negative");
                } else if (i == 0) {
                  System.out.println("It's 0!");
                } else if (i == 13
                    || i == 14
                    || (i == 15)
                    || i != 123
                    || i == 16
                    || i == 17
                    || (i == 19 || i == 18)) {
                  System.out.println("It's a teen");
                } else {
                  System.out.println("It's something else!");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_groupingEnum_error() {

    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                if (s == Suit.DIAMOND) {
                  System.out.println("Diamond");
                } else if (s == Suit.CLUB || s == Suit.SPADE) {
                  System.out.println("Club or spade");
                } else if (s instanceof Suit ss && ss == Suit.DIAMOND) {
                  System.out.println("Diamond again, should not happen");
                } else {
                  System.out.println("It's something else!");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
"""
class Test {
  public void foo(Suit s) {
    switch (s) {
      case Suit.DIAMOND -> System.out.println("Diamond");
      case Suit.CLUB, Suit.SPADE -> System.out.println("Club or spade");
      case Suit ss when ss == Suit.DIAMOND ->
          System.out.println("Diamond again, should not happen");
      default -> System.out.println("It's something else!");
    }
  }
}
"""))
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_groupingEnumNonEnhanced_error() {
    // Not an "enhanced switch", see JLS 25 §14.11.2, thus it can be non-exhaustive (no FIVE).
    // However, we still insert the default based on Error Prone conventions.
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {

              enum Die {
                ONE,
                TWO,
                THREE,
                FOUR,
                FIVE,
                SIX
              };

              public void foo(Die d) {
                if (d == Die.ONE) {
                  System.out.println("One");
                } else if (d == Die.TWO || ((d == Die.FOUR) || d == Die.SIX)) {
                  System.out.println("Even");
                } else if (d == Die.THREE) {
                  System.out.println("Three");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {

              enum Die {
                ONE,
                TWO,
                THREE,
                FOUR,
                FIVE,
                SIX
              };

              public void foo(Die d) {
                switch (d) {
                  case Die.ONE -> System.out.println("One");
                  case Die.TWO, Die.FOUR, Die.SIX -> System.out.println("Even");
                  case Die.THREE -> System.out.println("Three");
                  default -> {}
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_groupingEnumSafe_error() {
    // Same as ifChain_groupingEnum_error, except in safe mode
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                if (s == Suit.DIAMOND) {
                  System.out.println("Diamond");
                } else if (s == Suit.CLUB || s == Suit.SPADE) {
                  System.out.println("Club or spade");
                } else if (s instanceof Suit ss && ss == Suit.DIAMOND) {
                  System.out.println("Diamond again, should not happen");
                } else {
                  System.out.println("It's something else!");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
"""
class Test {
  public void foo(Suit s) {
    switch (s) {
      case Suit.DIAMOND -> System.out.println("Diamond");
      case Suit.CLUB, Suit.SPADE -> System.out.println("Club or spade");
      case Suit ss when ss == Suit.DIAMOND ->
          System.out.println("Diamond again, should not happen");
      case null, default -> System.out.println("It's something else!");
    }
  }
}
"""))
        .setArgs(ENABLE_MAIN, ENABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_groupingEnumNull_noError() {
    // We don't support null and enum under the same `case` based on Java syntax restrictions
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                if (s == Suit.DIAMOND) {
                  System.out.println("Diamond");
                } else if (s == Suit.CLUB || s == null) {
                  System.out.println("Null or club");
                } else if (s instanceof Suit ss && ss == Suit.DIAMOND) {
                  System.out.println("Diamond again, should not happen");
                } else {
                  System.out.println("It's something else!");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_groupingSafe_error() {
    // Same as ifChain_grouping_error, except in safe mode
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Integer i = s == null ? 0 : 1;
                if (i == -1) {
                  System.out.println("It's negative");
                } else if (i == 0) {
                  System.out.println("It's 0!");
                } else if (i == 13 || i == 14 || (i == 15) || i == 16 || i == 17 || (i == 19 || i == 18)) {
                  System.out.println("It's a teen");
                } else if (i instanceof Integer in && i > 348) {
                  System.out.println("It's a big integer!");
                } else {
                  System.out.println("It's something else!");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            maybeChangeToUnnamedVariable(
"""
class Test {
  public void foo(Suit s) {
    Integer i = s == null ? 0 : 1;
    switch (i) {
      case -1 -> System.out.println("It's negative");
      case 0 -> System.out.println("It's 0!");
      case 13, 14, 15, 16, 17, 19, 18 -> System.out.println("It's a teen");
      case Integer in when i > 348 -> System.out.println("It's a big integer!");
      case null, default -> System.out.println("It's something else!");
    }
  }
}
"""))
        .setArgs(ENABLE_MAIN, ENABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_groupingInstanceof_error() {
    // instanceofs can be grouped in later versions of Java.  Note that in this test, the order of
    // Number and Object must be swapped due to dominance rules.
    assume().that(Runtime.version().feature()).isAtLeast(22);
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Integer integer = s == null ? 0 : 1;
                Object i = integer;
                if (i instanceof Float) {
                  System.out.println("It's a float");
                } else if (i instanceof Object || i instanceof Number) {
                  System.out.println("It's a number or object!");
                } else if (i instanceof Integer) {
                  System.out.println("It's an integer");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
"""
class Test {
  public void foo(Suit s) {
    Integer integer = s == null ? 0 : 1;
    Object i = integer;
    switch (i) {
      case Float _ -> System.out.println("It's a float");
      case Integer _ -> System.out.println("It's an integer");
      case Number _, Object _ -> System.out.println("It's a number or object!");
    }
  }
}
""")
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_groupingInstanceofSafe_noError() {
    // cases cannot be reordered in safe mode
    assume().that(Runtime.version().feature()).isAtLeast(22);
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Integer integer = s == null ? 0 : 1;
                Object i = integer;
                if (i instanceof Float) {
                  System.out.println("It's a float");
                } else if (i instanceof Object || i instanceof Number) {
                  System.out.println("It's a number or object!");
                } else if (i instanceof Integer) {
                  System.out.println("It's an integer");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, ENABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_groupingInstanceofPatternVariable_noError() {
    // Bound patterns cannot be grouped (which binding would be used?)
    assume().that(Runtime.version().feature()).isAtLeast(22);
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Integer integer = s == null ? 0 : 1;
                Object i = integer;
                if (i instanceof Float) {
                  System.out.println("It's a float");
                } else if (i instanceof Object || i instanceof Number n) {
                  System.out.println("It's a number or object!");
                } else if (i instanceof Integer) {
                  System.out.println("It's an integer");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_groupingInstanceofDuplicated_noError() {
    //  Duplication of `Object` should not be allowed
    assume().that(Runtime.version().feature()).isAtLeast(22);
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Integer integer = s == null ? 0 : 1;
                Object i = integer;
                if (i instanceof Float) {
                  System.out.println("It's a float");
                } else if (i instanceof Object || i instanceof Number || i instanceof Object) {
                  System.out.println("It's a number or object!");
                } else if (i instanceof Integer) {
                  System.out.println("It's an integer");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, ENABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_groupingInstanceofDuplicatedUnsafe_noError() {
    // Duplication of `Object` should not be allowed, even when cases may be reordered
    assume().that(Runtime.version().feature()).isAtLeast(22);
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Object o) {
                if (o instanceof Float) {
                  System.out.println("a");
                } else if (o instanceof Object || o instanceof Number || o instanceof Object) {
                  System.out.println("b");
                } else if (o instanceof Integer) {
                  System.out.println("c");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_groupingInstanceofSubjectMismatch_noError() {
    //  instanceof subject must match between || terms
    assume().that(Runtime.version().feature()).isAtLeast(22);
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Integer integer = s == null ? 0 : 1;
                Object i = integer;
                if (i instanceof Float) {
                  System.out.println("It's a float");
                } else if (i instanceof Object || i instanceof Number || s instanceof Object) {
                  System.out.println("It's a number or object!");
                } else if (i instanceof Integer) {
                  System.out.println("It's an integer");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, ENABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_groupingInstanceofEarlyJava_noError() {
    // Earlier Java versions do not support multiple patterns in the same case
    assume().that(Runtime.version().feature()).isLessThan(22);
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Integer integer = s == null ? 0 : 1;
                Object i = integer;
                if (i instanceof Float) {
                  System.out.println("It's a float");
                } else if (i instanceof Object || i instanceof Number) {
                  System.out.println("It's a number or object!");
                } else if (i instanceof Integer) {
                  System.out.println("It's an integer");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_groupingInstanceofNoReorderSafe_error() {
    // Similar to ifChain_groupingInstanceof_error, but needing no reordering of cases is needed in
    // safe mode, which allows the result to be produced
    assume().that(Runtime.version().feature()).isAtLeast(22);
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s) {
                Integer integer = s == null ? 0 : 1;
                Object i = integer;
                if (i instanceof Float) {
                  System.out.println("It's a float");
                } else if (i instanceof Integer) {
                  System.out.println("It's an integer");
                } else if (i instanceof Number || i instanceof Object) {
                  System.out.println("It's a number or object!");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
"""
class Test {
  public void foo(Suit s) {
    Integer integer = s == null ? 0 : 1;
    Object i = integer;
    switch (i) {
      case Float _ -> System.out.println("It's a float");
      case Integer _ -> System.out.println("It's an integer");
      case Number _, Object _ -> System.out.println("It's a number or object!");
    }
  }
}
""")
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_groupingThreeInstanceofs_error() {
    // Every alternative of the disjunction must be retained, not just the last one
    assume().that(Runtime.version().feature()).isAtLeast(22);
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Object o) {
                if (o instanceof Float) {
                  System.out.println("It's a float");
                } else if (o instanceof Integer) {
                  System.out.println("It's an integer");
                } else if (o instanceof String || o instanceof Boolean || o instanceof Character) {
                  System.out.println("It's one of three things");
                } else {
                  System.out.println("It's something else");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public void foo(Object o) {
                switch (o) {
                  case Float _ -> System.out.println("It's a float");
                  case Integer _ -> System.out.println("It's an integer");
                  case String _, Boolean _, Character _ -> System.out.println("It's one of three things");
                  default -> System.out.println("It's something else");
                }
              }
            }
            """)
        .allowFormattingErrors()
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_groupingParenthesizedInstanceofs_error() {
    // Parentheses regroup the disjunction, but every alternative must still be retained
    assume().that(Runtime.version().feature()).isAtLeast(22);
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Object o) {
                if (o instanceof Float) {
                  System.out.println("It's a float");
                } else if (o instanceof Integer) {
                  System.out.println("It's an integer");
                } else if (o instanceof String || (o instanceof Boolean || o instanceof Character)) {
                  System.out.println("It's one of three things");
                } else {
                  System.out.println("It's something else");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public void foo(Object o) {
                switch (o) {
                  case Float _ -> System.out.println("It's a float");
                  case Integer _ -> System.out.println("It's an integer");
                  case String _, Boolean _, Character _ -> System.out.println("It's one of three things");
                  default -> System.out.println("It's something else");
                }
              }
            }
            """)
        .allowFormattingErrors()
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_groupingInstanceofsOrConstant_noError() {
    // Instanceof patterns still cannot be mixed with constants when there are three alternatives;
    // JLS forbids constants and patterns in the same case label.
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Integer x) {
                if (x == 1) {
                  System.out.println("a");
                } else if (x == 2) {
                  System.out.println("b");
                } else if (x instanceof Number || x instanceof Comparable || x == 5) {
                  System.out.println("c");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_allGroupedInstanceOf_error() {
    assume().that(Runtime.version().feature()).isAtLeast(22);
    // All cases are multiple instanceofs
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Object o) {
                // BUG: Diagnostic contains: This if-chain may be converted into a switch
                if (o instanceof Integer || o instanceof Float) {
                  System.out.println("1");
                } else if (o instanceof Double || o instanceof Long) {
                  System.out.println("2");
                } else if (o instanceof Short || o instanceof Byte) {
                  System.out.println("3");
                } else {
                  System.out.println("4");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_intDuplicateConstantDifferentTypes_fails() {
    // Because 'a' is encoded as 97 (in ASCII), they are both the same (when cast to int)
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(int x) {
                if (x == 'a') {
                  System.out.println("a");
                } else if (x == 97) {
                  System.out.println("97");
                } else if (x == 98) {
                  System.out.println("98");
                }
              }
            }
            """)
        .expectUnchanged()
        .setArgs(ENABLE_MAIN, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_shortDuplicateConstantDifferentTypes_fails() {
    // Because 'a' is encoded as 97 (in ASCII), they are both the same (when cast to short)
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(short x) {
                if (x == 'a') {
                  System.out.println("a");
                } else if (x == 97) {
                  System.out.println("97");
                } else if (x == 98) {
                  System.out.println("98");
                }
              }
            }
            """)
        .expectUnchanged()
        .setArgs(ENABLE_MAIN, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_stringConstantOnObjectSubject_noError() {
    // String constants are not allowed on Object switch expressions, and more generally, non-null
    // constants are only allowed with a limited set of types for the switch expression.
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Object o) {
                if (o instanceof String) {
                  System.out.println("string");
                } else if (o == "a") {
                  System.out.println("a");
                } else if (o instanceof Integer) {
                  System.out.println("integer");
                } else {
                  System.out.println("default");
                }
              }
            }
            """)
        .expectUnchanged()
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_stringConstantOnObjectSubjectFirstBranch_noError() {
    // Non-null constants are disallowed on Object switch expressions even on the first branch.
    // TODO(b/381096427): IfChainToSwitch skips checking the switch subject type on the first
    // branch, so it emits `case "a"` on an `Object` switch. This should be expectUnchanged().
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Object o) {
                if (o == "a") {
                  System.out.println("a");
                } else if (o instanceof Integer i) {
                  System.out.println("integer");
                } else if (o instanceof Double d) {
                  System.out.println("double");
                } else {
                  System.out.println("default");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public void foo(Object o) {
                switch (o) {
                  case "a" -> System.out.println("a");
                  case Integer i -> System.out.println("integer");
                  case Double d -> System.out.println("double");
                  default -> System.out.println("default");
                }
              }
            }
            """)
        // The output does not compile; see above.
        .allowBreakingChanges()
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_instanceOfOrIntConstant_noCrash() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Integer x) {
                if (x instanceof Number || x == 5) {
                  System.out.println("a");
                } else {
                  System.out.println("b");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_instanceOfOrEnumConstant_noCrash() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Object o) {
                if (o instanceof String || o == Suit.HEART) {
                  System.out.println("a");
                } else {
                  System.out.println("b");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_conditionalExpressionConstant_noError() {
    // The ternary expression is not a compile-time constant
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(int x, boolean flag) {
                if (x == (flag ? 1 : 2)) {
                  System.out.println("a");
                } else if (x == 3) {
                  System.out.println("b");
                } else if (x == 4) {
                  System.out.println("c");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_compileTimeConstantParameter_noError() {
    // Although c is annotated with @CompileTimeConstant, it is not a compile-time constant.
    helper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.CompileTimeConstant;

            class Test {
              public void foo(int x, @CompileTimeConstant final int c) {
                if (x == c) {
                  System.out.println("a");
                } else if (x == 3) {
                  System.out.println("b");
                } else if (x == 4) {
                  System.out.println("c");
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_exhaustiveEnumWithTrailingStatements_keepsTrailingStatements() {
    // The trailing AssertionError should be kept.
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit s) {
                if (s == Suit.HEART) {
                  return 1;
                } else if (s == Suit.SPADE) {
                  return 2;
                } else if (s == Suit.DIAMOND) {
                  return 3;
                } else if (s == Suit.CLUB) {
                  return 4;
                }
                System.out.println("not reached today, but reachable as far as javac knows");
                throw new AssertionError();
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit s) {
                switch (s) {
                  case Suit.HEART -> {
                    return 1;
                  }
                  case Suit.SPADE -> {
                    return 2;
                  }
                  case Suit.DIAMOND -> {
                    return 3;
                  }
                  case Suit.CLUB -> {
                    return 4;
                  }
                }
                System.out.println("not reached today, but reachable as far as javac knows");
                throw new AssertionError();
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_exhaustiveEnumInConstructor_keepsBlankFinalAssignment() {
    // BUG (invalid code generated): the checker will delete the last two statements, the second of
    // which is needed to initialize the blank final field `x`. (Failing to initialize a blank
    // final field results in a compile-time error.)
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              final int x;

              Test(Suit s) {
                // BUG: Diagnostic contains: This if-chain may be converted into a switch
                if (s == Suit.HEART) {
                  x = 1;
                  return;
                } else if (s == Suit.SPADE) {
                  x = 2;
                  return;
                } else if (s == Suit.DIAMOND) {
                  x = 3;
                  return;
                } else if (s == Suit.CLUB) {
                  x = 4;
                  return;
                }
                System.out.println("not reached");
                x = 0;
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_exhaustiveEnumInLocalClassInitializer_error() {
    // The enclosing body is the initializer block of the local class `Bar`, which may complete
    // normally, rather than the (non-void) enclosing method `foo`.
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              String foo(Suit s) {
                class Bar {
                  {
                    if (s == Suit.HEART) {
                      throw new AssertionError("heart");
                    } else if (s == Suit.SPADE) {
                      throw new AssertionError("spade");
                    } else if (s == Suit.DIAMOND) {
                      throw new AssertionError("diamond");
                    } else if (s == Suit.CLUB) {
                      throw new AssertionError("club");
                    }
                    System.out.println("Don't delete me");
                    System.out.println("Don't delete me too");
                  }
                }
                return new Bar().toString();
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              String foo(Suit s) {
                class Bar {
                  {
                    switch (s) {
                      case Suit.HEART -> throw new AssertionError("heart");
                      case Suit.SPADE -> throw new AssertionError("spade");
                      case Suit.DIAMOND -> throw new AssertionError("diamond");
                      case Suit.CLUB -> throw new AssertionError("club");
                    }
                    System.out.println("Don't delete me");
                    System.out.println("Don't delete me too");
                  }
                }
                return new Bar().toString();
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_exhaustiveEnumInConstructor_keepsTrailingStatements() {
    // The trailing statements discharge the definite-assignment obligation for the blank final
    // field (JLS 16.9), so they may not be deleted even though every case throws or returns.
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              final int x;

              Test(Suit s) {
                if (s == Suit.HEART) {
                  x = 1;
                  return;
                } else if (s == Suit.SPADE) {
                  x = 2;
                  return;
                } else if (s == Suit.DIAMOND) {
                  x = 3;
                  return;
                } else if (s == Suit.CLUB) {
                  x = 4;
                  return;
                }
                System.out.println("not reached");
                x = 0;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              final int x;

              Test(Suit s) {
                switch (s) {
                  case Suit.HEART -> {
                    x = 1;
                    return;
                  }
                  case Suit.SPADE -> {
                    x = 2;
                    return;
                  }
                  case Suit.DIAMOND -> {
                    x = 3;
                    return;
                  }
                  case Suit.CLUB -> {
                    x = 4;
                    return;
                  }
                }
                System.out.println("not reached");
                x = 0;
              }
            }
            """)
        .allowFormattingErrors()
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_exhaustiveEnumInSwitchExpressionArm_keepsTrailingStatements() {
    // The trailing {@code yield} is the switch expression's only result expression (JLS
    // 15.28.1), so it may not be deleted. The enclosing method is {@code void}, so its reachability
    // says nothing about the reachability of the arm.
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s, int k) {
                int result =
                    switch (k) {
                      default -> {
                        if (s == Suit.HEART) {
                          throw new AssertionError();
                        } else if (s == Suit.SPADE) {
                          throw new AssertionError();
                        } else if (s == Suit.DIAMOND) {
                          throw new AssertionError();
                        } else if (s == Suit.CLUB) {
                          throw new AssertionError();
                        }
                        System.out.println("not reached");
                        yield 0;
                      }
                    };
                System.out.println(result);
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit s, int k) {
                int result =
                    switch (k) {
                      default -> {
                        switch (s) {
                          case Suit.HEART -> throw new AssertionError();
                          case Suit.SPADE -> throw new AssertionError();
                          case Suit.DIAMOND -> throw new AssertionError();
                          case Suit.CLUB -> throw new AssertionError();
                        }
                        System.out.println("not reached");
                        yield 0;
                      }
                    };
                System.out.println(result);
              }
            }
            """)
        .allowFormattingErrors()
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_colonCaseTrailingDeadCode_error() {
    // The statements following the chain live in a colon-style `case`, which holds them directly
    // rather than in a block.  They are dead once the chain becomes an exhaustive switch, so they
    // must be deleted; leaving them would not compile.
    assume().that(Runtime.version().feature()).isAtLeast(22);
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Object o, int k) {
                switch (k) {
                  case 1:
                    if (o instanceof Integer) {
                      throw new AssertionError();
                    } else if (o instanceof String) {
                      throw new AssertionError();
                    } else if (o instanceof Object) {
                      throw new AssertionError();
                    }
                    System.out.println("dead");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public void foo(Object o, int k) {
                switch (k) {
                  case 1:
                    switch (o) {
                      case Integer _ -> throw new AssertionError();
                      case String _ -> throw new AssertionError();
                      case Object _ -> throw new AssertionError();
                    }
                }
              }
            }
            """)
        .allowFormattingErrors()
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_colonCaseTrailingDeadCodeContainsIf_noError() {
    // As above, but the dead statements in the colon-style `case` contain an `if`, which this check
    // may rewrite under a separate finding whose fix would overlap the deletion.
    assume().that(Runtime.version().feature()).isAtLeast(22);
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Object o, int k, int b) {
                switch (k) {
                  case 1:
                    if (o instanceof Integer) {
                      throw new AssertionError();
                    } else if (o instanceof String) {
                      throw new AssertionError();
                    } else if (o instanceof Object) {
                      throw new AssertionError();
                    }
                    System.out.println("dead");
                    if (b == 1) {
                      System.out.println("x");
                    }
                }
              }
            }
            """)
        .expectUnchanged()
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_colonCaseTrailingDeadCodeSafe_error() {
    // Safe mode injects `case null -> {}`, so the switch can still complete normally and the
    // following statements stay reachable.  Nothing is deleted.
    assume().that(Runtime.version().feature()).isAtLeast(22);
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Object o, int k) {
                switch (k) {
                  case 1:
                    if (o instanceof Integer) {
                      throw new AssertionError();
                    } else if (o instanceof String) {
                      throw new AssertionError();
                    } else if (o instanceof Object) {
                      throw new AssertionError();
                    }
                    System.out.println("dead");
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public void foo(Object o, int k) {
                switch (k) {
                  case 1:
                    switch (o) {
                      case Integer _ -> throw new AssertionError();
                      case String _ -> throw new AssertionError();
                      case Object _ -> throw new AssertionError();
                      case null -> {}
                    }
                    System.out.println("dead");
                }
              }
            }
            """)
        .allowFormattingErrors()
        .setArgs(ENABLE_MAIN, ENABLE_SAFE_TRUE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_colonCaseDeadCodeCascadesPastSwitch_error() {
    // Deleting the dead statements in the colon-style `case` leaves the enclosing `switch` unable
    // to complete normally, so the statement after it is dead too and must also be deleted.
    assume().that(Runtime.version().feature()).isAtLeast(22);
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Object o, int k) {
                switch (k) {
                  default:
                    throw new AssertionError();
                  case 1:
                    if (o instanceof Integer) {
                      throw new AssertionError();
                    } else if (o instanceof String) {
                      throw new AssertionError();
                    } else if (o instanceof Object) {
                      throw new AssertionError();
                    }
                    System.out.println("dead");
                }
                System.out.println("afterSwitch");
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public void foo(Object o, int k) {
                switch (k) {
                  default:
                    throw new AssertionError();
                  case 1:
                    switch (o) {
                      case Integer _ -> throw new AssertionError();
                      case String _ -> throw new AssertionError();
                      case Object _ -> throw new AssertionError();
                    }
                }
              }
            }
            """)
        .allowFormattingErrors()
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_colonCaseDeadCodeWithBreak_error() {
    // The dead statements hold the only `break` out of the enclosing `switch`, so deleting them
    // leaves that switch unable to complete normally and the statement after it dead as well.
    assume().that(Runtime.version().feature()).isAtLeast(22);
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Object o, int k, boolean flag) {
                lbl:
                switch (k) {
                  default:
                    throw new AssertionError();
                  case 1:
                    if (o instanceof Integer) {
                      throw new AssertionError();
                    } else if (o instanceof String) {
                      throw new AssertionError();
                    } else if (o instanceof Object) {
                      throw new AssertionError();
                    }
                    while (flag) {
                      break lbl;
                    }
                    System.out.println("dead");
                }
                System.out.println("afterSwitch");
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public void foo(Object o, int k, boolean flag) {
                lbl:
                switch (k) {
                  default:
                    throw new AssertionError();
                  case 1:
                    switch (o) {
                      case Integer _ -> throw new AssertionError();
                      case String _ -> throw new AssertionError();
                      case Object _ -> throw new AssertionError();
                    }
                }
              }
            }
            """)
        .allowFormattingErrors()
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_deadCodeLeavesSurvivingBreak_error() {
    // The `break l` in the other case survives the fix and still exits the loop, so the statement
    // after the loop stays reachable and must be left alone.
    assume().that(Runtime.version().feature()).isAtLeast(22);
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Object o, int x) {
                l:
                while (true) {
                  switch (x) {
                    default:
                      break l;
                    case 1:
                      if (o instanceof Integer) {
                        throw new AssertionError();
                      } else if (o instanceof String) {
                        throw new AssertionError();
                      } else if (o instanceof Object) {
                        throw new AssertionError();
                      }
                      System.out.println("remove me");
                  }
                }
                System.out.println("after");
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public void foo(Object o, int x) {
                l:
                while (true) {
                  switch (x) {
                    default:
                      break l;
                    case 1:
                      switch (o) {
                        case Integer _ -> throw new AssertionError();
                        case String _ -> throw new AssertionError();
                        case Object _ -> throw new AssertionError();
                      }
                  }
                }
                System.out.println("after");
              }
            }
            """)
        .allowFormattingErrors()
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_continueKeepsDoWhileCompletable_error() {
    // Each switch contains a `continue`, which reaches the condition of the enclosing `do`, so the
    // loop can still complete normally and the statement after it stays reachable.  In `foo` the
    // `continue` is in a branch of the chain; in `bar` it is pulled up into the `default` case.  In
    // `baz` and `qux` nothing follows the chain; in `baz` the `continue` is in the last branch,
    // whose `if` has no `else`, and in `qux` it is in an earlier branch.
    assume().that(Runtime.version().feature()).isAtLeast(22);
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Object o, boolean b) {
                do {
                  if (o instanceof Integer) {
                    continue;
                  } else if (o instanceof String) {
                    throw new AssertionError();
                  } else if (o instanceof Object) {
                    throw new AssertionError();
                  }
                  System.out.println("dead");
                } while (b);
                System.out.println("after");
              }

              public void bar(Object o, boolean b) {
                do {
                  if (o instanceof Integer) {
                    throw new AssertionError();
                  } else if (o instanceof String) {
                    throw new AssertionError();
                  } else if (o instanceof Long) {
                    throw new AssertionError();
                  }
                  continue;
                } while (b);
                System.out.println("after");
              }

              public void baz(Object o, boolean b) {
                do {
                  if (o instanceof Integer) {
                    throw new AssertionError();
                  } else if (o instanceof String) {
                    throw new AssertionError();
                  } else if (o instanceof Object) {
                    continue;
                  }
                } while (b);
                System.out.println("after");
              }

              public void qux(Object o, boolean b) {
                do {
                  if (o instanceof Integer) {
                    continue;
                  } else if (o instanceof String) {
                    throw new AssertionError();
                  } else if (o instanceof Object) {
                    throw new AssertionError();
                  }
                } while (b);
                System.out.println("after");
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public void foo(Object o, boolean b) {
                do {
                  switch (o) {
                    case Integer _ -> {
                      continue;
                    }
                    case String _ -> throw new AssertionError();
                    case Object _ -> throw new AssertionError();
                  }
                } while (b);
                System.out.println("after");
              }

              public void bar(Object o, boolean b) {
                do {
                  switch (o) {
                    case Integer _ -> throw new AssertionError();
                    case String _ -> throw new AssertionError();
                    case Long _ -> throw new AssertionError();
                    default -> {
                      continue;
                    }
                  }

                } while (b);
                System.out.println("after");
              }

              public void baz(Object o, boolean b) {
                do {
                  switch (o) {
                    case Integer _ -> throw new AssertionError();
                    case String _ -> throw new AssertionError();
                    case Object _ -> {
                      continue;
                    }
                  }
                } while (b);
                System.out.println("after");
              }

              public void qux(Object o, boolean b) {
                do {
                  switch (o) {
                    case Integer _ -> {
                      continue;
                    }
                    case String _ -> throw new AssertionError();
                    case Object _ -> throw new AssertionError();
                  }
                } while (b);
                System.out.println("after");
              }
            }
            """)
        .allowFormattingErrors()
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  /// Substitute underscore for `unused` variables, if supported.
  private static String maybeChangeToUnnamedVariable(String s) {
    if (Runtime.version().feature() >= 22) {
      return s.replace(" unused", " _");
    } else {
      return s;
    }
  }

  @Test
  public void ifChain_deletedDeclarationUsedInLaterCase_noError() {
    // Converting would make the rest of `case 1` unreachable, so it would be deleted, but `y` is
    // still used by `case 2`
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              int f(int x, Object o) {
                switch (x) {
                  case 1:
                    if (o instanceof String s) {
                      return 1;
                    } else if (o instanceof Integer i) {
                      return 2;
                    } else if (o instanceof Object obj) {
                      return 3;
                    }
                    int y = 5; // Used below!
                    return y;
                  case 2:
                    y = 7;
                    return y;
                  default:
                    return 0;
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .doTest();
  }

  @Test
  public void ifChain_deletedDeclarationUnusedInLaterCase_error() {
    // The rest of `case 1` becomes unreachable and is deleted, including the declaration of `y`,
    // which is safe because no later case refers to it
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              int f(int x, Object o) {
                switch (x) {
                  case 1:
                    if (o instanceof String s) {
                      return 1;
                    } else if (o instanceof Integer i) {
                      return 2;
                    } else if (o instanceof Object obj) {
                      return 3;
                    }
                    int y = 5;
                    return y;
                  case 2:
                    return 7;
                  default:
                    return 0;
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              int f(int x, Object o) {
                switch (x) {
                  case 1:
                    switch (o) {
                      case String s -> {
                        return 1;
                      }
                      case Integer i -> {
                        return 2;
                      }
                      case Object obj -> {
                        return 3;
                      }
                    }
                  case 2:
                    return 7;
                  default:
                    return 0;
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void ifChain_notFirstCase_deletedDeclarationUnusedInLaterCase_error() {
    // Like `ifChain_deletedDeclarationUnusedInLaterCase_error`, but the chain is not in the first
    // case.  Only the cases after `case 2` matter: `case 2` itself refers to `y`, but it is the
    // case from which `y` is deleted, along with that reference
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              int f(int x, Object o) {
                switch (x) {
                  case 1:
                    return 9;
                  case 2:
                    if (o instanceof String s) {
                      return 1;
                    } else if (o instanceof Integer i) {
                      return 2;
                    } else if (o instanceof Object obj) {
                      return 3;
                    }
                    int y = 5;
                    return y;
                  default:
                    return 0;
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              int f(int x, Object o) {
                switch (x) {
                  case 1:
                    return 9;
                  case 2:
                    switch (o) {
                      case String s -> {
                        return 1;
                      }
                      case Integer i -> {
                        return 2;
                      }
                      case Object obj -> {
                        return 3;
                      }
                    }
                  default:
                    return 0;
                }
              }
            }
            """)
        .setArgs(ENABLE_MAIN, DISABLE_SAFE, MIN_CHAIN_LENGTH_3)
        .setFixChooser(IfChainToSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  /// Asserts that there is exactly one suggested fix and returns it.
  ///
  /// Similar to `FixChoosers.FIRST`, but also asserts that there is exactly one fix.
  public static Fix assertOneFixAndChoose(List<Fix> fixes) {
    assertThat(fixes).hasSize(1);
    return fixes.get(0);
  }
}

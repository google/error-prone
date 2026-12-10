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

import com.google.errorprone.BugCheckerRefactoringTestHelper;
import com.google.errorprone.BugCheckerRefactoringTestHelper.FixChoosers;
import com.google.errorprone.CompilationTestHelper;
import com.google.errorprone.fixes.Fix;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

/// Tests for [StatementSwitchToExpressionSwitch].
@RunWith(JUnit4.class)
public final class StatementSwitchToExpressionSwitchTest {
  private static final String SUIT =
      """
      enum Suit {
        HEART,
        SPADE,
        DIAMOND,
        CLUB
      };
      """;
  private final CompilationTestHelper helper =
      CompilationTestHelper.newInstance(StatementSwitchToExpressionSwitch.class, getClass())
          .addSourceLines("Suit.java", SUIT);
  private final BugCheckerRefactoringTestHelper refactoringHelper =
      BugCheckerRefactoringTestHelper.newInstance(
              StatementSwitchToExpressionSwitch.class, getClass())
          .addInputLines("Suit.java", SUIT)
          .expectUnchanged();
  private final BugCheckerRefactoringTestHelper refactoringHelper2 =
      BugCheckerRefactoringTestHelper.newInstance(
              StatementSwitchToExpressionSwitch.class, getClass())
          .addInputLines("Suit.java", SUIT)
          .expectUnchanged();

  @Test
  public void switchByEnum_removesRedundantBreak_error() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit suit) {
                switch (suit) {
                  case HEART /* left comment */ /* and there is more: */ // to end of line
                  :
                    // Explanatory comment
                    System.out.println("the best suit is called the");
                    // Middle comment
                    System.out.println("heart");
                    // Break comment
                    break;
                  // End comment
                  case SPADE:
                  case CLUB:
                  case DIAMOND:
                    System.out.println("non-heart");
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
                  case HEART -> {
                    /* left comment */
                    /* and there is more: */
                    // to end of line
                    // Explanatory comment
                    System.out.println("the best suit is called the");
                    // Middle comment
                    System.out.println("heart");
                    // Break comment
                    // End comment
                  }
                  case SPADE, CLUB, DIAMOND -> System.out.println("non-heart");
                }
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnumWithCompletionAnalysis_removesRedundantBreak_error() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit suit) {
                switch (suit) {
                  // Comment before first case
                  case HEART:
                    // Explanatory comment
                    System.out.println("this block cannot complete normally");
                    {
                      throw new NullPointerException();
                    }
                  case CLUB:
                  case DIAMOND:
                  case SPADE:
                    System.out.println("non-heart");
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
                  case HEART -> {
                    // Comment before first case
                    // Explanatory comment
                    System.out.println("this block cannot complete normally");
                    {
                      throw new NullPointerException();
                    }
                  }
                  case CLUB, DIAMOND, SPADE -> System.out.println("non-heart");
                }
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnumExhaustiveWithoutDefault_removesDefault_error() {
    // The switch covers all enum values and also includes a default clause, so assert that a
    // secondary fix is generated to remove the default clause.
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit suit) {
                switch (suit) {
                  // Comment before first case
                  case HEART:
                    // Explanatory comment
                    System.out.println("this block cannot complete normally");
                    {
                      throw new NullPointerException();
                    }
                  case CLUB:
                  case SPADE:
                  case DIAMOND:
                    System.out.println("non-heart");
                    break;
                  default:
                    System.out.println("default");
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
                  case HEART -> {
                    // Comment before first case
                    // Explanatory comment
                    System.out.println("this block cannot complete normally");
                    {
                      throw new NullPointerException();
                    }
                  }
                  case CLUB, SPADE, DIAMOND -> System.out.println("non-heart");
                  default -> System.out.println("default");
                }
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .setFixChooser(FixChoosers.FIRST)
        .doTest();

    refactoringHelper2
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit suit) {
                switch (suit) {
                  // Comment before first case
                  case HEART:
                    // Explanatory comment
                    System.out.println("this block cannot complete normally");
                    {
                      throw new NullPointerException();
                    }
                  case CLUB:
                  case SPADE:
                  case DIAMOND:
                    System.out.println("non-heart");
                    break;
                  default:
                    System.out.println("default");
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
                  case HEART -> {
                    // Comment before first case
                    // Explanatory comment
                    System.out.println("this block cannot complete normally");
                    {
                      throw new NullPointerException();
                    }
                  }
                  case CLUB, SPADE, DIAMOND -> System.out.println("non-heart");
                }
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .setFixChooser(FixChoosers.SECOND)
        .doTest();
  }

  @Test
  public void switchByEnumCard_combinesCaseComments_error() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit suit) {
                switch (suit) {
                  case HEART:
                    System.out.println("heart2");
                    break;
                  case /* sparkly */ DIAMOND /* Sparkly */:
                  // Empty block comment 1
                  // Fall through
                  case SPADE:
                  // Empty block comment 2
                  case CLUB:
                    // Start of block comment 1
                    System.out.println("what's not a heart is ");
                    System.out.println("everything else");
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
                  case HEART -> System.out.println("heart2");
                  case DIAMOND, SPADE, CLUB -> {
                    /* sparkly */
                    /* Sparkly */
                    // Empty block comment 1
                    // Empty block comment 2
                    // Start of block comment 1
                    System.out.println("what's not a heart is ");
                    System.out.println("everything else");
                  }
                }
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnumCard2_removesRedundantBreaks_error() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit suit) {
                switch (suit) {
                  case HEART:
                    System.out.println("heart");
                    // Pre break comment
                    break;
                  // Post break comment
                  case DIAMOND:
                    // Diamond break comment
                    break;
                  case SPADE:
                  case CLUB:
                    System.out.println("everything else");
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
                  case HEART -> System.out.println("heart");
                  // Pre break comment
                  // Post break comment
                  case DIAMOND -> {
                    // Diamond break comment
                  }
                  case SPADE, CLUB -> System.out.println("everything else");
                }
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnumCard_onlyExpressionsAndThrowAreBraceless_error() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit suit) {
                for (; ; ) {
                  switch (suit) {
                    case HEART:
                      System.out.println("heart");
                      break;
                    case DIAMOND:
                      continue;
                    case SPADE:
                      return;
                    case CLUB:
                      throw new AssertionError();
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
                for (; ; ) {
                  switch (suit) {
                    case HEART -> System.out.println("heart");
                    case DIAMOND -> {
                      continue;
                    }
                    case SPADE -> {
                      return;
                    }
                    case CLUB -> throw new AssertionError();
                  }
                }
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchFallsThruToDefault_noError() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit suit) {
                switch (suit) {
                  case HEART:
                    System.out.println("heart");
                    break;
                  case DIAMOND:
                    break;
                  case SPADE:
                  default:
                    System.out.println("spade or club");
                }
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .doTest();
  }

  @Test
  public void switchFallsThruFromDefault_noError() {
    // Placing default in the middle of the switch is not recommended, but is valid Java
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit suit) {
                switch (suit) {
                  case HEART:
                    System.out.println("heart");
                    break;
                  case DIAMOND:
                    System.out.println("diamond");
                  default:
                    System.out.println("club");
                    break;
                  case SPADE:
                    System.out.println("spade");
                }
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .doTest();
  }

  @Test
  public void switchWithDefaultInMiddle_error() {
    // Placing default in the middle of the switch is not recommended, but is valid Java
    // This check does not attempt to re-order cases, for example to move the default to the end, as
    // this scope is delegated to other tests e.g. SwitchDefault
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit suit) {
                switch (suit) {
                  case HEART:
                    System.out.println("heart");
                    break;
                  case DIAMOND:
                    System.out.println("diamond");
                    return;
                  default /* comment: */:
                    System.out.println("club");
                    break;
                  case SPADE:
                    System.out.println("spade");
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
                  case HEART -> System.out.println("heart");
                  case DIAMOND -> {
                    System.out.println("diamond");
                    return;
                  }
                  default ->
                      /* comment: */
                      System.out.println("club");
                  case SPADE -> System.out.println("spade");
                }
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchWithLabelledBreak_error() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit suit) {
                outer:
                for (; ; ) {
                  switch (suit) {
                    case HEART:
                      System.out.println("will return");
                      return;
                    case DIAMOND:
                      break outer;
                    case SPADE:
                    case CLUB:
                      System.out.println("everything else");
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
                outer:
                for (; ; ) {
                  switch (suit) {
                    case HEART -> {
                      System.out.println("will return");
                      return;
                    }
                    case DIAMOND -> {
                      break outer;
                    }
                    case SPADE, CLUB -> System.out.println("everything else");
                  }
                }
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_statementSwitchWithMultipleExpressions_error() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit suit) {
                switch (suit) {
                  case HEART:
                    System.out.println("will return");
                    return;
                  case DIAMOND:
                  case SPADE, CLUB:
                    System.out.println("everything else");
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
                  case HEART -> {
                    System.out.println("will return");
                    return;
                  }
                  case DIAMOND, SPADE, CLUB -> System.out.println("everything else");
                }
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnumCardWithThrow_error() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit suit) {
                // BUG: Diagnostic contains:
                switch (suit) {
                  case HEART:
                    System.out.println("will return");
                    return;
                  case DIAMOND:
                    break;
                  case SPADE:
                  case CLUB:
                    System.out.println("everything else");
                }
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .doTest();
  }

  @Test
  public void switchInSwitch_error() {
    // Only the outer "switch" should generate a finding
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit suit) {
                // BUG: Diagnostic contains:
                switch (suit) {
                  case HEART:
                    switch (suit) {
                      case HEART:
                      case SPADE:
                        System.out.println("non-default");
                        break;
                      default:
                        System.out.println("do nothing");
                    }
                    break;
                  case DIAMOND:
                    break;
                  case SPADE:
                  case CLUB:
                    System.out.println("everything else");
                }
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .doTest();
  }

  @Test
  public void switchByEnumCardWithReturnNested1_error() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit suit) {
                switch (suit) {
                  case HEART:
                    System.out.println("heart");
                    break;
                  case DIAMOND:
                    {
                      System.out.println("nested1");
                      break;
                    }
                  case SPADE:
                  case CLUB:
                    System.out.println("everything else");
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
                  case HEART -> System.out.println("heart");
                  case DIAMOND -> System.out.println("nested1");
                  case SPADE, CLUB -> System.out.println("everything else");
                }
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnumCardWithReturnNested2_error() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit suit) {
                // BUG: Diagnostic contains:
                switch (suit) {
                  case HEART:
                    System.out.println("heart");
                    break;
                  case DIAMOND:
                    {
                      System.out.println("nested2a");
                      {
                        System.out.println("nested2b");
                        break;
                      }
                    }
                  case SPADE:
                  case CLUB:
                    System.out.println("everything else");
                }
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .doTest();
  }

  @Test
  public void switchByEnumWithConditionalControl_noError() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit suit) {
                switch (suit) {
                  case HEART:
                    System.out.println("heart");
                    if (true) {
                      break;
                    }
                  case DIAMOND:
                    break;
                  case SPADE:
                  case CLUB:
                    System.out.println("everything else");
                }
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .doTest();
  }

  @Test
  public void switchByEnumWithLambda_noError() {
    helper
        .addSourceLines(
            "Test.java",
            """
            import java.util.function.Function;

            class Test {
              public void foo(Suit suit) {
                switch (suit) {
                  case HEART:
                    System.out.println("heart");
                    // Last statement in the HEART block is a return, but we don't want to conclude that
                    // the block has definite control flow based on that
                    Function<Integer, Integer> x =
                        (i) -> {
                          while (true) {
                            break;
                          }
                          return i;
                        };
                  case DIAMOND:
                    break;
                  case SPADE:
                  case CLUB:
                    System.out.println("everything else");
                }
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .doTest();
  }

  @Test
  public void singleCaseConvertible_error() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit suit) {
                // BUG: Diagnostic contains:
                switch (suit) {
                  case HEART:
                    System.out.println("heart");
                    break;
                }
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .doTest();
  }

  @Test
  public void emptyExpressionSwitchCases_noMatch() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              void foo(int value) {
                switch (value) {
                  case 0 -> {}
                  default -> {}
                }
              }
            }
            """)
        .doTest();
  }

  @Test
  public void nonEmptyExpressionSwitchCases_noMatch() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              void foo(int value) {
                switch (value) {
                  case 0 -> System.out.println("zero");
                  default -> {
                    System.out.println("non-zero");
                  }
                }
              }
            }
            """)
        .doTest();
  }

  @Test
  public void dynamicWithThrowableDuringInitializationFromMethod_noMatch() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              Throwable foo = bar();

              private static Throwable bar() {
                return new NullPointerException("initialized with return value");
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .doTest();
  }

  @Test
  public void switchByEnum_exampleInDocumentation_error() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              private void foo(Suit suit) {
                switch (suit) {
                  case HEART:
                    System.out.println("Red hearts");
                    break;
                  case DIAMOND:
                    System.out.println("Red diamonds");
                    break;
                  case SPADE:
                  // Fall through
                  case CLUB:
                    bar();
                    System.out.println("Black suit");
                }
              }

              private void bar() {}
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              private void foo(Suit suit) {
                switch (suit) {
                  case HEART -> System.out.println("Red hearts");
                  case DIAMOND -> System.out.println("Red diamonds");
                  case SPADE, CLUB -> {
                    bar();
                    System.out.println("Black suit");
                  }
                }
              }

              private void bar() {}
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_caseHasOnlyComments_error() {
    // When a case is solely comments, we should still try to convert the switch using braceless
    // syntax
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              private void foo(Suit suit) {
                switch (suit) {
                  case HEART:
                  // A comment here
                  // more comments.
                  case DIAMOND:
                    // Diamond comment
                    System.out.println("Heart or diamond");
                    break;
                  case SPADE:
                  // Fall through
                  case CLUB:
                    bar();
                    System.out.println("Black suit");
                }
              }

              private void bar() {}
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              private void foo(Suit suit) {
                switch (suit) {
                  case HEART, DIAMOND ->
                      // A comment here
                      // more comments.
                      // Diamond comment
                      System.out.println("Heart or diamond");
                  case SPADE, CLUB -> {
                    bar();
                    System.out.println("Black suit");
                  }
                }
              }

              private void bar() {}
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_accumulatedComments_error() {
    // Comments should be aggregated across multiple cases
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              private void foo(Suit suit) {
                switch (suit) {
                  case /* red */ HEART:
                  // A comment here
                  // more comments.
                  case /* red */ DIAMOND:
                  // Diamonds comment
                  case /* black */ SPADE:
                  // Spades comment
                  case /* black */ CLUB:
                    bar();
                    System.out.println("Any suit");
                }
              }

              private void bar() {}
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              private void foo(Suit suit) {
                switch (suit) {
                  case HEART, DIAMOND, SPADE, CLUB -> {
                    /* red */
                    // A comment here
                    // more comments.
                    /* red */
                    // Diamonds comment
                    /* black */
                    // Spades comment
                    /* black */
                    bar();
                    System.out.println("Any suit");
                  }
                }
              }

              private void bar() {}
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_surroundingBracesCannotRemove_error() {
    // Can't remove braces around HEART because break statements are not a member of
    // KINDS_CONVERTIBLE_WITHOUT_BRACES
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit suit) {
                switch (suit) {
                  case HEART:
                    {
                      // The quick brown fox, jumps over the lazy dog, etc.
                      break;
                    }

                  default:
                    {
                      throw new RuntimeException("Invalid type.");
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
                  case HEART -> {
                    // The quick brown fox, jumps over the lazy dog, etc.
                  }
                  default -> throw new RuntimeException("Invalid type.");
                }
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_surroundingBracesEmpty_error() {
    // Test handling of cases with surrounding braces that are empty.  The braces around HEART
    // can be removed because throw is a member of KINDS_CONVERTIBLE_WITHOUT_BRACES.
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit suit) {
                switch (suit) {
                  case HEART:
                    {
                      // The quick brown fox, jumps over the lazy dog, etc.
                      throw new RuntimeException("Invalid.");
                    }

                  default:
                    {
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
                  case HEART ->
                      // The quick brown fox, jumps over the lazy dog, etc.
                      throw new RuntimeException("Invalid.");
                  default -> {}
                }
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_afterReturnComments_error() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                switch (suit) {
                  case HEART:
                    // before return comment
                    return 123;
                  // after return comment
                  /* more comments */
                  default:
                    // default comment
                }
                return 0;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                switch (suit) {
                  case HEART -> {
                    // before return comment
                    return 123;
                    // after return comment
                    /* more comments */
                  }
                  default -> {
                    // default comment
                  }
                }
                return 0;
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void i4222() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            public class Test {
              public static void main(String[] args) {
                switch (args.length) {
                  case 0:
                    {
                      System.out.println(0);
                      break;
                    }
                  case 1:
                    System.out.println(1);
                    break;
                  case 2:
                    System.out.println(2);
                    System.out.println(2);
                    break;
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            public class Test {
              public static void main(String[] args) {
                switch (args.length) {
                  case 0 -> System.out.println(0);
                  case 1 -> System.out.println(1);
                  case 2 -> {
                    System.out.println(2);
                    System.out.println(2);
                  }
                }
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=true")
        .doTest();
  }

  @Test
  public void switchOnString_patterns_error() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            public class Test {
              public static void main(String[] args) {
                switch (args[0]) {
                  case String s
                  when s.startsWith("a sale"):
                    {
                      System.out.println("it all starts with a sale");
                      break;
                    }
                  case "one":
                    System.out.println("one");
                    break;
                  case "two", "three":
                    System.out.println("two or three");
                    break;
                  case String s:
                    System.out.println("some other string");
                    break;
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            public class Test {
              public static void main(String[] args) {
                switch (args[0]) {
                  case String s when s.startsWith("a sale") -> System.out.println("it all starts with a sale");
                  case "one" -> System.out.println("one");
                  case "two", "three" -> System.out.println("two or three");
                  case String s -> System.out.println("some other string");
                }
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=true")
        .doTest();
  }

  @Test
  public void unnecessaryBreaks() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            public class Test {
              public static void main(String[] args) {
                switch (args.length) {
                  case 0:
                    System.out.println(0);
                    break;
                  default:
                    // hello
                    // world
                    break;
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            public class Test {
              public static void main(String[] args) {
                switch (args.length) {
                  case 0 -> System.out.println(0);
                  default -> {
                    // hello
                    // world
                  }
                }
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=true")
        .doTest();
  }

  /**********************************
   *
   * Return switch test cases
   *
   **********************************/

  @Test
  public void switchByEnum_returnSwitch_error() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int invoke() {
                return 123;
              }

              public int foo(Suit suit) {
                switch (suit) {
                  case HEART:
                  case DIAMOND:
                    return invoke();
                  case SPADE:
                    throw new RuntimeException();
                  default:
                    throw new NullPointerException();
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int invoke() {
                return 123;
              }

              public int foo(Suit suit) {
                return switch (suit) {
                  case HEART, DIAMOND -> invoke();
                  case SPADE -> throw new RuntimeException();
                  default -> throw new NullPointerException();
                };
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableReturnSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_multipleStatementsAndTheLastNotReturn_error() {

    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                switch (suit) {
                  case HEART:
                  case DIAMOND:
                    return 1;
                  case SPADE:
                    System.out.println("hello");
                    throw new RuntimeException();
                  default:
                    throw new NullPointerException();
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                return switch (suit) {
                  case HEART, DIAMOND -> 1;
                  case SPADE -> {
                    System.out.println("hello");
                    throw new RuntimeException();
                  }
                  default -> throw new NullPointerException();
                };
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableReturnSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_casePatternAndGuard_error() {

    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                switch (suit) {
                  case HEART:
                  case DIAMOND:
                    return 1;
                  case SPADE:
                    System.out.println("spade");
                    throw new RuntimeException();
                  case CLUB:
                    throw new NullPointerException();
                  case Suit s
                  when s == Suit.HEART:
                    throw new NullPointerException();
                  default:
                    throw new NullPointerException();
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                return switch (suit) {
                  case HEART, DIAMOND -> 1;
                  case SPADE -> {
                    System.out.println("spade");
                    throw new RuntimeException();
                  }
                  case CLUB -> throw new NullPointerException();
                  case Suit s when s == Suit.HEART -> throw new NullPointerException();
                  default -> throw new NullPointerException();
                };
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableReturnSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(FixChoosers.FIRST)
        .doTest();

    refactoringHelper2
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                switch (suit) {
                  case HEART:
                  case DIAMOND:
                    return 1;
                  case SPADE:
                    System.out.println("spade");
                    throw new RuntimeException();
                  case CLUB:
                    throw new NullPointerException();
                  case Suit s
                  when s == Suit.HEART:
                    throw new NullPointerException();
                  default:
                    throw new NullPointerException();
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                return switch (suit) {
                  case HEART, DIAMOND -> 1;
                  case SPADE -> {
                    System.out.println("spade");
                    throw new RuntimeException();
                  }
                  case CLUB -> throw new NullPointerException();
                  case Suit s when s == Suit.HEART -> throw new NullPointerException();
                };
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableReturnSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(FixChoosers.SECOND)
        .doTest();
  }

  @Test
  public void switchByEnum_middleNullCase_noError() {
    // The HEART case cannot be grouped with the null case per Java syntax
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public int invoke() {
                return 123;
              }

              public int foo(Suit suit) {
                switch (suit) {
                  case HEART:
                  case null:
                  case DIAMOND:
                    return invoke();
                  case SPADE:
                    throw new RuntimeException();
                  case CLUB:
                    throw new NullPointerException();
                }
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableReturnSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .doTest();
  }

  @Test
  public void switchByEnum_firstNullCase_noError() {
    // The null case cannot be grouped with a following regular case per Java syntax
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                switch (suit) {
                  case null:
                  case DIAMOND:
                    return 123;
                  case SPADE:
                    throw new RuntimeException("Spade");
                  case HEART:
                    throw new RuntimeException("Heart");
                  case CLUB:
                    throw new NullPointerException("Club");
                }
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableReturnSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .doTest();
  }

  @Test
  public void switchByEnum_nullGroupedWithDefault_error() { // Null can be grouped with default
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                switch (suit) {
                  case HEART:
                  case DIAMOND:
                    return 1;
                  case SPADE:
                    System.out.println("hello");
                    throw new RuntimeException();
                  case null:
                  default:
                    throw new NullPointerException();
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                return switch (suit) {
                  case HEART, DIAMOND -> 1;
                  case SPADE -> {
                    System.out.println("hello");
                    throw new RuntimeException();
                  }
                  case null, default -> throw new NullPointerException();
                };
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableReturnSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnumReturnSwitch_nullDefaultSameProduction_error() {
    // Null can be grouped together with default in a single SwitchLabelProduction in Java 21+
    // as `case null [, default]`
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                switch (suit) {
                  case HEART:
                  case DIAMOND:
                    return 1;
                  case SPADE, CLUB:
                    System.out.println("hello");
                    throw new RuntimeException();
                  case null, default:
                    throw new NullPointerException();
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                return switch (suit) {
                  case HEART, DIAMOND -> 1;
                  case SPADE, CLUB -> {
                    System.out.println("hello");
                    throw new RuntimeException();
                  }
                  case null, default -> throw new NullPointerException();
                };
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableReturnSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .doTest();

    refactoringHelper2
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                switch (suit) {
                  case HEART:
                  case DIAMOND:
                    return 1;
                  case SPADE, CLUB:
                    System.out.println("hello");
                    throw new RuntimeException();
                  case null, default:
                    throw new NullPointerException();
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                return switch (suit) {
                  case HEART, DIAMOND -> 1;
                  case SPADE, CLUB -> {
                    System.out.println("hello");
                    throw new RuntimeException();
                  }
                  case null -> throw new NullPointerException();
                };
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableReturnSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(FixChoosers.SECOND)
        .doTest();
  }

  @Test
  public void switchByEnum_middleNullCase3_error() {
    // null case is converted without being grouped with default
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                switch (suit) {
                  case HEART:
                  case DIAMOND:
                    return 1;
                  case SPADE:
                    System.out.println("hello");
                    throw new RuntimeException();
                  case null:
                    throw new RuntimeException("single null case");
                  default:
                    throw new NullPointerException();
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                return switch (suit) {
                  case HEART, DIAMOND -> 1;
                  case SPADE -> {
                    System.out.println("hello");
                    throw new RuntimeException();
                  }
                  case null -> throw new RuntimeException("single null case");
                  default -> throw new NullPointerException();
                };
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableReturnSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_returnSwitchWithShouldNeverHappen_error() {

    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int invoke() {
                return 123;
              }

              public int foo(Suit suit) {
                switch (suit) {
                  case HEART:
                  case DIAMOND:
                    return invoke();
                  case SPADE:
                    throw new RuntimeException();
                  case CLUB:
                    throw new NullPointerException();
                }
                // This should never happen
                int z = invoke();
                z++;
                throw new RuntimeException("Switch was not exhaustive at runtime " + z);
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int invoke() {
                return 123;
              }

              public int foo(Suit suit) {
                return switch (suit) {
                  case HEART, DIAMOND -> invoke();
                  case SPADE -> throw new RuntimeException();
                  case CLUB -> throw new NullPointerException();
                };
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableReturnSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_returnSwitchCommentsBeforeFirstCase_errorAndRetained() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int invoke() {
                return 123;
              }

              public int foo(Suit suit) {
                switch (suit) {
                  // Abracadabra
                  /* foo */ case HEART:
                  // Card trick
                  case DIAMOND:
                    return invoke();
                  case SPADE:
                    throw new RuntimeException();
                  case CLUB:
                    throw new NullPointerException();
                }
                // This should never happen
                int z = invoke();
                z++;
                throw new RuntimeException("Switch was not exhaustive at runtime " + z);
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int invoke() {
                return 123;
              }

              public int foo(Suit suit) {
                return switch (suit) {
                  case HEART, DIAMOND ->
                      // Abracadabra
                      /* foo */
                      // Card trick
                      invoke();
                  case SPADE -> throw new RuntimeException();
                  case CLUB -> throw new NullPointerException();
                };
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableReturnSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_switchInReturnSwitchWithShouldNeverHappen_noError() {
    // No error because the inner switch is the only fixable one
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public int invoke() {
                return 123;
              }

              public int foo(Suit suit) {
                switch (suit) {
                  case HEART:
                    System.out.println("hi");
                    switch (suit) {
                      case HEART:
                      case DIAMOND:
                        return invoke();
                      case SPADE:
                        throw new RuntimeException();
                      case CLUB:
                        throw new NullPointerException();
                    }
                    // This should never happen
                    int z = invoke();
                    z++;
                    throw new RuntimeException("Switch was not exhaustive at runtime " + z);

                  default:
                    System.out.println("default");
                    return 0;
                }
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableReturnSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .doTest();
  }

  @Test
  public void switchByEnum_exhaustiveWithDefault_error() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int invoke() {
                return 123;
              }

              public int foo(Suit suit) {
                String z = "dkfj";
                switch (z) {
                  case "":
                  case "DIAMOND":
                  // Custom comment
                  case "SPADE":
                    return invoke();
                  default:
                    return 2;
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int invoke() {
                return 123;
              }

              public int foo(Suit suit) {
                String z = "dkfj";
                return switch (z) {
                  case "", "DIAMOND", "SPADE" ->
                      // Custom comment
                      invoke();
                  default -> 2;
                };
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableReturnSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_defaultFallThru_noError() {
    // No error because default doesn't return anything within its block
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public int invoke() {
                return 123;
              }

              public int foo(Suit suit) {
                switch (suit) {
                  case HEART:
                  case DIAMOND:
                    return invoke();
                  case SPADE:
                    throw new RuntimeException();
                  default:
                    // Fall through
                }
                return -2;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableReturnSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .doTest();
  }

  @Test
  public void switchByEnum_alwaysThrows_noError() {
    // Every case throws, thus no type for return switch
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public int invoke() {
                return 123;
              }

              public int foo(Suit suit) {
                switch (suit) {
                  case HEART:
                  case DIAMOND:
                    throw new NullPointerException();
                  case SPADE:
                    throw new RuntimeException();
                  default:
                    throw new NullPointerException();
                }
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableReturnSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .doTest();
  }

  @Test
  public void switchByEnum_returnSwitchWithShouldNeverHappen_errorAndRemoveShouldNeverHappen() {
    // The switch has a case for each enum and "should never happen" error handling for code after
    // the switch in the same block. The "should never happen" code should be removed.
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int invoke() {
                return 123;
              }

              public int foo(Suit suit) {
                System.out.println("don't delete 0");
                if (invoke() > 0) {
                  System.out.println("don't delete 1");
                  // Preceding comment
                  switch (suit) {
                    case HEART /* lhs comment */: // rhs comment
                    // Fall through
                    case DIAMOND:
                      return invoke();
                    case SPADE:
                      throw new RuntimeException();
                    case CLUB:
                      throw new NullPointerException();
                  }
                  // Custom comment - should never happen
                  int z = invoke(/* block comment 0 */ );
                  // Custom comment 2
                  {
                    z++;
                  }
                  throw new RuntimeException("Switch was not exhaustive at runtime " + z);
                }
                System.out.println("don't delete 2");
                return 0;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int invoke() {
                return 123;
              }

              public int foo(Suit suit) {
                System.out.println("don't delete 0");
                if (invoke() > 0) {
                  System.out.println("don't delete 1");
                  // Preceding comment
                  return switch (suit) {
                    case HEART, DIAMOND ->
                        /* lhs comment */
                        // rhs comment
                        invoke();
                    case SPADE -> throw new RuntimeException();
                    case CLUB -> throw new NullPointerException();
                  };
                }
                System.out.println("don't delete 2");
                return 0;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableReturnSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_deadCodeAnalysis_error() {
    // Code after the return switch in the same block should be removed, as well as certain code in
    // the parent block(s)
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                System.out.println("don't delete 0");
                try {
                  System.out.println("don't delete 1");
                  System.out.println("don't delete 11");
                  switch (suit) {
                    case HEART:
                    case DIAMOND:
                    case SPADE:
                      return 1;
                    case CLUB:
                      throw new NullPointerException();
                  }
                  System.out.println("delete me");
                } catch (Throwable e) {
                  throw new RuntimeException("rethrew");
                }

                // Becomes unreachable
                System.out.println("uh-oh");
                return -1;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                System.out.println("don't delete 0");
                try {
                  System.out.println("don't delete 1");
                  System.out.println("don't delete 11");
                  return switch (suit) {
                    case HEART, DIAMOND, SPADE -> 1;
                    case CLUB -> throw new NullPointerException();
                  };
                } catch (Throwable e) {
                  throw new RuntimeException("rethrew");
                }
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableReturnSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_deadCodeAnalysis2_error() {
    // This test case is similar to switchByEnum_deadCodeAnalysis_error, but with additional
    // complexity and language elements such as synchronized(), if(), ...
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              int x = 3;

              public int foo(Suit suit) {
                if (x < 4) {
                  try {
                    System.out.println("don't delete 0");
                    synchronized (this) {
                      try {
                        System.out.println("don't delete 1");
                        System.out.println("don't delete 11");
                        switch (suit) {
                          case HEART:
                          case DIAMOND:
                          case SPADE:
                            return 1;
                          case CLUB:
                            throw new NullPointerException();
                        }
                        System.out.println("delete me");
                      } catch (Throwable e) {
                        throw new RuntimeException("rethrew");
                      }
                    }

                    // Becomes unreachable
                    System.out.println("uh-oh");
                  } catch (Throwable e) {
                    throw new RuntimeException("rethrew");
                  }
                  // Also becomes unreachable
                  System.out.println("delete me too");
                  System.out.println("delete me three");
                  return 3;
                }
                System.out.println("I'm always reachable");
                return 4;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              int x = 3;

              public int foo(Suit suit) {
                if (x < 4) {
                  try {
                    System.out.println("don't delete 0");
                    synchronized (this) {
                      try {
                        System.out.println("don't delete 1");
                        System.out.println("don't delete 11");
                        return switch (suit) {
                          case HEART, DIAMOND, SPADE -> 1;
                          case CLUB -> throw new NullPointerException();
                        };
                      } catch (Throwable e) {
                        throw new RuntimeException("rethrew");
                      }
                    }
                  } catch (Throwable e) {
                    throw new RuntimeException("rethrew");
                  }
                }
                System.out.println("I'm always reachable");
                return 4;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableReturnSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_returnSwitchWithAllEnumValuesAndDefault_errorRemoveDefault() {
    // The return switch has a case for each enum value *and* a default case handler.   This test
    // asserts that a secondary fix is proposed to remove the default case.  Note that the original
    // code cannot have a "should never happen" (after the statement switch) because the compiler
    // will deduce that such code is unreachable.

    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int invoke() {
                return 123;
              }

              public int foo(Suit suit) {
                System.out.println("don't delete 0");
                if (invoke() > 0) {
                  System.out.println("don't delete 1");
                  // Preceding comment
                  switch (suit) {
                    case HEART /* lhs comment */: // rhs comment
                    // Fall through
                    case DIAMOND:
                      return invoke();
                    case SPADE:
                      throw new RuntimeException();
                    case CLUB:
                      throw new NullPointerException();
                    default:
                      throw new NullPointerException();
                  }
                  // Trailing comment
                }
                System.out.println("don't delete 2");
                return 0;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int invoke() {
                return 123;
              }

              public int foo(Suit suit) {
                System.out.println("don't delete 0");
                if (invoke() > 0) {
                  System.out.println("don't delete 1");
                  // Preceding comment
                  return switch (suit) {
                    case HEART, DIAMOND ->
                        /* lhs comment */
                        // rhs comment
                        invoke();
                    case SPADE -> throw new RuntimeException();
                    case CLUB -> throw new NullPointerException();
                    default -> throw new NullPointerException();
                  };
                  // Trailing comment
                }
                System.out.println("don't delete 2");
                return 0;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableReturnSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(FixChoosers.FIRST)
        .doTest();

    refactoringHelper2
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int invoke() {
                return 123;
              }

              public int foo(Suit suit) {
                System.out.println("don't delete 0");
                if (invoke() > 0) {
                  System.out.println("don't delete 1");
                  // Preceding comment
                  switch (suit) {
                    case HEART /* lhs comment */: // rhs comment
                    // Fall through
                    case DIAMOND:
                      return invoke();
                    case SPADE:
                      throw new RuntimeException();
                    case CLUB:
                      throw new NullPointerException();
                    default:
                      throw new NullPointerException();
                  }
                }
                System.out.println("don't delete 2");
                return 0;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int invoke() {
                return 123;
              }

              public int foo(Suit suit) {
                System.out.println("don't delete 0");
                if (invoke() > 0) {
                  System.out.println("don't delete 1");
                  // Preceding comment
                  return switch (suit) {
                    case HEART, DIAMOND ->
                        /* lhs comment */
                        // rhs comment
                        invoke();
                    case SPADE -> throw new RuntimeException();
                    case CLUB -> throw new NullPointerException();
                  };
                }
                System.out.println("don't delete 2");
                return 0;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableReturnSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(FixChoosers.SECOND)
        .doTest();
  }

  @Test
  public void switchByEnum_returnSwitchWithAllEnumValues_retainTrailingLintComment() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                // LINT.
                switch (suit) {
                  case HEART:
                    return 1;
                  case DIAMOND:
                    return 2;
                  case SPADE:
                    return 3;
                  case CLUB:
                    return 4;
                }
                // LINT.
                throw new AssertionError("unreachable!");
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                // LINT.
                return switch (suit) {
                  case HEART -> 1;
                  case DIAMOND -> 2;
                  case SPADE -> 3;
                  case CLUB -> 4;
                };
                // LINT.

              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableReturnSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .doTest();
  }

  @Test
  public void switchByEnum_returnSwitchNoFollowingStatementsInBlock_errorAndNoRemoval() {
    // The switch is exhaustive but doesn't have any statements immediately following it in the
    // lowest ancestor statement block
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int invoke() {
                return 123;
              }

              public int foo(Suit suit) {
                System.out.println("don't delete 0");
                if (invoke() > 0) {
                  System.out.println("don't delete 1");
                  // Preceding comment
                  switch (suit) {
                    case HEART /* lhs comment */: // rhs comment
                    // Fall through
                    case DIAMOND:
                      return invoke();
                    case SPADE:
                      throw new RuntimeException();
                    case CLUB:
                      throw new NullPointerException();
                  }
                }
                // Custom comment - should never happen because invoke returns 123
                int z = invoke(/* block comment 0 */ );
                {
                  z++;
                }
                throw new RuntimeException("Invoke <= 0 at runtime ");
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int invoke() {
                return 123;
              }

              public int foo(Suit suit) {
                System.out.println("don't delete 0");
                if (invoke() > 0) {
                  System.out.println("don't delete 1");
                  // Preceding comment
                  return switch (suit) {
                    case HEART, DIAMOND ->
                        /* lhs comment */
                        // rhs comment
                        invoke();
                    case SPADE -> throw new RuntimeException();
                    case CLUB -> throw new NullPointerException();
                  };
                }
                // Custom comment - should never happen because invoke returns 123
                int z = invoke(/* block comment 0 */ );
                {
                  z++;
                }
                throw new RuntimeException("Invoke <= 0 at runtime ");
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableReturnSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_returnSwitchInLoopWithBreak_keepsReturnAfterLoop() {
    // The statement after the switch becomes unreachable and is deleted.  The `break` before the
    // switch survives the fix and still exits the loop, so the loop can still complete normally
    // and the `return` after it stays reachable, and required.
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit, boolean b) {
                while (true) {
                  if (b) {
                    break;
                  }
                  switch (suit) {
                    case HEART:
                    case DIAMOND:
                      return 1;
                    case SPADE:
                      return 2;
                    case CLUB:
                      return 3;
                  }
                  System.out.println("unreachable after the fix");
                }
                return 0;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit, boolean b) {
                while (true) {
                  if (b) {
                    break;
                  }
                  return switch (suit) {
                    case HEART, DIAMOND -> 1;
                    case SPADE -> 2;
                    case CLUB -> 3;
                  };
                }
                return 0;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableReturnSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_returnSwitchInDoWhileWithContinue_keepsReturnAfterLoop() {
    // The statement after the switch becomes unreachable and is deleted.  The `continue` before
    // the switch survives the fix and still reaches the condition of the `do` loop, so the loop
    // can still complete normally and the `return` after it stays reachable, and required.
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit, boolean b) {
                do {
                  if (b) {
                    continue;
                  }
                  switch (suit) {
                    case HEART:
                    case DIAMOND:
                      return 1;
                    case SPADE:
                      return 2;
                    case CLUB:
                      return 3;
                  }
                  System.out.println("unreachable after the fix");
                } while (b);
                return 0;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit, boolean b) {
                do {
                  if (b) {
                    continue;
                  }
                  return switch (suit) {
                    case HEART, DIAMOND -> 1;
                    case SPADE -> 2;
                    case CLUB -> 3;
                  };
                } while (b);
                return 0;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableReturnSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_returnSwitchFollowedByConvertibleSwitch_convertsOnlyTheSecond() {
    // Converting the first switch would make the second one unreachable and delete it, but the
    // second switch gets its own finding, whose fix rewrites it.  Fixes that overlap like that
    // cannot both be applied, so the first switch is not converted.
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit, Suit other) {
                switch (suit) {
                  case HEART:
                  case DIAMOND:
                    return 1;
                  case SPADE:
                    return 2;
                  case CLUB:
                    return 3;
                }
                switch (other) {
                  case HEART:
                  case DIAMOND:
                    return 4;
                  case SPADE:
                    return 5;
                  case CLUB:
                    return 6;
                }
                return 0;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit, Suit other) {
                switch (suit) {
                  case HEART:
                  case DIAMOND:
                    return 1;
                  case SPADE:
                    return 2;
                  case CLUB:
                    return 3;
                }
                return switch (other) {
                  case HEART, DIAMOND -> 4;
                  case SPADE -> 5;
                  case CLUB -> 6;
                };
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableReturnSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_returnSwitchInLoop_deadCodeHoldsOnlyBreak_deletesReturnAfterLoop() {
    // The statements after the switch become unreachable and are deleted.  They hold the only
    // `break` out of the loop, so once they are gone the loop cannot complete normally, and the
    // `return` after it is unreachable too and must also be deleted.
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit, boolean b) {
                while (true) {
                  switch (suit) {
                    case HEART:
                    case DIAMOND:
                      return 1;
                    case SPADE:
                      return 2;
                    case CLUB:
                      return 3;
                  }
                  if (b) {
                    break;
                  }
                }
                return 0;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit, boolean b) {
                while (true) {
                  return switch (suit) {
                    case HEART, DIAMOND -> 1;
                    case SPADE -> 2;
                    case CLUB -> 3;
                  };
                }
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableReturnSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_groupedComments_errorAndNoRemoval() {
    // The switch is exhaustive but doesn't have any statements immediately following it in the
    // lowest ancestor statement block
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int invoke() {
                return 123;
              }

              public int foo(Suit suit) {
                System.out.println("don't delete 0");
                if (invoke() > 0) {
                  System.out.println("don't delete 1");
                  // Preceding comment
                  switch (suit) {
                    case HEART /* lhs comment */: // rhs comment
                    // Another comment
                    case /* sparkly */ DIAMOND /* Sparkly */:
                    // Diamond
                    case SPADE:
                      // Before invoke
                      return invoke();
                    // After invoke
                    /* More after invoke */
                    case CLUB:
                      throw new NullPointerException();
                      // After last case
                  }
                }
                // Custom comment - should never happen because invoke returns 123 or throws
                int z = invoke(/* block comment 0 */ );
                {
                  z++;
                }
                throw new RuntimeException("Invoke <= 0 at runtime ");
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int invoke() {
                return 123;
              }

              public int foo(Suit suit) {
                System.out.println("don't delete 0");
                if (invoke() > 0) {
                  System.out.println("don't delete 1");
                  // Preceding comment
                  return switch (suit) {
                    case HEART, DIAMOND, SPADE ->
                        /* lhs comment */
                        // rhs comment
                        // Another comment
                        /* sparkly */
                        /* Sparkly */
                        // Diamond
                        // Before invoke
                        invoke();
                    // After invoke
                    /* More after invoke */
                    case CLUB -> throw new NullPointerException();
                      // After last case
                  };
                }
                // Custom comment - should never happen because invoke returns 123 or throws
                int z = invoke(/* block comment 0 */ );
                {
                  z++;
                }
                throw new RuntimeException("Invoke <= 0 at runtime ");
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableReturnSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_removesBracesFromSingleStatement_error() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {

                switch (suit) {
                  case HEART:
                    {
                      return 0;
                    }
                  case SPADE:
                    {
                      return 1;
                    }
                  case DIAMOND:
                    {
                      return 2;
                    }
                  default:
                    {
                      throw new IllegalArgumentException(
                          "Error error error error error error error error"
                              + "Error error error error error error error error"
                              + " type");
                    }
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {

                return switch (suit) {
                  case HEART -> 0;
                  case SPADE -> 1;
                  case DIAMOND -> 2;
                  default ->
                      throw new IllegalArgumentException(
                          "Error error error error error error error error"
                              + "Error error error error error error error error"
                              + " type");
                };
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableReturnSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_returnSwitchVoid_noError() {
    // A void cannot be converted to a return switch
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo(Suit suit) {
                switch (suit) {
                  case HEART:
                  // Fall through
                  case DIAMOND:
                    return;
                  case SPADE:
                    throw new RuntimeException();
                  default:
                    throw new NullPointerException();
                }
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableReturnSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .doTest();
  }

  @Test
  public void switchByEnum_returnLabelledContinue_noError() {
    // Control jumps outside the switch for HEART
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                before:
                for (; ; ) {
                  switch (suit) {
                    case HEART:
                      continue before;
                    case DIAMOND:
                      return 3;
                    case SPADE:
                      throw new RuntimeException();
                    default:
                      throw new NullPointerException();
                  }
                }
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableReturnSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .doTest();
  }

  @Test
  public void switchByEnum_returnUnlabelledContinue_noError() {
    // Control jumps outside the switch for HEART
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                before:
                for (; ; ) {
                  switch (suit) {
                    case HEART:
                      continue;
                    case DIAMOND:
                      return 3;
                    case SPADE:
                      throw new RuntimeException();
                    default:
                      throw new NullPointerException();
                  }
                }
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableReturnSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .doTest();
  }

  @Test
  public void switchByEnum_returnLabelledBreak_noError() {
    // Control jumps outside the switch for HEART
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                before:
                for (; ; ) {
                  switch (suit) {
                    case HEART:
                      break before;
                    case DIAMOND:
                      return 3;
                    case SPADE:
                      throw new RuntimeException();
                    default:
                      throw new NullPointerException();
                  }
                }
                return 0;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableReturnSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .doTest();
  }

  @Test
  public void switchByEnum_returnYield_noError() {
    // Does not attempt to convert "yield" expressions
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                return switch (suit) {
                  case HEART:
                    yield 2;
                  case DIAMOND:
                    yield 3;
                  case SPADE:
                  // Fall through
                  default:
                    throw new NullPointerException();
                };
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableReturnSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .doTest();
  }

  @Test
  public void switchByEnumExhaustive_qualifiedCaseLabels() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                switch (suit) {
                  case Suit.HEART:
                    return 1;
                  case Suit.CLUB:
                    return 2;
                  case Suit.DIAMOND:
                    return 3;
                  case Suit.SPADE:
                    return 4;
                }
                throw new AssertionError();
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                return switch (suit) {
                  case Suit.HEART -> 1;
                  case Suit.CLUB -> 2;
                  case Suit.DIAMOND -> 3;
                  case Suit.SPADE -> 4;
                };
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableReturnSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .doTest();
  }

  /**********************************
   *
   * Assignment switch test cases
   *
   **********************************/

  @Test
  public void switchByEnum_assignmentSwitchToVarInVariableDeclaratorList_error() {
    // The variable declaration for x is in the same VariableDeclaratorList as for y, therefore we
    // do not combine the variable declaration for x with the switch block.  (There is a separate
    // Error Prone check that suggests a fix for this.)

    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                var a = 0;
                String b = "b";
                int y = 0, x;
                switch (suit) {
                  case HEART:
                  case DIAMOND:
                    x = ((y + 1) * (y * y)) << 1;
                    break;
                  case SPADE:
                    throw new RuntimeException();
                  default:
                    throw new NullPointerException();
                }
                return x;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                var a = 0;
                String b = "b";
                int y = 0, x;
                x =
                    switch (suit) {
                      case HEART, DIAMOND -> ((y + 1) * (y * y)) << 1;
                      case SPADE -> throw new RuntimeException();
                      default -> throw new NullPointerException();
                    };
                return x;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableAssignmentSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_assignmentSwitchCombinedWithPrecedingVariableDeclaration_error() {
    // Test case where the switch block can be combined with the preceding variable declaration. The
    // variable declaration contains an unusual variation of comments, annotations, etc., which
    // should all be preserved, though possibly reordered.  Also has test of wildcards.

    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.lang.annotation.Repeatable;
            import java.util.HashMap;
            import java.util.Map;
            import java.util.Set;

            class Test {
              @interface MyAnnos {
                Test.MyAnno[] value();
              }

              @Repeatable(Test.MyAnnos.class)
              @interface MyAnno {
                String v() default "";
              }

              @interface MyOtherAnno {}

              public int y = 0;

              public int foo(Suit suit) {
                @MyAnno(v = "foo")
                // alpha
                /* beta */ @MyOtherAnno
                @MyAnno
                final /* chi */ int /* gamma */ x /* delta */; // epsilon
                // zeta
                switch (suit) {
                  case HEART:
                  case DIAMOND:
                    x = ((y + 1) * (y * y)) << 1;
                    break;
                  case SPADE:
                    throw new RuntimeException();
                  default:
                    throw new NullPointerException();
                }
                Map<? extends String, ? super Test> map = null;
                switch (suit) {
                  case HEART:
                  case DIAMOND:
                    map = new HashMap<>();
                    break;
                  case SPADE:
                    throw new RuntimeException();
                  default:
                    throw new NullPointerException();
                }
                return x;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.lang.annotation.Repeatable;
            import java.util.HashMap;
            import java.util.Map;
            import java.util.Set;

            class Test {
              @interface MyAnnos {
                Test.MyAnno[] value();
              }

              @Repeatable(Test.MyAnnos.class)
              @interface MyAnno {
                String v() default "";
              }

              @interface MyOtherAnno {}

              public int y = 0;

              public int foo(Suit suit) {
                // epsilon
                // zeta
                // alpha
                /* beta */
                /* chi */
                /* gamma */
                /* delta */
                @MyAnno(v = "foo")
                @MyOtherAnno
                @MyAnno
                final int x =
                    switch (suit) {
                      case HEART, DIAMOND -> ((y + 1) * (y * y)) << 1;
                      case SPADE -> throw new RuntimeException();
                      default -> throw new NullPointerException();
                    };

                Map<? extends String, ? super Test> map =
                    switch (suit) {
                      case HEART, DIAMOND -> new HashMap<>();
                      case SPADE -> throw new RuntimeException();
                      default -> throw new NullPointerException();
                    };
                return x;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableAssignmentSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void variableInTransitiveEnclosingBlock_shouldNotBeMoved() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.HashMap;
            import java.util.Map;

            class Test {
              public Map<Object, Object> foo(Suit suit) {
                Map<Object, Object> map = null;
                if (toString().length() == 2)
                  switch (suit) {
                    case HEART:
                    case DIAMOND:
                      map = new HashMap<>();
                      break;
                    case SPADE:
                      throw new RuntimeException();
                    default:
                      throw new NullPointerException();
                  }
                return map;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.util.HashMap;
            import java.util.Map;

            class Test {
              public Map<Object, Object> foo(Suit suit) {
                Map<Object, Object> map = null;
                if (toString().length() == 2)
                  map =
                      switch (suit) {
                        case HEART, DIAMOND -> new HashMap<>();
                        case SPADE -> throw new RuntimeException();
                        default -> throw new NullPointerException();
                      };
                return map;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableAssignmentSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .doTest();
  }

  @Test
  public void switchByEnum_assignmentSwitchToInitializedtAsConstant_error() {
    // Dead store of a compile-time constant to local variable {@code x} can be elided.  Also tests
    // that the type of a "var" declaration is handled correctly.

    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                int y = 0;
                var x = 999;
                switch (suit) {
                  case HEART:
                  case DIAMOND:
                    x = ((y + 1) * (y * y)) << 1;
                    break;
                  case SPADE:
                    throw new RuntimeException();
                  default:
                    throw new NullPointerException();
                }
                return x;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                int y = 0;

                var x =
                    switch (suit) {
                      case HEART, DIAMOND -> ((y + 1) * (y * y)) << 1;
                      case SPADE -> throw new RuntimeException();
                      default -> throw new NullPointerException();
                    };
                return x;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableAssignmentSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_assignmentSwitchToNearbyDefined_error() {
    // The switch block cannot be combined with the variable declaration for {@code x} because the
    // variable declaration is nearby, but not immediately preceding the switch block.

    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                int z = 3;
                int x;
                int y;
                switch (suit) {
                  case HEART:
                  case DIAMOND:
                    x = ((z + 1) * (z * z)) << 1;
                    break;
                  case SPADE:
                    throw new RuntimeException();
                  default:
                    throw new NullPointerException();
                }
                return x;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                int z = 3;
                int x;
                int y;
                x =
                    switch (suit) {
                      case HEART, DIAMOND -> ((z + 1) * (z * z)) << 1;
                      case SPADE -> throw new RuntimeException();
                      default -> throw new NullPointerException();
                    };
                return x;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableAssignmentSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_assignmentSwitchDifferentBlockScope_error() {
    // Local variable {@code x} is defined before the switch block, but at a different (parent)
    // block scope than the switch block.  Therefore, it should not be combined with the switch
    // assignment.

    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                int z = 3;
                int x;
                {
                  {
                    switch (suit) {
                      case HEART:
                      case DIAMOND:
                        x = ((z + 1) * (z * z)) << 1;
                        break;
                      case SPADE:
                        throw new RuntimeException();
                      default:
                        throw new NullPointerException();
                    }
                  }
                }
                return x;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                int z = 3;
                int x;
                {
                  {
                    x =
                        switch (suit) {
                          case HEART, DIAMOND -> ((z + 1) * (z * z)) << 1;
                          case SPADE -> throw new RuntimeException();
                          default -> throw new NullPointerException();
                        };
                  }
                }
                return x;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableAssignmentSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_assignmentSwitchToLocalHasDefaultVolatile_error() {
    // Local variable {@code x} is initialized by reading a {@code volatile} field, which includes
    // inter-thread action effects (refer to e.g. JLS 21 § 17.4.2); therefore, should not be
    // combined with the switch assignment because those effects could be different from the
    // original source code.  See also e.g. Shuyang Liu, John Bender, and Jens Palsberg. Compiling
    // Volatile Correctly in Java. In 36th European Conference on Object-Oriented Programming (ECOOP
    // 2022). Leibniz International Proceedings in Informatics (LIPIcs), Volume 222, pp. 6:1-6:26,
    // Schloss Dagstuhl – Leibniz-Zentrum für Informatik (2022)

    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              volatile int v = 0;

              public int foo(Suit suit) {
                int z = 3;
                int x = v;
                switch (suit) {
                  case HEART:
                  case DIAMOND:
                    x = ((z + 1) * (z * z)) << 1;
                    break;
                  case SPADE:
                    throw new RuntimeException();
                  default:
                    throw new NullPointerException();
                }
                return x;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              volatile int v = 0;

              public int foo(Suit suit) {
                int z = 3;
                int x = v;
                x =
                    switch (suit) {
                      case HEART, DIAMOND -> ((z + 1) * (z * z)) << 1;
                      case SPADE -> throw new RuntimeException();
                      default -> throw new NullPointerException();
                    };
                return x;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableAssignmentSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_assignmentSwitchMixedReferences_error() {
    // Must deduce that "x" and "this.x" refer to same thing
    // Note that suggested fix uses the style of the first case (in source order).
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              int x;

              public Test(int foo) {
                x = -1;
              }

              public int foo(Suit suit) {
                switch (suit) {
                  /* Comment before first case */
                  case /* LHS comment */ HEART:
                    // Inline comment
                    this.x <<= 2;
                    break;
                  case DIAMOND:
                    x <<= (((x + 1) * (x * x)) << 1);
                    break;
                  case SPADE:
                    throw new RuntimeException();
                  default:
                    throw new NullPointerException();
                }
                return x;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              int x;

              public Test(int foo) {
                x = -1;
              }

              public int foo(Suit suit) {
                this.x <<=
                    switch (suit) {
                      case HEART ->
                          /* Comment before first case */
                          /* LHS comment */
                          // Inline comment
                          2;
                      case DIAMOND -> (((x + 1) * (x * x)) << 1);
                      case SPADE -> throw new RuntimeException();
                      default -> throw new NullPointerException();
                    };
                return x;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableAssignmentSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_assignmentSwitchMixedReferences_noError() {
    // Must deduce that "x" and "this.y" refer to different things
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              int x, y;

              public Test(int foo) {
                x = -1;
                y = -1;
              }

              public int foo(Suit suit) {
                switch (suit) {
                  case HEART:
                    x = 2;
                    break;
                  case DIAMOND:
                    this.y = (((x + 1) * (x * x)) << 1);
                    break;
                  case SPADE:
                    throw new RuntimeException();
                  default:
                    throw new NullPointerException();
                }
                return x;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableAssignmentSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .doTest();
  }

  @Test
  public void switchByEnum_assignmentSwitchSameReceiver_error() {
    // "a.x" in both cases refers to the same thing
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              int x;

              public void foo(Suit suit, Test a) {
                switch (suit) {
                  case HEART:
                    a.x = 1;
                    break;
                  case DIAMOND:
                    a.x = 2;
                    break;
                  case SPADE:
                    throw new RuntimeException();
                  default:
                    throw new NullPointerException();
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              int x;

              public void foo(Suit suit, Test a) {
                a.x =
                    switch (suit) {
                      case HEART -> 1;
                      case DIAMOND -> 2;
                      case SPADE -> throw new RuntimeException();
                      default -> throw new NullPointerException();
                    };
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableAssignmentSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_assignmentSwitchDifferentReceivers_noError() {
    // "a.x" and "b.x" are the same field of different objects, so they refer to different things
    // BUG: the switch is converted anyway, and the fix assigns to "a.x" in every case, so that
    // `case DIAMOND` no longer assigns to "b.x". This asserts the current, incorrect behavior.
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              int x;

              public void foo(Suit suit, Test a, Test b) {
                switch (suit) {
                  case HEART:
                    a.x = 1;
                    break;
                  case DIAMOND:
                    b.x = 2;
                    break;
                  case SPADE:
                    throw new RuntimeException();
                  default:
                    throw new NullPointerException();
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              int x;

              public void foo(Suit suit, Test a, Test b) {
                a.x =
                    switch (suit) {
                      case HEART -> 1;
                      case DIAMOND -> 2;
                      case SPADE -> throw new RuntimeException();
                      default -> throw new NullPointerException();
                    };
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableAssignmentSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_assignmentSwitchTwoAssignments_noError() {
    // Can't convert multiple assignments, even if redundant
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              int x;

              public Test(int foo) {
                x = -1;
              }

              public int foo(Suit suit) {
                switch (suit) {
                  case HEART:
                    x = 2;
                    x = 3;
                    break;
                  case DIAMOND:
                    this.x = (((x + 1) * (x * x)) << 1);
                    break;
                  case SPADE:
                    throw new RuntimeException();
                  default:
                    throw new NullPointerException();
                }
                return x;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableAssignmentSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .doTest();
  }

  @Test
  public void switchByEnum_assignmentSwitchToSingleArray_error() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              int[] x;

              public Test(int foo) {
                x = null;
              }

              public int[] foo(Suit suit) {
                switch (suit) {
                  case HEART:
                    throw new RuntimeException();
                  case DIAMOND:
                    x[6] <<= (((x[6] + 1) * (x[6] * x[5]) << 1));
                    break;
                  case SPADE:
                    throw new RuntimeException();
                  default:
                    throw new NullPointerException();
                }
                return x;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              int[] x;

              public Test(int foo) {
                x = null;
              }

              public int[] foo(Suit suit) {
                x[6] <<=
                    switch (suit) {
                      case HEART -> throw new RuntimeException();
                      case DIAMOND -> (((x[6] + 1) * (x[6] * x[5]) << 1));
                      case SPADE -> throw new RuntimeException();
                      default -> throw new NullPointerException();
                    };
                return x;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableAssignmentSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_assignmentSwitchToMultipleArray_noError() {
    // Multiple array dereferences or other non-variable left-hand-suit expressions may (in
    // principle) be convertible to assignment switches, but this feature is not supported at this
    // time
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              int[] x;

              public Test(int foo) {
                x = null;
              }

              public int[] foo(Suit suit) {
                switch (suit) {
                  case HEART:
                    // Inline comment
                    x[6] <<= 2;
                    break;
                  case DIAMOND:
                    x[6] <<= (((x[6] + 1) * (x[6] * x[5]) << 1));
                    break;
                  case SPADE:
                    throw new RuntimeException();
                  default:
                    throw new NullPointerException();
                }
                return x;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableAssignmentSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .doTest();
  }

  @Test
  public void switchByEnum_assignmentSwitchToMultipleDistinct_noError() {
    // x[5] and x[6] are distinct assignment targets
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              int[] x;

              public Test(int foo) {
                x = null;
              }

              public int[] foo(Suit suit) {
                switch (suit) {
                  case HEART:
                    // Inline comment
                    x[6] <<= 2;
                    break;
                  case DIAMOND:
                    x[5] <<= (((x[6] + 1) * (x[6] * x[5]) << 1));
                    break;
                  case SPADE:
                    throw new RuntimeException();
                  default:
                    throw new NullPointerException();
                }
                return x;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableAssignmentSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .doTest();
  }

  @Test
  public void switchByEnum_assignmentSwitchMixedKinds_noError() {
    // Different assignment types ("=" versus "+=").  The check does not attempt to alter the
    // assignments to make the assignment types match (e.g. does not change to "x = x + 2")
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              int x;

              public Test(int foo) {
                x = -1;
              }

              public int foo(Suit suit) {
                switch (suit) {
                  case HEART:
                    x += 2;
                    break;
                  case DIAMOND:
                    x = (((x + 1) * (x * x)) << 1);
                    break;
                  case SPADE:
                    throw new RuntimeException();
                  default:
                    throw new NullPointerException();
                }
                return x;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableAssignmentSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .doTest();
  }

  @Test
  public void switchByEnum_assignmentLabelledContinue_noError() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              int x;

              public Test(int foo) {
                x = -1;
              }

              public int foo(Suit suit) {
                before:
                for (; ; ) {
                  switch (suit) {
                    case HEART:
                      x = 2;
                      break;
                    case DIAMOND:
                      x = (((x + 1) * (x * x)) << 1);
                      break;
                    case SPADE:
                      continue before;
                    default:
                      throw new NullPointerException();
                  }
                  break;
                }
                after:
                return x;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableAssignmentSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .doTest();
  }

  @Test
  public void switchByEnum_assignmentLabelledBreak_noError() {
    // Can't convert because of "break before"
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              int x;

              public Test(int foo) {
                x = -1;
              }

              public int foo(Suit suit) {
                before:
                for (; ; ) {
                  switch (suit) {
                    case HEART:
                      x = 2;
                      break;
                    case DIAMOND:
                      x = (((x + 1) * (x * x)) << 1);
                      break;
                    case SPADE:
                      break before;
                    default:
                      throw new NullPointerException();
                  }
                  break;
                }
                after:
                return x;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableAssignmentSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .doTest();
  }

  @Test
  public void switchByEnum_assignmentLabelledBreak2_noError() {
    // Can't convert because of "break before" as the second statement in its block
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              int x;

              public Test(int foo) {
                x = -1;
              }

              public int foo(Suit suit) {
                before:
                for (; ; ) {
                  switch (suit) {
                    case HEART:
                      x = 2;
                      break;
                    case DIAMOND:
                      x = (((x + 1) * (x * x)) << 1);
                      break;
                    case SPADE:
                      x = 3;
                      break before;
                    default:
                      throw new NullPointerException();
                  }
                  break;
                }
                after:
                return x;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableAssignmentSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .doTest();
  }

  @Test
  public void switchByEnum_assignmentUnlabelledContinue_noError() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              int x;

              public Test(int foo) {
                x = -1;
              }

              public int foo(Suit suit) {
                before:
                for (; ; ) {
                  switch (suit) {
                    case HEART:
                      x = 2;
                      break;
                    case DIAMOND:
                      x = (((x + 1) * (x * x)) << 1);
                      break;
                    case SPADE:
                      continue;
                    default:
                      throw new NullPointerException();
                  }
                  break;
                }
                after:
                return x;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableAssignmentSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .doTest();
  }

  @Test
  public void switchByEnum_assignmentYield_noError() {
    // Does not attempt to convert "yield" expressions
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                int x =
                    switch (suit) {
                      case HEART:
                        yield 2;
                      case DIAMOND:
                        yield 3;
                      case SPADE:
                      // Fall through
                      default:
                        throw new NullPointerException();
                    };
                x <<= 1;
                return x;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableAssignmentSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .doTest();
  }

  @Test
  public void switchByEnum_exhaustiveAssignmentSwitch_error() {
    // Transformation can change error handling.  Here, if the enum is not exhaustive at runtime
    // (say there is a new JOKER suit), then nothing would happen.  But the transformed source,
    // would throw.

    // Note also that the initial value of {@code x} is used in the computation insuit the switch,
    // thus its definition is not eligible to be combined with the switch (e.g. {@code int x =
    // switch (...)}).
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                int x = 0;
                switch (suit) {
                  case HEART:
                  // Heart comment
                  // Fall through
                  case DIAMOND:
                    x = (((x + 1) * (x * x)) << 2);
                    break;
                  case SPADE:
                    throw new RuntimeException();
                  case CLUB:
                    throw new NullPointerException();
                }
                return x;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                int x = 0;
                x =
                    switch (suit) {
                      case HEART, DIAMOND ->
                          // Heart comment
                          (((x + 1) * (x * x)) << 2);
                      case SPADE -> throw new RuntimeException();
                      case CLUB -> throw new NullPointerException();
                    };
                return x;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableAssignmentSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        // There should be no second fix that attempts to remove the default case because there is
        // no default case.
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnumAssignment_nullDefaultSameProduction_error() {
    // Null can be grouped together with default in a single SwitchLabel production in Java 21+
    // as `case null [, default]`
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                int x = 0;
                switch (suit) {
                  case HEART:
                  case DIAMOND:
                    x = x + 1;
                    break;
                  case SPADE:
                    throw new RuntimeException();
                  case CLUB:
                    throw new NullPointerException();
                  case null, default:
                    throw new IllegalArgumentException();
                }
                return x;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                int x = 0;
                x =
                    switch (suit) {
                      case HEART, DIAMOND -> x + 1;
                      case SPADE -> throw new RuntimeException();
                      case CLUB -> throw new NullPointerException();
                      case null, default -> throw new IllegalArgumentException();
                    };
                return x;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableAssignmentSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .doTest();

    refactoringHelper2
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                int x = 0;
                switch (suit) {
                  case HEART:
                  case DIAMOND:
                    x = x + 1;
                    break;
                  case SPADE:
                    throw new RuntimeException();
                  case CLUB:
                    throw new NullPointerException();
                  case null, default:
                    throw new IllegalArgumentException();
                }
                return x;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                int x = 0;
                x =
                    switch (suit) {
                      case HEART, DIAMOND -> x + 1;
                      case SPADE -> throw new RuntimeException();
                      case CLUB -> throw new NullPointerException();
                      case null -> throw new IllegalArgumentException();
                    };
                return x;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableAssignmentSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(FixChoosers.SECOND)
        .doTest();
  }

  @Test
  public void switchByEnum_canRemoveDefault_error() {
    // Switch contain all enum values, so `default:` can likely be removed, unless the author
    // explicitly desires the behavior it would provide (for example, in contemplation that the
    // classpath may be configured differently at runtime).  This asserts that the removal is
    // offered as a secondary fix.

    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                int x = 0;
                switch (suit) {
                  case HEART:
                  // Heart comment
                  // Fall through
                  case DIAMOND:
                    x = (((x + 1) * (x * x)) << 2);
                    break;
                  case SPADE:
                    throw new RuntimeException();
                  default:
                    // This is unlikely to be reached
                    throw new RuntimeException();
                  case CLUB:
                    throw new NullPointerException();
                }
                return x;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                int x = 0;
                x =
                    switch (suit) {
                      case HEART, DIAMOND ->
                          // Heart comment
                          (((x + 1) * (x * x)) << 2);
                      case SPADE -> throw new RuntimeException();
                      default ->
                          // This is unlikely to be reached
                          throw new RuntimeException();
                      case CLUB -> throw new NullPointerException();
                    };
                return x;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableAssignmentSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .doTest();

    refactoringHelper2
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                int x = 0;
                switch (suit) {
                  case HEART:
                  // Heart comment
                  // Fall through
                  case DIAMOND:
                    x = (((x + 1) * (x * x)) << 2);
                    break;
                  case SPADE:
                    throw new RuntimeException();
                  default:
                    // This is unlikely to be reached
                    throw new RuntimeException();
                  case CLUB:
                    throw new NullPointerException();
                }
                return x;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                int x = 0;
                x =
                    switch (suit) {
                      case HEART, DIAMOND ->
                          // Heart comment
                          (((x + 1) * (x * x)) << 2);
                      case SPADE -> throw new RuntimeException();
                      case CLUB -> throw new NullPointerException();
                    };
                return x;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableAssignmentSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(FixChoosers.SECOND)
        .doTest();
  }

  @Test
  public void switchByEnum_canRemoveDefaultFromNullDefault_error() {
    // The default case is originally together with the null case.  It should be removed without
    // affecting the null case.
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                int x = 0;
                switch (suit) {
                  case HEART:
                  // Heart comment
                  // Fall through
                  case DIAMOND:
                    x = (((x + 1) * (x * x)) << 2);
                    break;
                  case SPADE:
                    throw new RuntimeException();
                  case CLUB:
                    throw new NullPointerException();
                  case null, default:
                    // This is unlikely to be reached
                    throw new RuntimeException();
                }
                return x;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                int x = 0;
                x =
                    switch (suit) {
                      case HEART, DIAMOND ->
                          // Heart comment
                          (((x + 1) * (x * x)) << 2);
                      case SPADE -> throw new RuntimeException();
                      case CLUB -> throw new NullPointerException();
                      case null, default ->
                          // This is unlikely to be reached
                          throw new RuntimeException();
                    };
                return x;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableAssignmentSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .doTest();

    refactoringHelper2
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                int x = 0;
                switch (suit) {
                  case HEART:
                  // Heart comment
                  // Fall through
                  case DIAMOND:
                    x = (((x + 1) * (x * x)) << 2);
                    break;
                  case SPADE:
                    throw new RuntimeException();
                  case CLUB:
                    throw new NullPointerException();
                  case null, default:
                    // This is unlikely to be reached
                    throw new RuntimeException();
                }
                return x;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                int x = 0;
                x =
                    switch (suit) {
                      case HEART, DIAMOND ->
                          // Heart comment
                          (((x + 1) * (x * x)) << 2);
                      case SPADE -> throw new RuntimeException();
                      case CLUB -> throw new NullPointerException();
                      case null ->
                          // This is unlikely to be reached
                          throw new RuntimeException();
                    };
                return x;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableAssignmentSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(FixChoosers.SECOND)
        .doTest();
  }

  @Test
  public void switchByEnum_exhaustiveCompoundAssignmentSwitch_error() {
    // Verify compound assignments (here, +=)
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                int x = 0;
                switch (suit) {
                  case HEART:
                  case DIAMOND:
                    x += (((x + 1) * (x * x)) << 1);
                    break;
                  case SPADE:
                    throw new RuntimeException();
                  case CLUB:
                    throw new NullPointerException();
                }
                return x;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                int x = 0;
                x +=
                    switch (suit) {
                      case HEART, DIAMOND -> (((x + 1) * (x * x)) << 1);
                      case SPADE -> throw new RuntimeException();
                      case CLUB -> throw new NullPointerException();
                    };
                return x;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableAssignmentSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_groupedComments_error() {
    // Verify compound assignments (here, *=) with grouped comments
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                int x = 0;
                switch (suit) {
                  case /* red suit */ HEART:
                  // Heart comment
                  case /* red suit */ DIAMOND: // sparkles
                  // Diamond comment
                  // Fall through
                  case /* black suit */ SPADE:
                    x *= 2;
                    // Before break comment
                    break;
                  // After break comment
                  case /* black suit */ CLUB:
                    // Club comment
                    throw new NullPointerException();
                    // Club after throw comment
                }
                return x;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                int x = 0;
                x *=
                    switch (suit) {
                      case HEART, DIAMOND, SPADE ->
                          /* red suit */
                          // Heart comment
                          /* red suit */
                          // sparkles
                          // Diamond comment
                          /* black suit */
                          2;
                      // Before break comment
                      // After break comment
                      case CLUB ->
                          /* black suit */
                          // Club comment
                          throw new NullPointerException();
                        // Club after throw comment
                    };
                return x;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableAssignmentSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_compoundAssignmentExampleInDocumentation_error() {
    // This code appears as an example in the documentation (added surrounding class)
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              int score = 0;

              private void updateScore(Suit suit) {
                switch (suit) {
                  case HEART:
                  // Fall through
                  case DIAMOND:
                    score += -1;
                    break;
                  case SPADE:
                    score += 2;
                    break;
                  case CLUB:
                    score += 3;
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              int score = 0;

              private void updateScore(Suit suit) {
                score +=
                    switch (suit) {
                      case HEART, DIAMOND -> -1;
                      case SPADE -> 2;
                      case CLUB -> 3;
                    };
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableAssignmentSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_exhaustiveAssignmentSwitchCaseList_error() {
    // Statement switch has cases with multiple values
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                int x = 0;
                switch (suit) {
                  case HEART, DIAMOND:
                    x = (((x + 1) * (x * x)) << 1);
                    break;
                  case SPADE, CLUB:
                    throw new NullPointerException();
                }
                return x;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                int x = 0;
                x =
                    switch (suit) {
                      case HEART, DIAMOND -> (((x + 1) * (x * x)) << 1);
                      case SPADE, CLUB -> throw new NullPointerException();
                    };
                return x;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableAssignmentSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_nonExhaustiveAssignmentSwitch_noError() {
    // No HEART case
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                int x = 0;
                switch (suit) {
                  case DIAMOND:
                    x = (((x + 1) * (x * x)) << 1);
                    break;
                  case SPADE:
                    throw new RuntimeException();
                  case CLUB:
                    throw new NullPointerException();
                }
                return x;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableAssignmentSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .doTest();
  }

  @Test
  public void mixedExpressionsAndYields() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            public class Test {
              String f(int x) {
                switch (x) {
                  case 0:
                    return "ZERO";
                  case 1:
                    return "ONE";
                  case 2: // hello
                    // world
                    System.err.println();
                    System.err.println();
                    return "TWO";
                  // hello
                  // world
                  default:
                    return "";
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            public class Test {
              String f(int x) {
                return switch (x) {
                  case 0 -> "ZERO";
                  case 1 -> "ONE";
                  case 2 -> {
                    // hello
                    // world
                    System.err.println();
                    System.err.println();
                    yield "TWO";
                  }
                  // hello
                  // world
                  default -> "";
                };
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=true",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableReturnSwitchConversion=true")
        .doTest();
  }

  @Test
  public void fallOutComment() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            public class Test {
              String f(int x) {
                switch (x) {
                  case 0:
                    return "ZERO";
                  default: // fall out
                }
                return "";
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            public class Test {
              String f(int x) {
                switch (x) {
                  case 0 -> {
                    return "ZERO";
                  }
                  default -> {}
                }
                return "";
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=true",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableReturnSwitchConversion=true")
        .doTest();
  }

  @Test
  public void directConversion_casePatternWithGuard_noError() {
    // Case patterns are not currently supported by the checker.
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {

              int[] x;

              public Test(int foo) {
                x = null;
              }

              public int[] foo(String s) {
                switch (s) {
                  case String str
                  when str.equals("good"):
                    break;
                  case String str
                  when str.equals("bad"):
                    break;
                  default:
                    throw new RuntimeException();
                }
                return x;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .doTest();
  }

  @Test
  public void switchByEnum_nullDefaultFallsOut_error() {
    // Null can be grouped with default
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                switch (suit) {
                  case HEART:
                  case DIAMOND:
                    return 1;
                  case SPADE:
                    System.out.println("hello");
                    throw new RuntimeException();
                  case null:
                  default:
                    System.out.println("fall out");
                }
                return 2;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                switch (suit) {
                  case HEART, DIAMOND -> {
                    return 1;
                  }
                  case SPADE -> {
                    System.out.println("hello");
                    throw new RuntimeException();
                  }
                  case null, default -> System.out.println("fall out");
                }
                return 2;
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_nullDefaultSameProduction_error() {
    // Null can be grouped together with default in a single SwitchLabel production in Java 21+
    // as `case null [, default]`
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                switch (suit) {
                  case HEART:
                  case DIAMOND:
                    return 1;
                  case SPADE:
                    System.out.println("hello");
                    throw new RuntimeException();
                  case null, default:
                    System.out.println("fall out");
                }
                return 2;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                switch (suit) {
                  case HEART, DIAMOND -> {
                    return 1;
                  }
                  case SPADE -> {
                    System.out.println("hello");
                    throw new RuntimeException();
                  }
                  case null, default -> System.out.println("fall out");
                }
                return 2;
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_onlyDefault_error() {
    // Default can be the only case
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                switch (suit) {
                  default:
                    throw new NullPointerException();
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public int foo(Suit suit) {
                switch (suit) {
                  default -> throw new NullPointerException();
                }
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void directConversion_casePatternWithoutGuard_noError() {
    // Case patterns are not currently supported by the checker.
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {

              int[] x;

              public Test(int foo) {
                x = null;
              }

              public int[] foo(String s) {
                switch (s) {
                  case String str:
                    String[] foo = {"hello", "world"};
                    break;
                }
                return x;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .doTest();
  }

  @Test
  public void directConversion_lexicalScopeOverlap_error() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              int[] x = null;

              public int[] foo() {
                int z = 0;
                switch (z) {
                  case 1:
                    String foo = "hello";
                    break;
                  case 2:
                    // Here, foo is defined but maybe uninitialized
                    foo = "there";
                    // Here, foo is defined and initialized
                }
                return x;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              int[] x = null;

              public int[] foo() {
                int z = 0;
                String foo;
                switch (z) {
                  case 1 -> {
                    foo = "hello";
                  }
                  case 2 ->
                      // Here, foo is defined but maybe uninitialized
                      foo = "there";
                    // Here, foo is defined and initialized
                }
                return x;
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void directConversion_lexicalScopeOverlap2_error() {
    // The checker must be able to deduce the actual types of "var"s to enable hoisting.  Also,
    // checks comment handling.
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.lang.annotation.Repeatable;
            import java.util.ArrayList;
            import java.util.Map;

            class Test {
              @interface MyAnnos {
                Test.MyAnno[] value();
              }

              @Repeatable(Test.MyAnnos.class)
              @interface MyAnno {
                String v() default "";
              }

              @interface MyOtherAnno {}

              int[] x;

              public Test(int foo) {
                x = null;
              }

              public int[] foo() {
                int z = 0;
                switch (z) {
                  case 0:
                  case 1:
                    @MyAnno(v = "foo")
                    // alpha
                    /* beta */ @MyOtherAnno
                    @MyAnno
                    /* aa */ String /* bb */ foo /* cc */ = /* dd */ "hello" /* ee */; // ff
                    var anotherString = "salut";
                    var listInt = new ArrayList<Integer>();
                    double dontHoistMe = 2.0d;
                    dontHoistMe += 1.0d;
                    int alsoDontHoistMe = 1;
                    System.out.println(alsoDontHoistMe);
                    Map<? extends String, ? super Test> map = null;
                    break;
                  case 2:
                    map = null;
                    foo = "there";
                    anotherString = "bonjour";
                    listInt = null;
                    break;
                  case 3:
                    anotherString = "just this var";
                    int staysHere;
                }
                return x;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.lang.annotation.Repeatable;
            import java.util.ArrayList;
            import java.util.Map;

            class Test {
              @interface MyAnnos {
                Test.MyAnno[] value();
              }

              @Repeatable(Test.MyAnnos.class)
              @interface MyAnno {
                String v() default "";
              }

              @interface MyOtherAnno {}

              int[] x;

              public Test(int foo) {
                x = null;
              }

              public int[] foo() {
                int z = 0;
                // alpha
                /* beta */
                /* aa */
                /* bb */
                /* cc */
                /* dd */
                /* ee */
                @MyAnno(v = "foo")
                @MyOtherAnno
                @MyAnno
                String foo;
                String anotherString;
                ArrayList<Integer> listInt;
                Map<? extends String, ? super Test> map;
                switch (z) {
                  case 0, 1 -> {
                    foo = "hello";
                    anotherString = "salut";
                    listInt = new ArrayList<Integer>();
                    double dontHoistMe = 2.0d;
                    dontHoistMe += 1.0d;
                    int alsoDontHoistMe = 1;
                    System.out.println(alsoDontHoistMe);
                    map = null;
                  }
                  case 2 -> {
                    map = null;
                    foo = "there";
                    anotherString = "bonjour";
                    listInt = null;
                  }
                  case 3 -> {
                    anotherString = "just this var";
                    int staysHere;
                  }
                }
                return x;
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void directConversion_hoistArray_noError() {
    // Cannot hoist array types because certain types of initializers don't work with assignment
    // expressions.
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {

              int[] x;

              public Test(int foo) {
                x = null;
              }

              public int[] foo() {
                int z = 0;
                switch (z) {
                  case 1:
                    String[] foo = {"hello", "world"};
                    break;
                  case 2:
                    foo = null;
                }
                return x;
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .doTest();
  }

  @Test
  public void directConversion_hoistWithNamingConflictAbove_noError() {
    // The checker currently does not have the ability to hoist variables whose names conflict
    // with other variables in the switch statement's enclosing scope.  Here the conflict is above
    // the variable to be hoisted.
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {

              public Test() {}

              public void foo() {
                int z = 0;
                switch (z) {
                  case 0:
                  // Fall thru
                  case 1:
                    var anotherString = "salut";
                    if (anotherString.length() > 0) {
                      // Note that this would pose a naming conflict with `foo` below (if hoisted)
                      String foo = "salut salut";
                      anotherString = foo;
                    }
                    double dontHoistMe = 2.0d;
                    break;
                  case 2:
                    String foo = "there";
                    anotherString = "bonjour";
                    break;
                  case 3:
                    anotherString = "just this var";
                    foo = "baz";
                    int staysHere;
                }
                return;
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .doTest();
  }

  @Test
  public void directConversion_hoistWithNamingConflictSameCase_noError() {
    // The checker currently does not have the ability to hoist variables whose names conflict
    // with other variables in the switch statement's enclosing scope.  Here the conflict is in the
    // same case as the variable to be hoisted.
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {

              public Test() {}

              public void foo() {
                int z = 0;
                switch (z) {
                  case 0:
                  // Fall thru
                  case 1:
                    var anotherString = "salut";
                    double dontHoistMe = 2.0d;
                    break;
                  case 2:
                    anotherString = "bonjour";
                    if (anotherString.length() > 0) {
                      // Note that this would pose a naming conflict with `foo` below (if hoisted)
                      String foo = "salut salut";
                      anotherString = foo;
                    }
                    String foo = "there";
                    break;
                  case 3:
                    anotherString = "just this var";
                    foo = "baz";
                    int staysHere;
                }
                return;
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .doTest();
  }

  @Test
  public void directConversion_hoistIntersectionType_noError() {
    // The type of foo is an intersection type, which is not supported for hoisting.
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {

              int[] x;

              public Test(int foo) {
                x = null;
              }

              public int[] foo() {
                int z = 1;
                switch (z) {
                  case 1:
                    var foo = (CharSequence & Comparable<String>) "hello";
                    break;
                  case 2:
                    foo = "there";
                }
                return x;
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .doTest();
  }

  @Test
  public void directConversion_typeParameterWithIntersection_error() {
    // Type parameters containing type intersections are supported for hoisting.
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {

              int[] x;

              public Test(int foo) {
                x = null;
              }

              public static <T extends CharSequence & Comparable<String>> int[] foo() {
                int z = 1;
                switch (z) {
                  case 1:
                    T foo = null;
                    break;
                  case 2:
                    System.out.println("Somehow, z was 2.");
                    foo = null;
                }
                return new int[0];
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {

              int[] x;

              public Test(int foo) {
                x = null;
              }

              public static <T extends CharSequence & Comparable<String>> int[] foo() {
                int z = 1;
                T foo;
                switch (z) {
                  case 1 -> {
                    foo = null;
                  }
                  case 2 -> {
                    System.out.println("Somehow, z was 2.");
                    foo = null;
                  }
                }
                return new int[0];
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void directConversion_lexicalScopeOverlap3_error() {
    // Switch statement is in a labeled statement.  The checker must surround the switch statement
    // with braces
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {

              int[] x;

              public Test(int foo) {
                x = null;
              }

              public int[] foo() {
                int z = 0;
                myLabel:
                switch (z) {
                  case 1:
                    String foo = "hello";
                    break;
                  case 2:
                    foo = "there";
                }
                return x;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {

              int[] x;

              public Test(int foo) {
                x = null;
              }

              public int[] foo() {
                int z = 0;
                myLabel:
                {
                  String foo;
                  switch (z) {
                    case 1 -> {
                      foo = "hello";
                    }
                    case 2 -> foo = "there";
                  }
                }
                return x;
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void emptySwitch_noFinding() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void foo() {
                switch (0) {
                }
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .doTest();
  }

  @Test
  public void switchWithReturnsSomeCases_b524970803() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public String foo(String[] strings) {
                switch (strings.length) {
                  case 0:
                    return "0";
                  case 1:
                    return "1";
                  default: // fall through
                }
                return "potato";
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public String foo(String[] strings) {
                switch (strings.length) {
                  case 0 -> {
                    return "0";
                  }
                  case 1 -> {
                    return "1";
                  }
                  default -> {}
                }
                return "potato";
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void directConversion_hoistingConflictsWithVariableAfterSwitch_error() {
    // The declaration of `y` within the switch can conflict with the declaration of `y` after the
    // switch if it is merely hoisted before the switch.  The checker must therefore wrap the output
    // in braces to narrow the lexical scope of the hoisted `y`.
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void foo(int val) {
                switch (val) {
                  case 1:
                    int y = 10;
                    break;
                  case 2:
                    y = 20;
                    break;
                  default:
                    break;
                }
                int y = 30;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public void foo(int val) {
                {
                  int y;
                  switch (val) {
                    case 1 -> {
                      y = 10;
                    }
                    case 2 -> y = 20;
                    default -> {}
                  }
                }
                int y = 30;
              }
            }
            """)
        .setArgs("-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion")
        .doTest();
  }

  @Test
  public void switchByEnum_assignmentSwitchToThrowingStdlibInitializer() {
    // SwitchUtils.findCombinableVariableTree must only elide preceding variable initializers that
    // are guaranteed side-effect-free and non-throwing. Throwing or side-effecting initializers
    // must not be elided.
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.CompileTimeConstant;
            import java.util.List;
            import java.util.Optional;

            class Test {
              static final @CompileTimeConstant String CONSTANT = null;

              private static boolean sideEffect() {
                throw new AssertionError();
              }

              private static Suit computeSuit() {
                throw new AssertionError();
              }

              public int parseIntInitializer(Suit suit) {
                // Throws NumberFormatException at runtime; should not be elided.
                int x = Integer.parseInt("not-a-number");
                switch (suit) {
                  case HEART:
                  case DIAMOND:
                    x = 1;
                    break;
                  case SPADE:
                    x = 2;
                    break;
                  default:
                    x = 3;
                    break;
                }
                return x;
              }

              public String orElseThrowInitializer(Suit suit) {
                // Throws NoSuchElementException at runtime; should not be elided.
                String s = Optional.<String>empty().orElseThrow();
                switch (suit) {
                  case HEART:
                  case DIAMOND:
                    s = "a";
                    break;
                  case SPADE:
                    s = "b";
                    break;
                  default:
                    s = "c";
                    break;
                }
                return s;
              }

              public List<String> listInitializer(Suit suit) {
                // Throws NullPointerException at runtime; should not be elided.
                List<String> list = List.of(CONSTANT);
                switch (suit) {
                  case HEART:
                  case DIAMOND:
                    list = List.of("red");
                    break;
                  case SPADE:
                    list = List.of("black", "pointy");
                    break;
                  default:
                    list = List.of();
                    break;
                }
                return list;
              }

              public String conditionalInitializer(Suit suit) {
                // Condition throws at runtime; should not be elided.
                String s = sideEffect() ? "a" : "b";
                switch (suit) {
                  case HEART:
                  case DIAMOND:
                    s = "red";
                    break;
                  case SPADE:
                    s = "black";
                    break;
                  default:
                    s = "other";
                    break;
                }
                return s;
              }

              public Suit enumMethodInitializer(Suit suit) {
                // Method returning an enum throws at runtime; should not be elided.
                Suit result = computeSuit();
                switch (suit) {
                  case HEART:
                  case DIAMOND:
                    result = Suit.HEART;
                    break;
                  case SPADE:
                    result = Suit.SPADE;
                    break;
                  default:
                    result = Suit.CLUB;
                    break;
                }
                return result;
              }

              public Suit enumConstantOnReceiverInitializer(Suit suit) {
                // Receiver expression throws at runtime even though HEART is an enum constant.
                Suit result = computeSuit().HEART;
                switch (suit) {
                  case HEART:
                  case DIAMOND:
                    result = Suit.HEART;
                    break;
                  case SPADE:
                    result = Suit.SPADE;
                    break;
                  default:
                    result = Suit.CLUB;
                    break;
                }
                return result;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.CompileTimeConstant;
            import java.util.List;
            import java.util.Optional;

            class Test {
              static final @CompileTimeConstant String CONSTANT = null;

              private static boolean sideEffect() {
                throw new AssertionError();
              }

              private static Suit computeSuit() {
                throw new AssertionError();
              }

              public int parseIntInitializer(Suit suit) {
                // Throws NumberFormatException at runtime; should not be elided.
                int x = Integer.parseInt("not-a-number");
                x =
                    switch (suit) {
                      case HEART, DIAMOND -> 1;
                      case SPADE -> 2;
                      default -> 3;
                    };
                return x;
              }

              public String orElseThrowInitializer(Suit suit) {
                // Throws NoSuchElementException at runtime; should not be elided.
                String s = Optional.<String>empty().orElseThrow();
                s =
                    switch (suit) {
                      case HEART, DIAMOND -> "a";
                      case SPADE -> "b";
                      default -> "c";
                    };
                return s;
              }

              public List<String> listInitializer(Suit suit) {
                // Throws NullPointerException at runtime; should not be elided.
                List<String> list = List.of(CONSTANT);
                list =
                    switch (suit) {
                      case HEART, DIAMOND -> List.of("red");
                      case SPADE -> List.of("black", "pointy");
                      default -> List.of();
                    };
                return list;
              }

              public String conditionalInitializer(Suit suit) {
                // Condition throws at runtime; should not be elided.
                String s = sideEffect() ? "a" : "b";
                s =
                    switch (suit) {
                      case HEART, DIAMOND -> "red";
                      case SPADE -> "black";
                      default -> "other";
                    };
                return s;
              }

              public Suit enumMethodInitializer(Suit suit) {
                // Method returning an enum throws at runtime; should not be elided.
                Suit result = computeSuit();
                result =
                    switch (suit) {
                      case HEART, DIAMOND -> Suit.HEART;
                      case SPADE -> Suit.SPADE;
                      default -> Suit.CLUB;
                    };
                return result;
              }

              public Suit enumConstantOnReceiverInitializer(Suit suit) {
                // Receiver expression throws at runtime even though HEART is an enum constant.
                Suit result = computeSuit().HEART;
                result =
                    switch (suit) {
                      case HEART, DIAMOND -> Suit.HEART;
                      case SPADE -> Suit.SPADE;
                      default -> Suit.CLUB;
                    };
                return result;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableAssignmentSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
        .doTest();
  }

  @Test
  public void switchByEnum_assignmentSwitchElidesBareEnumConstantInitializer() {
    refactoringHelper
        .addInputLines(
            "LocalSuit.java",
            """
            enum LocalSuit {
              HEART,
              SPADE,
              DIAMOND,
              CLUB;

              LocalSuit elideBareEnumConstant(LocalSuit suit) {
                LocalSuit result = HEART;
                switch (suit) {
                  case HEART:
                  case DIAMOND:
                    result = HEART;
                    break;
                  case SPADE:
                    result = SPADE;
                    break;
                  default:
                    result = CLUB;
                    break;
                }
                return result;
              }
            }
            """)
        .addOutputLines(
            "LocalSuit.java",
            """
            enum LocalSuit {
              HEART,
              SPADE,
              DIAMOND,
              CLUB;

              LocalSuit elideBareEnumConstant(LocalSuit suit) {

                LocalSuit result =
                    switch (suit) {
                      case HEART, DIAMOND -> HEART;
                      case SPADE -> SPADE;
                      default -> CLUB;
                    };
                return result;
              }
            }
            """)
        .setArgs(
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableAssignmentSwitchConversion",
            "-XepOpt:StatementSwitchToExpressionSwitch:EnableDirectConversion=false")
        .setFixChooser(StatementSwitchToExpressionSwitchTest::assertOneFixAndChoose)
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

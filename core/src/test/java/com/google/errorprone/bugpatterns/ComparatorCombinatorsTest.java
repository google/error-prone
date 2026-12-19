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

import com.google.errorprone.BugCheckerRefactoringTestHelper;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

/// [ComparatorCombinators] Test
@RunWith(JUnit4.class)
public class ComparatorCombinatorsTest {
  private final BugCheckerRefactoringTestHelper refactoringHelper =
      BugCheckerRefactoringTestHelper.newInstance(ComparatorCombinators.class, getClass())
          .addInputLines(
              "Person.java",
              """
              interface Person {
                String name();
                Integer rank();
                int age();
                long id();
                double score();
                Person boss();
                String nick();
                String nick(int i);
                Object raw();
              }
              """)
          .expectUnchanged();

  @Test
  public void compareTo() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.*;

            class Test {
              void f(List<Person> people, List<Map.Entry<String, Integer>> entries) {
                people.sort((a, b) -> a.name().compareTo(b.name()));
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.util.*;

            class Test {
              void f(List<Person> people, List<Map.Entry<String, Integer>> entries) {
                people.sort(Comparator.comparing(Person::name));
              }
            }
            """)
        .doTest();
  }

  @Test
  public void block_chain() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.*;

            class Test {
              void f(List<Person> people, List<Map.Entry<String, Integer>> entries) {
                people.sort(
                    (a, b) -> {
                      int res = a.name().compareTo(b.name());
                      if (res == 0) res = a.rank().compareTo(b.rank());
                      if (res == 0) {
                        res = a.age() - b.age();
                      }
                      return res;
                    });
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.util.*;

            class Test {
              void f(List<Person> people, List<Map.Entry<String, Integer>> entries) {
                people.sort(Comparator.comparing(Person::name).thenComparing(Person::rank).thenComparingInt(Person::age));
              }
            }
            """)
        .doTest();
  }

  @Test
  public void block_singleReturn() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.*;

            class Test {
              void f(List<Person> people, List<Map.Entry<String, Integer>> entries) {
                people.sort((a, b) -> { return a.name().compareTo(b.name()); });
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.util.*;

            class Test {
              void f(List<Person> people, List<Map.Entry<String, Integer>> entries) {
                people.sort(Comparator.comparing(Person::name));
              }
            }
            """)
        .doTest();
  }

  @Test
  public void primitiveCompare() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.*;

            class Test {
              void f(List<Person> people, List<Map.Entry<String, Integer>> entries) {
                people.sort((a, b) -> Integer.compare(a.age(), b.age()));
                people.sort((a, b) -> Long.compare(a.id(), b.id()));
                people.sort((a, b) -> Double.compare(a.score(), b.score()));
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.util.*;

            class Test {
              void f(List<Person> people, List<Map.Entry<String, Integer>> entries) {
                people.sort(Comparator.comparingInt(Person::age));
                people.sort(Comparator.comparingLong(Person::id));
                people.sort(Comparator.comparingDouble(Person::score));
              }
            }
            """)
        .doTest();
  }

  @Test
  public void subtraction() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.*;

            class Test {
              void f(List<Person> people, List<Map.Entry<String, Integer>> entries) {
                people.sort((a, b) -> a.age() - b.age());
                people.sort((a, b) -> a.rank() - b.rank());
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.util.*;

            class Test {
              void f(List<Person> people, List<Map.Entry<String, Integer>> entries) {
                people.sort(Comparator.comparingInt(Person::age));
                people.sort(Comparator.comparingInt(Person::rank));
              }
            }
            """)
        .doTest();
  }

  @Test
  public void nestedKey() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.*;

            class Test {
              void f(List<Person> people, List<Map.Entry<String, Integer>> entries) {
                people.sort((a, b) -> a.boss().name().compareTo(b.boss().name()));
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.util.*;

            class Test {
              void f(List<Person> people, List<Map.Entry<String, Integer>> entries) {
                people.sort(Comparator.comparing(a -> a.boss().name()));
              }
            }
            """)
        .doTest();
  }

  @Test
  public void nestedKey_firstInChainNeedsExplicitType() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.*;

            class Test {
              void f(List<Person> people, List<Map.Entry<String, Integer>> entries) {
                people.sort(
                    (a, b) -> {
                      int res = a.boss().name().compareTo(b.boss().name());
                      if (res == 0) res = a.boss().age() - b.boss().age();
                      return res;
                    });
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.util.*;

            class Test {
              void f(List<Person> people, List<Map.Entry<String, Integer>> entries) {
                people.sort(Comparator.comparing((Person a) -> a.boss().name()).thenComparingInt(a -> a.boss().age()));
              }
            }
            """)
        .doTest();
  }

  @Test
  public void castNeedsExplicitType() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.*;

            class Test {
              void f(List<Person> people, List<Map.Entry<String, Integer>> entries) {
                var c = (Comparator<Person>) (a, b) -> a.boss().name().compareTo(b.boss().name());
                var d = (Comparator<Person>) ((a, b) -> a.boss().name().compareTo(b.boss().name()));
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.util.*;

            class Test {
              void f(List<Person> people, List<Map.Entry<String, Integer>> entries) {
                var c = (Comparator<Person>) Comparator.comparing((Person a) -> a.boss().name());
                var d = (Comparator<Person>) (Comparator.comparing((Person a) -> a.boss().name()));
              }
            }
            """)
        .doTest();
  }

  @Test
  public void overloadedKey_usesLambda() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.*;

            class Test {
              void f(List<Person> people, List<Map.Entry<String, Integer>> entries) {
                people.sort((a, b) -> a.nick().compareTo(b.nick()));
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.util.*;

            class Test {
              void f(List<Person> people, List<Map.Entry<String, Integer>> entries) {
                people.sort(Comparator.comparing(a -> a.nick()));
              }
            }
            """)
        .doTest();
  }

  @Test
  public void parameterizedType_usesLambda() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.*;

            class Test {
              void f(List<Person> people, List<Map.Entry<String, Integer>> entries) {
                entries.sort((a, b) -> a.getKey().compareTo(b.getKey()));
                entries.sort(
                    (a, b) -> {
                      int res = a.getValue().compareTo(b.getValue());
                      if (res == 0) res = a.getKey().compareTo(b.getKey());
                      return res;
                    });
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.util.*;

            class Test {
              void f(List<Person> people, List<Map.Entry<String, Integer>> entries) {
                entries.sort(Comparator.comparing(a -> a.getKey()));
                entries.sort(Comparator.comparing((Map.Entry<String, Integer> a) -> a.getValue()).thenComparing(a -> a.getKey()));
              }
            }
            """)
        .doTest();
  }

  @Test
  public void reversed() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.*;

            class Test {
              void f(List<Person> people, List<Map.Entry<String, Integer>> entries) {
                people.sort((a, b) -> b.name().compareTo(a.name()));
                people.sort((a, b) -> b.age() - a.age());
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void differentKeys() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.*;

            class Test {
              void f(List<Person> people, List<Map.Entry<String, Integer>> entries) {
                people.sort((a, b) -> a.name().compareTo(b.nick()));
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void sameParameterTwice() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.*;

            class Test {
              void f(List<Person> people, List<Map.Entry<String, Integer>> entries) {
                people.sort((a, b) -> a.name().compareTo(a.name()));
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void otherVariable() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.*;

            class Test {
              void f(List<Person> people, List<Map.Entry<String, Integer>> entries) {
                Person p = people.get(0);
                people.sort((a, b) -> a.name().compareTo(p.name()));
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void keyWithArgument() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.*;

            class Test {
              void f(List<Person> people, List<Map.Entry<String, Integer>> entries) {
                people.sort((a, b) -> a.nick(1).compareTo(b.nick(1)));
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void elementsThemselves() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.*;

            class Test {
              void f(List<Person> people, List<Map.Entry<String, Integer>> entries) {
                List<Integer> ints = new ArrayList<>();
                ints.sort((a, b) -> a.compareTo(b));
                ints.sort((a, b) -> a - b);
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void longSubtraction() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.*;

            class Test {
              void f(List<Person> people, List<Map.Entry<String, Integer>> entries) {
                people.sort((a, b) -> (int) (a.id() - b.id()));
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void comments() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.*;

            class Test {
              void f(List<Person> people, List<Map.Entry<String, Integer>> entries) {
                people.sort(
                    (a, b) -> {
                      // Names are unique.
                      return a.name().compareTo(b.name());
                    });
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void blockWithOtherStatements() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.*;

            class Test {
              void f(List<Person> people, List<Map.Entry<String, Integer>> entries) {
                people.sort(
                    (a, b) -> {
                      int res = a.name().compareTo(b.name());
                      System.out.println(res);
                      return res;
                    });
                people.sort(
                    (a, b) -> {
                      int res = a.name().compareTo(b.name());
                      if (res == 1) res = a.age() - b.age();
                      return res;
                    });
                people.sort(
                    (a, b) -> {
                      int res = a.name().compareTo(b.name());
                      if (res == 0) res = a.age() - b.age();
                      else res = 1;
                      return res;
                    });
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void notAComparator() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.*;

            class Test {
              void f(List<Person> people, List<Map.Entry<String, Integer>> entries) {
                java.util.function.BinaryOperator<Integer> op = (a, b) -> a.hashCode() - b.hashCode();
                java.util.function.ToIntBiFunction<Person, Person> g = (a, b) -> a.age() - b.age();
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void intersectionCast() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.*;

            class Test {
              void f(List<Person> people, List<Map.Entry<String, Integer>> entries) {
                var c = (Comparator<Person> & java.io.Serializable) (a, b) -> a.name().compareTo(b.name());
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void rawComparableKey() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.*;

            class Test {
              void f(List<Person> people, List<Map.Entry<String, Integer>> entries) {
                people.sort((a, b) -> ((Comparable) a.raw()).compareTo(b.raw()));
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void explicitParameterType_isKept() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.*;

            class Test {
              void f(List<Person> people) {
                var c = Collections.reverseOrder((Person a, Person b) -> a.nick().compareTo(b.nick()));
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.util.*;

            class Test {
              void f(List<Person> people) {
                var c = Collections.reverseOrder(Comparator.comparing((Person a) -> a.nick()));
              }
            }
            """)
        .doTest();
  }

  @Test
  public void localClass_usesLambda() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.*;

            class Test {
              void f(List<Person> people) {
                record Point(int x) {}
                List<Point> points = new ArrayList<>();
                points.sort((a, b) -> a.x() - b.x());
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.util.*;

            class Test {
              void f(List<Person> people) {
                record Point(int x) {}
                List<Point> points = new ArrayList<>();
                points.sort(Comparator.comparingInt(a -> a.x()));
              }
            }
            """)
        .doTest();
  }
}

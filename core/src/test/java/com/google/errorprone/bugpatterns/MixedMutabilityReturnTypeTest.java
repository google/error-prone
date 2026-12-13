/*
 * Copyright 2019 The Error Prone Authors.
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
import com.google.errorprone.BugCheckerRefactoringTestHelper.FixChoosers;
import com.google.errorprone.CompilationTestHelper;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

/// Tests for [MixedMutabilityReturnType] bugpattern.
@RunWith(JUnit4.class)
public final class MixedMutabilityReturnTypeTest {
  private final CompilationTestHelper compilationHelper =
      CompilationTestHelper.newInstance(MixedMutabilityReturnType.class, getClass());
  private final BugCheckerRefactoringTestHelper refactoringHelper =
      BugCheckerRefactoringTestHelper.newInstance(MixedMutabilityReturnType.class, getClass());

  @Test
  public void positive() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import java.util.ArrayList;
            import java.util.Collections;
            import java.util.List;

            class Test {
              // BUG: Diagnostic contains: MixedMutabilityReturnType
              List<Integer> foo() {
                if (hashCode() > 0) {
                  return Collections.emptyList();
                }
                return new ArrayList<>();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void whenSuppressed_noWarning() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import java.util.ArrayList;
            import java.util.Collections;
            import java.util.List;

            class Test {
              @SuppressWarnings("MixedMutabilityReturnType")
              List<Integer> foo() {
                if (hashCode() > 0) {
                  return Collections.emptyList();
                }
                return new ArrayList<>();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void tracksActualVariableTypes() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import java.util.ArrayList;
            import java.util.Collections;
            import java.util.List;

            class Test {
              // BUG: Diagnostic contains: MixedMutabilityReturnType
              List<Integer> foo() {
                if (hashCode() > 0) {
                  return Collections.emptyList();
                }
                List<Integer> ints = new ArrayList<>();
                return ints;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void uninferrableTypes_noMatch() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import java.util.ArrayList;
            import java.util.Collections;
            import java.util.List;

            class Test {
              List<Integer> foo() {
                if (hashCode() > 0) {
                  return Collections.emptyList();
                }
                return bar();
              }

              List<Integer> bar() {
                return new ArrayList<>();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void allImmutable_noMatch() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import java.util.Collections;
            import java.util.List;

            class Test {
              List<Integer> foo() {
                if (hashCode() > 0) {
                  return Collections.emptyList();
                }
                return Collections.singletonList(1);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void nullType_noMatch() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import java.util.Collections;
            import java.util.List;

            class Test {
              List<Integer> foo() {
                if (hashCode() > 0) {
                  return null;
                }
                return Collections.singletonList(1);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void immutableEnumSetNotMisclassified() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.common.collect.Sets;
            import java.util.Set;

            class Test {
              enum E {
                A,
                B
              }

              Set<E> test() {
                return Sets.immutableEnumSet(E.A);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void simpleRefactoring() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.ArrayList;
            import java.util.Collections;
            import java.util.List;

            final class Test {
              List<Integer> foo() {
                if (hashCode() > 0) {
                  return Collections.emptyList();
                }
                List<Integer> ints = new ArrayList<>();
                ints.add(1);
                return ints;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableList;

            final class Test {
              ImmutableList<Integer> foo() {
                if (hashCode() > 0) {
                  return ImmutableList.of();
                }
                ImmutableList.Builder<Integer> ints = ImmutableList.builder();
                ints.add(1);
                return ints.build();
              }
            }
            """)
        .setFixChooser(FixChoosers.SECOND)
        .doTest();
  }

  @Test
  public void refactoringOverridable() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.ArrayList;
            import java.util.Collections;
            import java.util.List;

            class Test {
              List<Integer> foo() {
                if (hashCode() > 0) {
                  return Collections.emptyList();
                }
                List<Integer> ints = new ArrayList<>();
                ints.add(1);
                return ints;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableList;
            import java.util.ArrayList;
            import java.util.List;

            class Test {
              List<Integer> foo() {
                if (hashCode() > 0) {
                  return ImmutableList.of();
                }
                List<Integer> ints = new ArrayList<>();
                ints.add(1);
                return ImmutableList.copyOf(ints);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void refactoringCantReplaceWithBuilder() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableList;
            import java.util.ArrayList;
            import java.util.List;

            final class Test {
              List<Integer> foo() {
                if (hashCode() > 0) {
                  return ImmutableList.of();
                }
                List<Integer> ints = new ArrayList<>();
                ints.add(1);
                ints.clear();
                ints.add(2);
                return ints;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableList;
            import java.util.ArrayList;
            import java.util.List;

            final class Test {
              ImmutableList<Integer> foo() {
                if (hashCode() > 0) {
                  return ImmutableList.of();
                }
                List<Integer> ints = new ArrayList<>();
                ints.add(1);
                ints.clear();
                ints.add(2);
                return ImmutableList.copyOf(ints);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void refactoringIgnoresAlreadyImmutableMap() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableMap;
            import java.util.HashMap;
            import java.util.Map;

            final class Test {
              Map<Integer, Integer> foo() {
                if (hashCode() > 0) {
                  return ImmutableMap.of(1, 1);
                }
                Map<Integer, Integer> ints = new HashMap<>();
                ints.put(2, 2);
                return ints;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableMap;

            final class Test {
              ImmutableMap<Integer, Integer> foo() {
                if (hashCode() > 0) {
                  return ImmutableMap.of(1, 1);
                }
                ImmutableMap.Builder<Integer, Integer> ints = ImmutableMap.builder();
                ints.put(2, 2);
                return ints.build();
              }
            }
            """)
        .setFixChooser(FixChoosers.SECOND)
        .doTest();
  }

  @Test
  public void refactoringGuavaFactories() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableList;
            import com.google.common.collect.Lists;
            import java.util.List;

            final class Test {
              List<Integer> foo() {
                if (hashCode() > 0) {
                  return ImmutableList.of(1);
                } else if (hashCode() < 0) {
                  List<Integer> ints = Lists.newArrayList();
                  ints.add(2);
                  return ints;
                } else {
                  List<Integer> ints = Lists.newArrayList(1, 3);
                  ints.add(2);
                  return ints;
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableList;
            import com.google.common.collect.Lists;
            import java.util.List;

            final class Test {
              ImmutableList<Integer> foo() {
                if (hashCode() > 0) {
                  return ImmutableList.of(1);
                } else if (hashCode() < 0) {
                  ImmutableList.Builder<Integer> ints = ImmutableList.builder();
                  ints.add(2);
                  return ints.build();
                } else {
                  List<Integer> ints = Lists.newArrayList(1, 3);
                  ints.add(2);
                  return ImmutableList.copyOf(ints);
                }
              }
            }
            """)
        .setFixChooser(FixChoosers.SECOND)
        .doTest();
  }

  @Test
  public void refactoringTreeMap() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableMap;
            import java.util.Map;
            import java.util.TreeMap;

            final class Test {
              Map<Integer, Integer> foo() {
                if (hashCode() > 0) {
                  return ImmutableMap.of(1, 1);
                }
                Map<Integer, Integer> ints = new TreeMap<>();
                ints.put(2, 1);
                return ints;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableMap;
            import java.util.Map;
            import java.util.TreeMap;

            final class Test {
              ImmutableMap<Integer, Integer> foo() {
                if (hashCode() > 0) {
                  return ImmutableMap.of(1, 1);
                }
                Map<Integer, Integer> ints = new TreeMap<>();
                ints.put(2, 1);
                return ImmutableMap.copyOf(ints);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void refactoringNonLocalReturnedVariable() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.ArrayList;
            import java.util.Collections;
            import java.util.List;

            class Test {
              List<Integer> ints = new ArrayList<>();

              List<Integer> foo() {
                if (hashCode() > 0) {
                  return Collections.emptyList();
                }
                ints.add(1);
                return ints;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableList;
            import java.util.ArrayList;
            import java.util.List;

            class Test {
              List<Integer> ints = new ArrayList<>();

              List<Integer> foo() {
                if (hashCode() > 0) {
                  return ImmutableList.of();
                }
                ints.add(1);
                return ImmutableList.copyOf(ints);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void refactoringWithNestedCollectionsHelper() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.ArrayList;
            import java.util.Collections;
            import java.util.List;

            class Test {
              <T> List<T> foo(T a) {
                if (hashCode() > 0) {
                  return new ArrayList<>(Collections.singleton(a));
                }
                return Collections.singletonList(a);
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableList;
            import java.util.ArrayList;
            import java.util.Collections;
            import java.util.List;

            class Test {
              <T> List<T> foo(T a) {
                if (hashCode() > 0) {
                  return ImmutableList.copyOf(new ArrayList<>(Collections.singleton(a)));
                }
                return ImmutableList.of(a);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void refactoringWithVar() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.ArrayList;
            import java.util.Collections;
            import java.util.List;

            final class Test {
              List<Object> foo() {
                if (hashCode() > 0) {
                  return Collections.emptyList();
                }
                var ints = new ArrayList<>();
                ints.add(1);
                return ints;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableList;

            final class Test {
              ImmutableList<Object> foo() {
                if (hashCode() > 0) {
                  return ImmutableList.of();
                }
                var ints = ImmutableList.builder();
                ints.add(1);
                return ints.build();
              }
            }
            """)
        .setFixChooser(FixChoosers.SECOND)
        .doTest();
  }

  /// Regression test for b/192399621
  @Test
  public void biMap_doesNotCrash() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.common.collect.BiMap;
            import com.google.common.collect.HashBiMap;
            import com.google.common.collect.ImmutableBiMap;

            class Test {
              // BUG: Diagnostic contains: MixedMutabilityReturnType
              public BiMap<String, String> foo() {
                if (hashCode() > 0) {
                  return ImmutableBiMap.of();
                }
                return HashBiMap.create(5);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void multimap_refactoringWithBuilder() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import com.google.common.collect.ArrayListMultimap;
            import com.google.common.collect.ImmutableMultimap;
            import com.google.common.collect.Multimap;

            final class Test {
              Multimap<String, Integer> foo() {
                if (hashCode() > 0) {
                  return ImmutableMultimap.of();
                }
                Multimap<String, Integer> map = ArrayListMultimap.create();
                map.put("a", 1);
                return map;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableMultimap;

            final class Test {
              ImmutableMultimap<String, Integer> foo() {
                if (hashCode() > 0) {
                  return ImmutableMultimap.of();
                }
                ImmutableMultimap.Builder<String, Integer> map = ImmutableMultimap.builder();
                map.put("a", 1);
                return map.build();
              }
            }
            """)
        .setFixChooser(FixChoosers.SECOND)
        .doTest();
  }

  @Test
  public void multimapWithHashMultimap_skipsBuilderFix() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import com.google.common.collect.HashMultimap;
            import com.google.common.collect.ImmutableMultimap;
            import com.google.common.collect.Multimap;

            final class Test {
              Multimap<String, Integer> foo() {
                if (hashCode() > 0) {
                  return ImmutableMultimap.of();
                }
                Multimap<String, Integer> map = HashMultimap.create();
                map.put("a", 1);
                return map;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import com.google.common.collect.HashMultimap;
            import com.google.common.collect.ImmutableMultimap;
            import com.google.common.collect.Multimap;

            final class Test {
              ImmutableMultimap<String, Integer> foo() {
                if (hashCode() > 0) {
                  return ImmutableMultimap.of();
                }
                Multimap<String, Integer> map = HashMultimap.create();
                map.put("a", 1);
                return ImmutableMultimap.copyOf(map);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void listMultimap_refactoringWithBuilder() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import com.google.common.collect.ArrayListMultimap;
            import com.google.common.collect.ImmutableListMultimap;
            import com.google.common.collect.ListMultimap;

            final class Test {
              ListMultimap<String, Integer> foo() {
                if (hashCode() > 0) {
                  return ImmutableListMultimap.of();
                }
                ListMultimap<String, Integer> map = ArrayListMultimap.create();
                map.put("a", 1);
                return map;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableListMultimap;

            final class Test {
              ImmutableListMultimap<String, Integer> foo() {
                if (hashCode() > 0) {
                  return ImmutableListMultimap.of();
                }
                ImmutableListMultimap.Builder<String, Integer> map = ImmutableListMultimap.builder();
                map.put("a", 1);
                return map.build();
              }
            }
            """)
        .setFixChooser(FixChoosers.SECOND)
        .doTest();
  }

  @Test
  public void setMultimap_refactoringWithBuilder() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import com.google.common.collect.HashMultimap;
            import com.google.common.collect.ImmutableSetMultimap;
            import com.google.common.collect.SetMultimap;

            final class Test {
              SetMultimap<String, Integer> foo() {
                if (hashCode() > 0) {
                  return ImmutableSetMultimap.of();
                }
                SetMultimap<String, Integer> map = HashMultimap.create();
                map.put("a", 1);
                return map;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableSetMultimap;

            final class Test {
              ImmutableSetMultimap<String, Integer> foo() {
                if (hashCode() > 0) {
                  return ImmutableSetMultimap.of();
                }
                ImmutableSetMultimap.Builder<String, Integer> map = ImmutableSetMultimap.builder();
                map.put("a", 1);
                return map.build();
              }
            }
            """)
        .setFixChooser(FixChoosers.SECOND)
        .doTest();
  }

  @Test
  public void setMultimap_treeMultimap() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableSetMultimap;
            import com.google.common.collect.SetMultimap;
            import com.google.common.collect.TreeMultimap;

            final class Test {
              SetMultimap<String, Integer> foo() {
                if (hashCode() > 0) {
                  return ImmutableSetMultimap.of();
                }
                SetMultimap<String, Integer> map = TreeMultimap.create();
                map.put("a", 1);
                return map;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableSetMultimap;
            import com.google.common.collect.SetMultimap;
            import com.google.common.collect.TreeMultimap;

            final class Test {
              ImmutableSetMultimap<String, Integer> foo() {
                if (hashCode() > 0) {
                  return ImmutableSetMultimap.of();
                }
                SetMultimap<String, Integer> map = TreeMultimap.create();
                map.put("a", 1);
                return ImmutableSetMultimap.copyOf(map);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void listMultimap_multimapBuilder() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableListMultimap;
            import com.google.common.collect.ListMultimap;
            import com.google.common.collect.MultimapBuilder;

            final class Test {
              ListMultimap<String, Integer> foo() {
                if (hashCode() > 0) {
                  return ImmutableListMultimap.of();
                }
                ListMultimap<String, Integer> map = MultimapBuilder.hashKeys().arrayListValues().build();
                map.put("a", 1);
                return map;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableListMultimap;
            import com.google.common.collect.ListMultimap;
            import com.google.common.collect.MultimapBuilder;

            final class Test {
              ImmutableListMultimap<String, Integer> foo() {
                if (hashCode() > 0) {
                  return ImmutableListMultimap.of();
                }
                ListMultimap<String, Integer> map = MultimapBuilder.hashKeys().arrayListValues().build();
                map.put("a", 1);
                return ImmutableListMultimap.copyOf(map);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void allImmutableMultimaps_noMatch() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableListMultimap;
            import com.google.common.collect.ImmutableSetMultimap;
            import com.google.common.collect.Multimap;

            final class Test {
              Multimap<String, Integer> foo() {
                if (hashCode() > 0) {
                  return ImmutableListMultimap.of();
                }
                return ImmutableSetMultimap.of("a", 1);
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void allMutableMultimaps_noMatch() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import com.google.common.collect.ArrayListMultimap;
            import com.google.common.collect.LinkedListMultimap;
            import com.google.common.collect.ListMultimap;

            final class Test {
              ListMultimap<String, Integer> foo() {
                if (hashCode() > 0) {
                  return ArrayListMultimap.create();
                }
                return LinkedListMultimap.create();
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void hashSet_refactoringWithBuilder() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.Collections;
            import java.util.HashSet;
            import java.util.Set;

            final class Test {
              Set<Integer> foo() {
                if (hashCode() > 0) {
                  return Collections.emptySet();
                }
                Set<Integer> ints = new HashSet<>();
                ints.add(1);
                return ints;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableSet;

            final class Test {
              ImmutableSet<Integer> foo() {
                if (hashCode() > 0) {
                  return ImmutableSet.of();
                }
                ImmutableSet.Builder<Integer> ints = ImmutableSet.builder();
                ints.add(1);
                return ints.build();
              }
            }
            """)
        .setFixChooser(FixChoosers.SECOND)
        .doTest();
  }

  @Test
  public void singletonMapAndMapsFactory_refactoringWithBuilder() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import com.google.common.collect.Maps;
            import java.util.Collections;
            import java.util.Map;

            final class Test {
              Map<String, Integer> foo() {
                if (hashCode() > 0) {
                  return Collections.singletonMap("a", 1);
                }
                Map<String, Integer> map = Maps.newHashMap();
                map.put("b", 2);
                return map;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableMap;

            final class Test {
              ImmutableMap<String, Integer> foo() {
                if (hashCode() > 0) {
                  return ImmutableMap.of("a", 1);
                }
                ImmutableMap.Builder<String, Integer> map = ImmutableMap.builder();
                map.put("b", 2);
                return map.build();
              }
            }
            """)
        .setFixChooser(FixChoosers.SECOND)
        .doTest();
  }

  @Test
  public void jdkImmutableFactoriesAndStreamToList() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.ArrayList;
            import java.util.List;
            import java.util.stream.Stream;

            final class Test {
              List<String> listOf() {
                if (hashCode() > 0) {
                  return List.of("a");
                }
                return new ArrayList<>();
              }

              List<String> streamToList(Stream<String> stream) {
                if (hashCode() > 0) {
                  return stream.toList();
                }
                return new ArrayList<>();
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableList;
            import java.util.ArrayList;
            import java.util.List;
            import java.util.stream.Stream;

            final class Test {
              ImmutableList<String> listOf() {
                if (hashCode() > 0) {
                  return ImmutableList.copyOf(List.of("a"));
                }
                return ImmutableList.copyOf(new ArrayList<>());
              }

              ImmutableList<String> streamToList(Stream<String> stream) {
                if (hashCode() > 0) {
                  return ImmutableList.copyOf(stream.toList());
                }
                return ImmutableList.copyOf(new ArrayList<>());
              }
            }
            """)
        .doTest();
  }

  @Test
  public void sortedMapAndSortedSet_useCopyOfSorted() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableSortedMap;
            import java.util.Collections;
            import java.util.SortedMap;
            import java.util.SortedSet;
            import java.util.TreeMap;
            import java.util.TreeSet;

            class Test {
              SortedMap<String, Integer> sortedMap() {
                if (hashCode() > 0) {
                  return ImmutableSortedMap.of();
                }
                return new TreeMap<>();
              }

              SortedSet<String> sortedSet() {
                if (hashCode() > 0) {
                  return Collections.emptySortedSet();
                }
                return new TreeSet<>();
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableSortedMap;
            import com.google.common.collect.ImmutableSortedSet;
            import java.util.SortedMap;
            import java.util.SortedSet;
            import java.util.TreeMap;
            import java.util.TreeSet;

            class Test {
              SortedMap<String, Integer> sortedMap() {
                if (hashCode() > 0) {
                  return ImmutableSortedMap.of();
                }
                return ImmutableSortedMap.copyOfSorted(new TreeMap<>());
              }

              SortedSet<String> sortedSet() {
                if (hashCode() > 0) {
                  return ImmutableSortedSet.of();
                }
                return ImmutableSortedSet.copyOfSorted(new TreeSet<>());
              }
            }
            """)
        .doTest();
  }

  @Test
  public void multisetAndTable() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import com.google.common.collect.HashBasedTable;
            import com.google.common.collect.HashMultiset;
            import com.google.common.collect.ImmutableMultiset;
            import com.google.common.collect.ImmutableTable;
            import com.google.common.collect.Multiset;
            import com.google.common.collect.Table;

            final class Test {
              Multiset<String> multiset() {
                if (hashCode() > 0) {
                  return ImmutableMultiset.of();
                }
                return HashMultiset.create();
              }

              Table<String, String, Integer> table() {
                if (hashCode() > 0) {
                  return ImmutableTable.of();
                }
                Table<String, String, Integer> table = HashBasedTable.create();
                table.put("r", "c", 1);
                return table;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import com.google.common.collect.HashMultiset;
            import com.google.common.collect.ImmutableMultiset;
            import com.google.common.collect.ImmutableTable;

            final class Test {
              ImmutableMultiset<String> multiset() {
                if (hashCode() > 0) {
                  return ImmutableMultiset.of();
                }
                return ImmutableMultiset.copyOf(HashMultiset.create());
              }

              ImmutableTable<String, String, Integer> table() {
                if (hashCode() > 0) {
                  return ImmutableTable.of();
                }
                ImmutableTable.Builder<String, String, Integer> table = ImmutableTable.builder();
                table.put("r", "c", 1);
                return table.build();
              }
            }
            """)
        .setFixChooser(fixes -> fixes.size() > 1 ? fixes.get(1) : fixes.get(0))
        .doTest();
  }

  @Test
  public void immutableReturnBeforeCollectionsFactory_fixesAllReturns() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableList;
            import java.util.ArrayList;
            import java.util.Collections;
            import java.util.List;

            final class Test {
              List<String> foo(int x) {
                if (x == 1) {
                  return ImmutableList.of("a");
                }
                if (x == 2) {
                  return Collections.emptyList();
                }
                return new ArrayList<>();
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableList;
            import java.util.ArrayList;

            final class Test {
              ImmutableList<String> foo(int x) {
                if (x == 1) {
                  return ImmutableList.of("a");
                }
                if (x == 2) {
                  return ImmutableList.of();
                }
                return ImmutableList.copyOf(new ArrayList<>());
              }
            }
            """)
        .doTest();
  }
}

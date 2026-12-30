/*
 * Copyright 2016 The Error Prone Authors.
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

import static com.google.common.truth.TruthJUnit.assume;

import com.google.errorprone.BugCheckerRefactoringTestHelper;
import com.google.errorprone.CompilationTestHelper;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

/// @author gak@google.com (Gregory Kick)
@RunWith(JUnit4.class)
@SuppressWarnings("MisformattedTestData") // some intentional unused imports in input data!
public class RemoveUnusedImportsTest {
  private final BugCheckerRefactoringTestHelper testHelper =
      BugCheckerRefactoringTestHelper.newInstance(RemoveUnusedImports.class, getClass());

  private final CompilationTestHelper compilationTestHelper =
      CompilationTestHelper.newInstance(RemoveUnusedImports.class, getClass());

  @Test
  public void basicUsageTest() {
    testHelper
        .addInputLines(
            "in/Test.java",
            """
            import static com.google.common.base.Preconditions.checkNotNull;
            import static java.util.Collections.emptySet;

            import java.util.Collection;
            import java.util.HashSet;
            import java.util.Set;
            import java.util.UUID;

            public class Test {
              private final Object object;

              Test(Object object) {
                this.object = checkNotNull(object);
              }

              Set<UUID> someMethod(Collection<UUID> collection) {
                if (collection.isEmpty()) {
                  return emptySet();
                }
                return new HashSet<>(collection);
              }
            }
            """)
        .addOutputLines(
            "out/Test.java",
            """
            import static com.google.common.base.Preconditions.checkNotNull;
            import static java.util.Collections.emptySet;

            import java.util.Collection;
            import java.util.HashSet;
            import java.util.Set;
            import java.util.UUID;

            public class Test {
              private final Object object;

              Test(Object object) {
                this.object = checkNotNull(object);
              }

              Set<UUID> someMethod(Collection<UUID> collection) {
                if (collection.isEmpty()) {
                  return emptySet();
                }
                return new HashSet<>(collection);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void useInSelect() {
    testHelper
        .addInputLines(
            "in/Test.java",
            """
            import java.util.Map;

            public class Test {
              Map.Entry<String, String> e;
            }
            """)
        .addOutputLines(
            "out/Test.java",
            """
            import java.util.Map;

            public class Test {
              Map.Entry<String, String> e;
            }
            """)
        .doTest();
  }

  @Test
  public void useInJavadocSee() {
    testHelper
        .addInputLines(
            "in/Test.java",
            """
            import java.util.Map;

            /**
             * @see Map
             */
            public class Test {}
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void useInJavadocSeeSelect() {
    testHelper
        .addInputLines(
            "in/Test.java",
            """
            import java.util.Map;

            /**
             * @see Map#get
             */
            public class Test {}
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void useInJavadocLink() {
    testHelper
        .addInputLines(
            "in/Test.java",
            """
            import java.util.Map;

            /** {@link Map} */
            public class Test {}
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void useInJavadocLink_selfReferenceDoesNotBreak() {
    testHelper
        .addInputLines(
            "in/Test.java",
            """
            /** {@link #blah} */
            public class Test {
              void blah() {}
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void useInJavadocLinkSelect() {
    testHelper
        .addInputLines(
            "in/Test.java",
            """
            import java.util.Map;

            /** {@link Map#get} */
            public class Test {}
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void diagnosticPosition() {
    CompilationTestHelper.newInstance(RemoveUnusedImports.class, getClass())
        .addSourceLines(
            "Test.java",
            """
            package test;

            import java.util.ArrayList;
            // BUG: Diagnostic contains:
            import java.util.LinkedList;
            import java.util.List;

            public class Test {
              List<String> xs = new ArrayList<>();
            }
            """)
        .doTest();
  }

  @Test
  public void diagnosticListsUnusedImports() {
    CompilationTestHelper.newInstance(RemoveUnusedImports.class, getClass())
        .addSourceLines(
            "Test.java",
            """
            package test;

            import java.util.ArrayList;
            // BUG: Diagnostic contains: java.util.LinkedList, java.util.Map, java.util.Set
            import java.util.LinkedList;
            import java.util.List;
            import java.util.Map;
            import java.util.Set;

            public class Test {
              List<String> xs = new ArrayList<>();
            }
            """)
        .doTest();
  }

  @Test
  public void useInJavadocParameter() {
    testHelper
        .addInputLines(
            "in/Test.java",
            """
            import java.util.Collection;
            import java.util.List;

            /** {@link List#containsAll(Collection)} */
            public class Test {}
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void qualifiedJavadoc() {
    testHelper
        .addInputLines(
            "in/Test.java",
            """
            import java.util.Map;

            /** {@link java.util.List} {@link Map.Entry} */
            public class Test {}
            """)
        .addOutputLines(
            "out/Test.java",
            """
            import java.util.Map;

            /** {@link java.util.List} {@link Map.Entry} */
            public class Test {}
            """)
        .doTest();
  }

  @Test
  public void parameterErasure() {
    testHelper
        .addInputLines(
            "in/A.java",
            """
            import java.util.Collection;

            public class A<T extends Collection> {
              public void foo(T t) {}
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "in/B.java",
            """
            import java.util.Collection;
            import java.util.List;

            public class B extends A<List> {
              /** {@link #foo(Collection)} {@link #foo(List)} */
              public void foo(List t) {}
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void atSee() {
    testHelper
        .addInputLines(
            "Lib.java",
            """
            import java.nio.file.Path;

            class Lib {
              static void f(Path... ps) {}
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "in/Test.java",
            """
            import java.nio.file.Path;

            class Test {
              /**
               * @see Lib#f(Path[])
               */
              void f() {}
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void multipleTopLevelClasses() {
    CompilationTestHelper.newInstance(RemoveUnusedImports.class, getClass())
        .addSourceLines(
            "MultipleTopLevelClasses.java",
            """
            import java.util.List;
            import java.util.Set;

            public class MultipleTopLevelClasses {
              List x;
            }

            class Evil {
              Set x;
            }
            """)
        .doTest();
  }

  @Test
  public void unusedInPackageInfo() {
    testHelper
        .addInputLines(
            "in/com/example/package-info.java",
            """
            package com.example;


            """)
        .addOutputLines(
            "out/com/example/package-info.java",
            """
            package com.example;
            """) // The package statement's trailing newline is retained
        .doTest();
  }

  @Test
  public void b69984547() {
    testHelper
        .addInputLines(
            "android/app/PendingIntent.java",
            """
            package android.app;

            public class PendingIntent {}
            """)
        .expectUnchanged()
        .addInputLines(
            "android/app/AlarmManager.java",
            """
            package android.app;

            public class AlarmManager {
              public void set(int type, long triggerAtMillis, PendingIntent operation) {}
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "in/Test.java",
            """
            import android.app.PendingIntent;

            /** {@link android.app.AlarmManager#containsAll(int, long, PendingIntent)} */
            public class Test {}
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void b70690930() {
    testHelper
        .addInputLines(
            "a/One.java",
            """
            package a;

            public class One {}
            """)
        .expectUnchanged()
        .addInputLines(
            "a/Two.java",
            """
            package a;

            public class Two {}
            """)
        .expectUnchanged()
        .addInputLines(
            "p/Lib.java",
            """
            package p;

            import a.One;
            import a.Two;

            public class Lib {
              private static class I {
                public void f(One a) {}
              }

              public static class J {
                public void f(Two a) {}
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "p/Test.java",
            """
            package p;

            import a.One;
            import a.Two;

            /** {@link Lib.I#f(One)} {@link Lib.J#f(Two)} */
            public class Test {}
            """)
        .addOutputLines(
            "out/p/Test.java",
            """
            package p;

            import a.Two;

            /** {@link Lib.I#f(One)} {@link Lib.J#f(Two)} */
            public class Test {}
            """)
        .doTest();
  }

  @Test
  public void b390690031() {
    testHelper
        .addInputLines(
            "a/One.java",
            """
            package a;

            import java.lang.annotation.ElementType;
            import java.lang.annotation.Target;

            @Target({ElementType.CONSTRUCTOR, ElementType.METHOD})
            public @interface One {}
            """)
        .expectUnchanged()
        .addInputLines(
            "a/Two.java",
            """
            package a;

            import java.lang.annotation.ElementType;
            import java.lang.annotation.Target;

            @Target({ElementType.CONSTRUCTOR, ElementType.METHOD})
            public @interface Two {}
            """)
        .expectUnchanged()
        .addInputLines(
            "p/Test.java",
            """
            package p;

            import a.One;

            public record Test(int z, @One int x, int y) {}
            """)
        .addOutputLines(
            "out/p/Test.java",
            """
            package p;

            import a.One;

            public record Test(int z, @One int x, int y) {}
            """)
        .doTest();
  }

  @Test
  public void recordComponentAnnotation_enumConstant() {
    compilationTestHelper
        .addSourceLines(
            "p/Test.java",
            """
            package p;

            import static java.lang.annotation.ElementType.FIELD;
            // BUG: Diagnostic contains:
            import static java.lang.annotation.ElementType.METHOD;

            import java.lang.annotation.ElementType;
            import java.lang.annotation.Target;

            public record Test(@Tag(FIELD) int x) {
              @Target(ElementType.RECORD_COMPONENT)
              @interface Tag {
                ElementType value();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void shadowed_apparentUsageReported() {
    compilationTestHelper
        .addSourceLines(
            "A.java",
            """
            package pkg;

            class A {
              interface List {}
            }
            """)
        .addSourceLines(
            "B.java",
            """
            package pkg;

            // BUG: Diagnostic contains: resolves to pkg.A.List
            import java.util.List;

            class B extends A {
              List foo() {
                return null;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void methodShadowed_apparentUsageReported() {
    compilationTestHelper
        .addSourceLines(
            "A.java",
            """
            package pkg;

            class A {
              String format() {
                return null;
              }
            }
            """)
        .addSourceLines(
            "B.java",
            """
            package pkg;

            // BUG: Diagnostic contains: resolves to pkg.A#format
            import static java.lang.String.format;

            class B extends A {
              String test() {
                return format();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void staticFieldImportShadowed_apparentUsageReported() {
    compilationTestHelper
        .addSourceLines(
            "A.java",
            """
            package pkg;

            class A {
              static final int MINUTES = 1;
            }
            """)
        .addSourceLines(
            "B.java",
            """
            package pkg;

            // BUG: Diagnostic contains: resolves to pkg.A#MINUTES
            import static java.util.concurrent.TimeUnit.MINUTES;

            class B extends A {
              int test() {
                return MINUTES;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void redundantImportInSwitch() {
    testHelper
        .addInputLines(
            "Test.java",
            """
            import static java.lang.annotation.ElementType.FIELD;
            import static java.lang.annotation.ElementType.METHOD;

            import java.lang.annotation.ElementType;

            class Test {
              public void test(ElementType test) {
                String result =
                    switch (test) {
                      case METHOD -> "m";
                      case FIELD -> "f";
                      default -> "o";
                    };
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.lang.annotation.ElementType;

            class Test {
              public void test(ElementType test) {
                String result =
                    switch (test) {
                      case METHOD -> "m";
                      case FIELD -> "f";
                      default -> "o";
                    };
              }
            }
            """)
        .doTest();
  }

  @Test
  public void redundantImportInSwitch_findingDescription() {
    compilationTestHelper
        .addSourceLines(
            "Test.java",
            """
            import java.lang.annotation.ElementType;

            // BUG: Diagnostic contains: enum constant
            import static java.lang.annotation.ElementType.FIELD;
            import static java.lang.annotation.ElementType.METHOD;

            class Test {
              public void test(ElementType test) {
                String result =
                    switch (test) {
                      case METHOD -> "m";
                      case FIELD -> "f";
                      default -> "o";
                    };
              }
            }
            """)
        .doTest();
  }

  @Test
  public void nonRedundantImportInSwitch() {
    testHelper
        .addInputLines(
            "Test.java",
            """
            import static java.lang.annotation.ElementType.FIELD;
            import static java.lang.annotation.ElementType.METHOD;

            class Test {
              public void test(Object test) {
                String result =
                    switch (test) {
                      case METHOD -> "m";
                      case FIELD -> "f";
                      default -> "o";
                    };
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void useInMarkdownJavadocLinks() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    testHelper
        .addInputLines(
            "in/Test.java",
            """
            import java.util.Collection;
            import java.util.List;
            import java.util.Map;
            import java.util.Set;

            /// References [Map], [entries][Set], [Map#get], and [List#containsAll(Collection)].
            public class Test {}
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void useInMarkdownJavadocSee() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    testHelper
        .addInputLines(
            "in/Test.java",
            """
            import java.util.Map;

            /// @see Map#get
            public class Test {}
            """)
        .expectUnchanged()
        .doTest();
  }
}

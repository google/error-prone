/*
 * Copyright 2021 The Error Prone Authors.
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

package com.google.errorprone.bugpatterns.inlineme;

import static com.google.errorprone.bugpatterns.inlineme.Inliner.PREFIX_FLAG;

import com.google.errorprone.BugCheckerRefactoringTestHelper;
import com.google.errorprone.CompilationTestHelper;
import com.google.errorprone.scanner.ScannerSupplier;
import org.junit.Ignore;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

/// Tests for the [Inliner].
@RunWith(JUnit4.class)
public class InlinerTest {
  /*
    We expect that all @InlineMe annotations we try to use as inlineable targets are valid,
    so we run both checkers here. If the Validator trips on a method, we'll suggest some
    replacement which should trip up the checker.
  */
  private final BugCheckerRefactoringTestHelper refactoringTestHelper =
      BugCheckerRefactoringTestHelper.newInstance(
          ScannerSupplier.fromBugCheckerClasses(Inliner.class, Validator.class), getClass());

  @Test
  public void instanceMethod_withThisLiteral() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @Deprecated
              @InlineMe(replacement = "this.foo2(value)")
              public void foo1(String value) {
                foo2(value);
              }

              public void foo2(String value) {}
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
                client.foo1("frobber!");
                client.foo1("don't change this!");
              }
            }
            """)
        .addOutputLines(
            "out/Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
                client.foo2("frobber!");
                client.foo2("don't change this!");
              }
            }
            """)
        .doTest();
  }

  @Test
  public void nestedQuotes() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @Deprecated
              @InlineMe(replacement = "this.after(foo)")
              public String before(String foo) {
                return after(foo);
              }

              public String after(String foo) {
                return "frobber";
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
                String result = client.before("\\"");
              }
            }
            """)
        .addOutputLines(
            "out/Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
                String result = client.after("\\"");
              }
            }
            """)
        .doTest();
  }

  @Test
  public void method_withParamSwap() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @Deprecated
              @InlineMe(replacement = "this.after(paramB, paramA)")
              public void before(String paramA, String paramB) {
                after(paramB, paramA);
              }

              public void after(String paramB, String paramA) {}
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
                String a = "a";
                String b = "b";
                client.before(a, b);
              }
            }
            """)
        .addOutputLines(
            "out/Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
                String a = "a";
                String b = "b";
                client.after(b, a);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void method_withReturnStatement() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @Deprecated
              @InlineMe(replacement = "this.after()")
              public String before() {
                return after();
              }

              public String after() {
                return "frobber";
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
                String result = client.before();
              }
            }
            """)
        .addOutputLines(
            "out/Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
                String result = client.after();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void staticMethod_explicitTypeParam() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            package com.google.foo;

            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @Deprecated
              @InlineMe(
                  replacement = "Client.after()",
                  imports = {"com.google.foo.Client"})
              public static <T> T before() {
                return after();
              }

              public static <T> T after() {
                return (T) null;
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            package com.google.foo;

            public final class Caller {
              public void doTest() {
                String str = Client.<String>before();
              }
            }
            """)
        .addOutputLines(
            "out/Caller.java",
            "package com.google.foo;",
            "public final class Caller {",
            "  public void doTest() {",
            // TODO(b/166285406): Client.<String>after();
            "    String str = Client.after();",
            "  }",
            "}")
        .doTest();
  }

  @Test
  public void staticMethod_explicitTypeParam_specifiedInReplacement() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            package com.google.foo;

            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @Deprecated
              @InlineMe(
                  replacement = "Client.<T>after()",
                  imports = {"com.google.foo.Client"})
              public static <T> T before() {
                return Client.<T>after();
              }

              public static <T> T after() {
                return (T) null;
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            package com.google.foo;

            public final class Caller {
              public void doTest() {
                String str = Client.<String>before();
              }
            }
            """)
        .addOutputLines(
            "out/Caller.java",
            """
            package com.google.foo;

            public final class Caller {
              public void doTest() {
                String str = Client.<String>after();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void staticMethod_twoTypeParams_methodCallInlining() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            package com.google.foo;

            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @Deprecated
              @InlineMe(
                  replacement = "Client.<V>after()",
                  imports = {"com.google.foo.Client"})
              public static <K, V> V before() {
                return Client.<V>after();
              }

              public static <V> V after() {
                return null;
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            package com.google.foo;

            public final class Caller {
              public void doTest() {
                String x = Client.before();
                String y = Client.<Integer, String>before();
              }
            }
            """)
        .addOutputLines(
            "out/Caller.java",
            """
            package com.google.foo;

            public final class Caller {
              public void doTest() {
                String x = Client.after();
                String y = Client.<String>after();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void staticMethod_twoTypeParams_constructorInlining() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            package com.google.foo;

            import com.google.errorprone.annotations.InlineMe;
            import java.util.ArrayList;
            import java.util.List;

            public final class Client {
              @Deprecated
              @InlineMe(
                  replacement = "new ArrayList<V>()",
                  imports = {"java.util.ArrayList"})
              public static <K, V> List<V> create() {
                return new ArrayList<V>();
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            package com.google.foo;

            import java.util.List;

            public final class Caller {
              public void doTest() {
                List<String> x = Client.create();
                var y = Client.<Integer, String>create();
              }
            }
            """)
        .addOutputLines(
            "out/Caller.java",
            """
            package com.google.foo;

            import java.util.ArrayList;
            import java.util.List;

            public final class Caller {
              public void doTest() {
                List<String> x = new ArrayList<>();
                var y = new ArrayList<String>();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void staticMethod_typeParam_castInlining() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            package com.google.foo;

            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @Deprecated
              @InlineMe(replacement = "(T) o")
              public static <T> T cast(Object o) {
                return (T) o;
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            package com.google.foo;

            public final class Caller {
              public void doTest(Object obj, String strObj) {
                Object o1 = Client.cast(obj);
                String s1 = Client.<String>cast(obj);
                String s2 = Client.cast(strObj);
              }
            }
            """)
        .addOutputLines(
            "out/Caller.java",
            """
            package com.google.foo;

            public final class Caller {
              public void doTest(Object obj, String strObj) {
                Object o1 = obj;
                String s1 = (String) obj;
                String s2 = strObj;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void instanceMethod_explicitTypeParam() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            package com.google.foo;

            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @Deprecated
              @InlineMe(replacement = "this.<T>after()")
              public <T> T before() {
                return this.<T>after();
              }

              public <T> T after() {
                return null;
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            package com.google.foo;

            public final class Caller {
              public void doTest(Client client, Object obj) {
                String str1 = client.<String>before();
                String str2 = client.before();
                String str3 = ((Client) obj).<String>before();
                String str4 = ((Client) obj).before();
              }
            }
            """)
        .addOutputLines(
            "out/Caller.java",
            """
            package com.google.foo;

            public final class Caller {
              public void doTest(Client client, Object obj) {
                String str1 = client.<String>after();
                String str2 = client.after();
                String str3 = ((Client) obj).<String>after();
                String str4 = ((Client) obj).after();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void staticMethod_twoTypeParams_bothInReplacement() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            package com.google.foo;

            import com.google.errorprone.annotations.InlineMe;
            import java.util.HashMap;
            import java.util.Map;

            public final class Client {
              @Deprecated
              @InlineMe(
                  replacement = "new HashMap<K, V>()",
                  imports = {"java.util.HashMap"})
              public static <K, V> Map<K, V> createMap() {
                return new HashMap<K, V>();
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            package com.google.foo;

            import java.util.Map;

            public final class Caller {
              public void doTest() {
                Map<String, Integer> map = Client.<String, Integer>createMap();
              }
            }
            """)
        .addOutputLines(
            "out/Caller.java",
            """
            package com.google.foo;

            import java.util.HashMap;
            import java.util.Map;

            public final class Caller {
              public void doTest() {
                Map<String, Integer> map = new HashMap<String, Integer>();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void instanceMethod_withConflictingImport() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            import com.google.errorprone.annotations.InlineMe;
            import java.time.Duration;

            public final class Client {
              private Duration deadline = Duration.ofSeconds(5);

              @Deprecated
              @InlineMe(
                  replacement = "this.setDeadline(Duration.ofMillis(millis))",
                  imports = {"java.time.Duration"})
              public void setDeadline(long millis) {
                setDeadline(Duration.ofMillis(millis));
              }

              public void setDeadline(Duration deadline) {
                this.deadline = deadline;
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            import org.joda.time.Duration;

            public final class Caller {
              public void doTest() {
                Duration jodaDuration = Duration.millis(42);
                Client client = new Client();
                client.setDeadline(42);
              }
            }
            """)
        .addOutputLines(
            "out/Caller.java",
            """
            import org.joda.time.Duration;

            public final class Caller {
              public void doTest() {
                Duration jodaDuration = Duration.millis(42);
                Client client = new Client();
                client.setDeadline(java.time.Duration.ofMillis(42));
              }
            }
            """)
        .doTest();
  }

  @Test
  public void instanceMethod_withPartiallyQualifiedInnerType() {
    refactoringTestHelper
        .addInputLines(
            "A.java",
            """
            package com.google;

            public class A {
              public static class Inner {
                public static void foo() {}
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Client.java",
            """
            import com.google.A;
            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @Deprecated
              @InlineMe(replacement = "A.Inner.foo()", imports = "com.google.A")
              public void something() {
                A.Inner.foo();
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
                client.something();
              }
            }
            """)
        .addOutputLines(
            "out/Caller.java",
            """
            import com.google.A;

            public final class Caller {
              public void doTest() {
                Client client = new Client();
                A.Inner.foo();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void instanceMethod_withConflictingMethodNameAndParameterName() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              private long deadline = 5000;

              @Deprecated
              @InlineMe(replacement = "this.millis(millis)")
              public void setDeadline(long millis) {
                millis(millis);
              }

              public void millis(long millis) {
                this.deadline = millis;
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
                client.setDeadline(42);
              }
            }
            """)
        .addOutputLines(
            "out/Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
                client.millis(42);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void staticMethod_withStaticImport_withImport() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            package com.google.test;

            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @Deprecated
              @InlineMe(
                  replacement = "Client.after(value)",
                  imports = {"com.google.test.Client"})
              public static void before(int value) {
                after(value);
              }

              public static void after(int value) {}
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            import static com.google.test.Client.before;

            public final class Caller {
              public void doTest() {
                before(42);
              }
            }
            """)
        .addOutputLines(
            "Caller.java",
            """
            import static com.google.test.Client.before;

            import com.google.test.Client;

            public final class Caller {
              public void doTest() {
                Client.after(42);
              }
            }
            """)
        .doTest();
  }

  // With the new suggester implementation, we always import the surrounding class, so the suggested
  // replacement here isn't considered valid.
  @Ignore("b/176439392")
  @Test
  public void staticMethod_withStaticImport_withStaticImportReplacement() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            package com.google.test;

            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @Deprecated
              @InlineMe(
                  replacement = "after(value)",
                  staticImports = {"com.google.test.Client.after"})
              public static void before(int value) {
                after(value);
              }

              public static void after(int value) {}
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            import static com.google.test.Client.before;

            public final class Caller {
              public void doTest() {
                before(42);
              }
            }
            """)
        .addOutputLines(
            "Caller.java",
            """
            import static com.google.test.Client.after;
            import static com.google.test.Client.before;

            public final class Caller {
              public void doTest() {
                after(42);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void instanceMethodCalledBySubtype() {
    refactoringTestHelper
        .addInputLines(
            "Parent.java",
            """
            package com.google.test;

            import com.google.errorprone.annotations.InlineMe;
            import java.time.Duration;

            public class Parent {
              @Deprecated
              @InlineMe(
                  replacement = "this.after(Duration.ofMillis(value))",
                  imports = {"java.time.Duration"})
              protected final void before(int value) {
                after(Duration.ofMillis(value));
              }

              protected void after(Duration value) {}
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Child.java",
            """
            package com.google.test;

            public final class Child extends Parent {
              public void doTest() {
                before(42);
              }
            }
            """)
        .addOutputLines(
            "Child.java",
            """
            package com.google.test;

            import java.time.Duration;

            public final class Child extends Parent {
              public void doTest() {
                after(Duration.ofMillis(42));
              }
            }
            """)
        .doTest();
  }

  @Test
  public void constructorCalledBySubtype() {
    refactoringTestHelper
        .addInputLines(
            "Parent.java",
            """
            package com.google.test;

            import com.google.errorprone.annotations.InlineMe;
            import java.time.Duration;

            public class Parent {
              @Deprecated
              @InlineMe(
                  replacement = "this(Duration.ofMillis(value))",
                  imports = {"java.time.Duration"})
              protected Parent(int value) {
                this(Duration.ofMillis(value));
              }

              protected Parent(Duration value) {}
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Child.java",
            """
            package com.google.test;

            public final class Child extends Parent {
              public Child() {
                super(42);
              }
            }
            """)
        .addOutputLines(
            "Child.java",
            """
            package com.google.test;

            import java.time.Duration;

            public final class Child extends Parent {
              public Child() {
                super(Duration.ofMillis(42));
              }
            }
            """)
        .doTest();
  }

  @Test
  public void fluentMethodChain() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @Deprecated
              @InlineMe(replacement = "this.baz()")
              public Client foo() {
                return baz();
              }

              @Deprecated
              @InlineMe(replacement = "this.baz()")
              public Client bar() {
                return baz();
              }

              public Client baz() {
                return this;
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client().foo().bar();
              }
            }
            """)
        .addOutputLines(
            "out/Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client().baz().baz();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void inliningWithField() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            import com.google.errorprone.annotations.InlineMe;
            import java.time.Duration;

            public final class Client {
              @Deprecated
              @InlineMe(
                  replacement = "this.setTimeout(Duration.ZERO)",
                  imports = {"java.time.Duration"})
              public void clearTimeout() {
                setTimeout(Duration.ZERO);
              }

              public void setTimeout(Duration timeout) {}
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            public final class Caller {
              public void doTest() {
                new Client().clearTimeout();
              }
            }
            """)
        .addOutputLines(
            "out/Caller.java",
            """
            import java.time.Duration;

            public final class Caller {
              public void doTest() {
                new Client().setTimeout(Duration.ZERO);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void returnThis() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @Deprecated
              @InlineMe(replacement = "this")
              public Client noOp() {
                return this;
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
                client = client.noOp();
              }
            }
            """)
        .addOutputLines(
            "out/Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
                client = client;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void returnThis_preChained() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @Deprecated
              @InlineMe(replacement = "this")
              public Client noOp() {
                return this;
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client().noOp();
              }
            }
            """)
        .addOutputLines(
            "out/Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void returnThis_postChained() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @Deprecated
              @InlineMe(replacement = "this")
              public Client noOp() {
                return this;
              }

              public void bar() {}
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            public final class Caller {
              public void doTest() {
                new Client().noOp().bar();
              }
            }
            """)
        .addOutputLines(
            "out/Caller.java",
            """
            public final class Caller {
              public void doTest() {
                new Client().bar();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void returnThis_alone() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @Deprecated
              @InlineMe(replacement = "this")
              public Client noOp() {
                return this;
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
                client.noOp();
              }
            }
            """)
        .addOutputLines(
            "out/Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void inlineUnvalidatedInline() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            "package foo;",
            "import com.google.errorprone.annotations.InlineMe;",
            "import com.google.errorprone.annotations.InlineMeValidationDisabled;",
            "public final class Client {",
            "  @Deprecated",
            "  @InlineMeValidationDisabled(\"Migrating to factory method\")",
            "  @InlineMe(replacement = \"Client.create()\", imports = \"foo.Client\")",
            "  public Client() {}",
            "  ",
            // The Inliner wants to inline the body of this factory method to the factory method :)
            "  @SuppressWarnings(\"InlineMeInliner\")",
            "  public static Client create() { return new Client(); }",
            "}")
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            import foo.Client;

            public final class Caller {
              public void doTest() {
                Client client = new Client();
              }
            }
            """)
        .addOutputLines(
            "out/Caller.java",
            """
            import foo.Client;

            public final class Caller {
              public void doTest() {
                Client client = Client.create();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void inlineUnvalidatedInlineMessage() {
    CompilationTestHelper.newInstance(Inliner.class, getClass())
        .addSourceLines(
            "Client.java",
            "package foo;",
            "import com.google.errorprone.annotations.InlineMe;",
            "import com.google.errorprone.annotations.InlineMeValidationDisabled;",
            "public final class Client {",
            "  @Deprecated",
            "  @InlineMeValidationDisabled(\"Migrating to factory method\")",
            "  @InlineMe(replacement = \"Client.create()\", imports = \"foo.Client\")",
            "  public Client() {}",
            "  ",
            // The Inliner wants to inline the body of this factory method to the factory method :)
            "  @SuppressWarnings(\"InlineMeInliner\")",
            "  public static Client create() { return new Client(); }",
            "}")
        .addSourceLines(
            "Caller.java",
"""
import foo.Client;

public final class Caller {
  public void doTest() {
    // BUG: Diagnostic contains: NOTE: this is an unvalidated inlining! Reasoning: Migrating to
    // factory method
    Client client = new Client();
  }
}
""")
        .doTest();
  }

  @Test
  public void varargs() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @Deprecated
              @InlineMe(replacement = "this.after(inputs)")
              public void before(int... inputs) {
                after(inputs);
              }

              public void after(int... inputs) {}

              @Deprecated
              @InlineMe(replacement = "this.after(inputs)")
              public void extraBefore(int first, int... inputs) {
                after(inputs);
              }

              @Deprecated
              @InlineMe(replacement = "this.after(first)")
              public void ignoreVarargs(int first, int... inputs) {
                after(first);
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
                client.before(1);
                client.before();
                client.before(1, 2, 3);
                client.extraBefore(42, 1);
                client.extraBefore(42);
                client.extraBefore(42, 1, 2, 3);
                client.ignoreVarargs(42, 1);
                client.ignoreVarargs(42);
                client.ignoreVarargs(42, 1, 2, 3);
              }
            }
            """)
        .addOutputLines(
            "out/Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
                client.after(1);
                client.after();
                client.after(1, 2, 3);
                client.after(1);
                client.after();
                client.after(1, 2, 3);
                client.after(42);
                client.after(42);
                client.after(42);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void varargsWithPrecedingElements() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @Deprecated
              @InlineMe(replacement = "this.after(first, inputs)")
              public void before(int first, int... inputs) {
                after(first, inputs);
              }

              public void after(int first, int... inputs) {}
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
                client.before(1);
                client.before(1, 2, 3);
              }
            }
            """)
        .addOutputLines(
            "out/Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
                client.after(1);
                client.after(1, 2, 3);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void replaceWithJustParameter() {
    bugCheckerWithCheckFixCompiles()
        .allowBreakingChanges()
        .addInputLines(
            "Client.java",
            """
            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @Deprecated
              @InlineMe(replacement = "x")
              public final int identity(int x) {
                return x;
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
                int x = client.identity(42);
              }
            }
            """)
        .addOutputLines(
            "out/Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
                int x = 42;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void orderOfOperations() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @Deprecated
              @InlineMe(replacement = "x * y")
              public int multiply(int x, int y) {
                return x * y;
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
                int x = client.multiply(5, 10);
              }
            }
            """)
        .addOutputLines(
            "out/Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
                int x = 5 * 10;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void orderOfOperationsWithParamAddition() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @Deprecated
              @InlineMe(replacement = "x * y")
              public int multiply(int x, int y) {
                return x * y;
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
                int x = client.multiply(5 + 3, 10);
              }
            }
            """)
        .addOutputLines(
            "out/Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
                int x = (5 + 3) * 10;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void orderOfOperationsWhenInliningAddition() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @Deprecated
              @InlineMe(replacement = "x + y")
              public int add(int x, int y) {
                return x + y;
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
                int x = client.add(1, 2) * 3;
                int y = client.add(1, 2) + 3;
              }
            }
            """)
        .addOutputLines(
            "out/Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
                int x = (1 + 2) * 3;
                int y = 1 + 2 + 3;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void orderOfOperationsWhenInliningCasts() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @Deprecated
              @InlineMe(replacement = "(int) x")
              public int cast(long x) {
                return (int) x;
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
                int x = client.cast(1) * 10;
              }
            }
            """)
        .addOutputLines(
            "out/Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
                int x = (int) 1 * 10;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void orderOfOperationsWithTrailingOperand() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @Deprecated
              @InlineMe(replacement = "x * y")
              public int multiply(int x, int y) {
                return x * y;
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
                int x = client.multiply(5 + 3, 10) * 5;
              }
            }
            """)
        .addOutputLines(
            "out/Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
                int x = (5 + 3) * 10 * 5;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void booleanParameterWithInlineComment() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @InlineMe(replacement = "this.after(/* isAdmin = */ isAdmin)")
              @Deprecated
              public void before(boolean isAdmin) {
                after(/* isAdmin= */ isAdmin);
              }

              public void after(boolean isAdmin) {}
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
                client.before(false);
              }
            }
            """)
        .addOutputLines(
            "out/Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
                client.after(/* isAdmin= */ false);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void trailingSemicolon() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @InlineMe(replacement = "this.after(/* foo= */ isAdmin)")
              @Deprecated
              public boolean before(boolean isAdmin) {
                return after(/* foo= */ isAdmin);
              }

              public boolean after(boolean isAdmin) {
                return isAdmin;
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
                boolean x = (client.before(false) || true);
              }
            }
            """)
        .addOutputLines(
            "out/Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
                boolean x = (client.after(/* foo= */ false) || true);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void customInlineMe() {
    refactoringTestHelper
        .addInputLines(
            "InlineMe.java",
            """
            package bespoke;

            public @interface InlineMe {
              String replacement();

              String[] imports() default {};

              String[] staticImports() default {};
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Client.java",
            """
            import bespoke.InlineMe;

            public final class Client {
              @Deprecated
              @InlineMe(replacement = "this.foo2(value)")
              public void foo1(String value) {
                foo2(value);
              }

              public void foo2(String value) {}
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
                client.foo1("frobber!");
                client.foo1("don't change this!");
              }
            }
            """)
        .addOutputLines(
            "out/Caller.java",
            """
            public final class Caller {
              public void doTest() {
                Client client = new Client();
                client.foo2("frobber!");
                client.foo2("don't change this!");
              }
            }
            """)
        .doTest();
  }

  // b/268215956
  @Test
  public void varArgs() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            package com.google.foo;

            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @InlineMe(
                  replacement = "Client.execute2(format, args)",
                  imports = {"com.google.foo.Client"})
              public static void execute1(String format, Object... args) {
                execute2(format, args);
              }

              public static void execute2(String format, Object... args) {
                // do nothing
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            import com.google.foo.Client;

            public final class Caller {
              public void doTest() {
                Client.execute1("hi %s");
              }
            }
            """)
        .addOutputLines(
            "Caller.java",
            """
            import com.google.foo.Client;

            public final class Caller {
              public void doTest() {
                Client.execute2("hi %s");
              }
            }
            """)
        .doTest();
  }

  // b/308614050
  @Test
  public void paramCast() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            package com.google.foo;

            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @InlineMe(
                  replacement = "Client.after(value.doubleValue())",
                  imports = {"com.google.foo.Client"})
              public static void before(Long value) {
                after(value.doubleValue());
              }

              public static void after(double value) {
                // do nothing
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            import com.google.foo.Client;

            public final class Caller {
              public void doTest() {
                Object value = 42L;
                Client.before((Long) value);
              }
            }
            """)
        .addOutputLines(
            "Caller.java",
            "import com.google.foo.Client;",
            "public final class Caller {",
            "  public void doTest() {",
            "    Object value = 42L;",
            "    Client.after(((Long) value).doubleValue());",
            "  }",
            "}")
        .allowBreakingChanges()
        .doTest();
  }

  // b/308614050
  @Test
  public void replacementWhichRequiresParens() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            package com.google.foo;

            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @InlineMe(replacement = "x * 2")
              public static int timesTwo(int x) {
                return x * 2;
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            import com.google.foo.Client;

            public final class Caller {
              public void doTest() {
                long four = Client.timesTwo(1 + 1);
              }
            }
            """)
        .addOutputLines(
            "Caller.java",
            """
            import com.google.foo.Client;

            public final class Caller {
              public void doTest() {
                long four = (1 + 1) * 2;
              }
            }
            """)
        .doTest();
  }

  // b/365094947
  @Test
  public void inlinerSubstitutionsNotHappening() {
    // Use Inliner without Validator to simulate a compiled dependency whose parameter names were
    // stripped to arg0, arg1, ... (Validator itself rejects arg[0-9]+ parameter names on source).
    BugCheckerRefactoringTestHelper.newInstance(Inliner.class, getClass())
        .addInputLines(
            "Client.java",
            """
            package com.google.foo;

            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @Deprecated
              @InlineMe(replacement = "Client.bar(x)", imports = "com.google.foo.Client")
              public static void foo(String arg0) {
                bar(arg0);
              }

              public static void bar(String x) {}
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            import com.google.foo.Client;

            public final class Caller {
              public void doTest(String text) {
                Client.foo(text);
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  // b/375421323
  @Test
  public void inlinerReplacesParameterValueInPackageName() {
    refactoringTestHelper
        .addInputLines(
            "Bar.java",
            """
            package foo;

            public class Bar {
              public static void baz(String s) {}
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Client.java",
            """
            import com.google.errorprone.annotations.InlineMe;
            import foo.Bar;

            public class Client {
              @InlineMe(replacement = "Bar.baz(foo)", imports = "foo.Bar")
              public static void inlinedMethod(String foo) {
                Bar.baz(foo);
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            class Caller {
              class Bar {}

              void doTest() {
                Client.inlinedMethod("abc");
              }
            }
            """)
        .addOutputLines(
            "out/Caller.java",
            """
            class Caller {
              class Bar {}

              void doTest() {
                foo.Bar.baz("abc");
              }
            }
            """)
        .doTest();
  }

  @Test
  public void methodReference() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            package p;

            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @Deprecated
              @InlineMe(replacement = "this.instanceAfter()")
              public void instanceBefore() {
                instanceAfter();
              }

              public void instanceAfter() {}
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            import java.util.function.Consumer;
            import p.Client;

            public final class Caller {
              public void doTest() {
                Client client = new Client();
                Consumer<Client> c;
                Runnable r;
                r = client::instanceBefore;
                c = Client::instanceBefore;
              }
            }
            """)
        .addOutputLines(
            "out/Caller.java",
            """
            import java.util.function.Consumer;
            import p.Client;

            public final class Caller {
              public void doTest() {
                Client client = new Client();
                Consumer<Client> c;
                Runnable r;
                r = client::instanceAfter;
                c = Client::instanceAfter;
              }
            }
            """)
        .doTest();
  }

  // b/399499673
  @Test
  public void variableNamesInSubstitutionCollidesWithParameterName() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            package com.google.foo;

            import com.google.common.collect.ImmutableList;
            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @InlineMe(
                  replacement = "new Client(a, b)",
                  imports = {"com.google.foo.Client"})
              @Deprecated
              public static Client create(String a, ImmutableList<String> b) {
                return new Client(a, b);
              }

              public Client(String a, ImmutableList<String> b) {}
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Caller.java",
            """
            package com.google.foo;

            import com.google.common.collect.ImmutableList;

            public final class Caller {
              public void doTest() {
                ImmutableList<String> b = ImmutableList.of("foo", "bar");
                Client client = Client.create(b.get(0), b.size() == 1 ? ImmutableList.of() : b);
              }
            }
            """)
        .addOutputLines(
            "Caller.java",
            """
            package com.google.foo;

            import com.google.common.collect.ImmutableList;

            public final class Caller {
              public void doTest() {
                ImmutableList<String> b = ImmutableList.of("foo", "bar");
                Client client = new Client(b.get(0), b.size() == 1 ? ImmutableList.of() : b);
              }
            }
            """)
        .doTest();
  }

  private BugCheckerRefactoringTestHelper bugCheckerWithPrefixFlag(String prefix) {
    return BugCheckerRefactoringTestHelper.newInstance(Inliner.class, getClass())
        .setArgs("-XepOpt:" + PREFIX_FLAG + "=" + prefix);
  }

  private BugCheckerRefactoringTestHelper bugCheckerWithCheckFixCompiles() {
    return BugCheckerRefactoringTestHelper.newInstance(Inliner.class, getClass())
        .setArgs("-XepOpt:InlineMe:CheckFixCompiles=true");
  }

  // b/308614050
  @Test
  public void binaryTree_immediatelyInvoked_requiresParens() {
    refactoringTestHelper
        .addInputLines(
            "Strings.java",
            """
            import com.google.errorprone.annotations.InlineMe;

            public final class Strings {
              @InlineMe(replacement = "string.repeat(count)")
              public static String repeat(String string, int count) {
                return string.repeat(count);
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Test.java",
            """
            class Test {
              void test() {
                String s = Strings.repeat("a" + "b", 10);
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              void test() {
                String s = ("a" + "b").repeat(10);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void variousInlinings_doesNotAddParensWithinMethodCall() {
    refactoringTestHelper
        .addInputLines(
            "Strings.java",
            """
            import com.google.errorprone.annotations.InlineMe;

            public final class Strings {
              @InlineMe(replacement = "String.format(\\"%s%s%s\\", x, y, z)")
              public static String f(String x, String y, String z) {
                return String.format("%s%s%s", x, y, z);
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Test.java",
            """
            class Test {
              void test() {
                String s = Strings.f("a" + "b", "c" + "d", "e" + "f");
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              void test() {
                String s = String.format("%s%s%s", "a" + "b", "c" + "d", "e" + "f");
              }
            }
            """)
        .doTest();
  }

  // b/400398218
  @Test
  public void inlinedCodeRequiresParens() {
    refactoringTestHelper
        .addInputLines(
            "I.java",
            """
            import com.google.errorprone.annotations.InlineMe;

            public final class I {
              @InlineMe(replacement = "foo + \\"b\\"")
              public static String ab(String foo) {
                return foo + "b";
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Test.java",
            """
            class Test {
              void test(String x) {
                String abn = I.ab(x).repeat(10);
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              void test(String x) {
                String abn = (x + "b").repeat(10);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void genericBuilderInferredFromRemovedClassParamOnChainedReceiver() {
    refactoringTestHelper
        .allowBreakingChanges()
        .addInputLines(
            "Client.java",
            """
            import com.google.errorprone.annotations.InlineMe;
            import java.util.List;

            public final class Client {
              public static final class Builder<T> {
                public Builder<T> setItems(List<T> items) {
                  return this;
                }

                public Client build() {
                  return new Client();
                }
              }

              @Deprecated
              @InlineMe(replacement = "Client.newBuilder()", imports = "Client")
              public static <T> Builder<T> newBuilder(Class<T> clazz) {
                return newBuilder();
              }

              public static <T> Builder<T> newBuilder() {
                return new Builder<>();
              }

              void test(List<String> items) {
                // TODO(b/583897336): Preserve inferred type argument <String> on Client.newBuilder()
                // when inlining drops Class<T> parameter on a chained receiver.
                Client c = Client.newBuilder(String.class).setItems(items).build();
              }
            }
            """)
        .addOutputLines(
            "Client.java",
            """
            import com.google.errorprone.annotations.InlineMe;
            import java.util.List;

            public final class Client {
              public static final class Builder<T> {
                public Builder<T> setItems(List<T> items) {
                  return this;
                }

                public Client build() {
                  return new Client();
                }
              }

              @Deprecated
              @InlineMe(replacement = "Client.newBuilder()", imports = "Client")
              public static <T> Builder<T> newBuilder(Class<T> clazz) {
                return newBuilder();
              }

              public static <T> Builder<T> newBuilder() {
                return new Builder<>();
              }

              void test(List<String> items) {
                // TODO(b/583897336): Preserve inferred type argument <String> on Client.newBuilder()
                // when inlining drops Class<T> parameter on a chained receiver.
                Client c = Client.newBuilder().setItems(items).build();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void droppedArgumentThrowingCheckedExceptionInTryBlock() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            import com.google.errorprone.annotations.InlineMe;
            import java.io.IOException;

            public final class Client {
              @Deprecated
              @InlineMe(replacement = "this.call()")
              public void call(String unused) {
                call();
              }

              public void call() {}

              static String readValue() throws IOException {
                throw new IOException();
              }

              void test() {
                try {
                  call(readValue());
                } catch (IOException e) {
                  throw new RuntimeException(e);
                }
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void droppedArgument_sideEffectsVsSideEffectFree() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @Deprecated
              @InlineMe(replacement = "this.call()")
              public void call(Object unused) {
                call();
              }

              public void call() {}

              static String compute() {
                return "x";
              }

              void test(String local, int count) {
                call("literal");
                call(local);
                call(compute());
                call(new Object());
                call(count++);
                call(count += 1);
                call(count = 1);
                call((count = 1) + 2);
              }
            }
            """)
        .addOutputLines(
            "Client.java",
            """
            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @Deprecated
              @InlineMe(replacement = "this.call()")
              public void call(Object unused) {
                call();
              }

              public void call() {}

              static String compute() {
                return "x";
              }

              void test(String local, int count) {
                call();
                call();
                call(compute());
                call(new Object());
                call(count++);
                call(count += 1);
                call(count = 1);
                call((count = 1) + 2);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void droppedArgument_returnThis() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            import com.google.errorprone.annotations.InlineMe;
            import java.io.IOException;

            public final class Client {
              Client field;

              @Deprecated
              @InlineMe(replacement = "this")
              public Client setPolicy(String unused) {
                return this;
              }

              public void build() {}

              static String readPolicy() throws IOException {
                throw new IOException();
              }

              static Client getClient() {
                return new Client();
              }

              void test(Client client, Client[] clients, int i, String policy, IOException ex) {
                Client assigned;
                client.setPolicy("literal").build();
                client.setPolicy(policy = "a");
                (assigned = client).setPolicy("literal");
                clients[i++].setPolicy("literal");
                getClient().field.setPolicy("literal");
                (getClient()).setPolicy("literal");
                getClient().setPolicy("literal");
                new Client().setPolicy("literal");
                try {
                  client.setPolicy(readPolicy());
                  client.setPolicy(readPolicy()).build();
                  (switch (i) {
                        case 1 -> client;
                        default -> throw ex;
                      })
                      .setPolicy("literal");
                } catch (IOException e) {
                  throw new RuntimeException(e);
                }
                client.setPolicy("literal");
              }
            }
            """)
        .addOutputLines(
            "Client.java",
            """
            import com.google.errorprone.annotations.InlineMe;
            import java.io.IOException;

            public final class Client {
              Client field;

              @Deprecated
              @InlineMe(replacement = "this")
              public Client setPolicy(String unused) {
                return this;
              }

              public void build() {}

              static String readPolicy() throws IOException {
                throw new IOException();
              }

              static Client getClient() {
                return new Client();
              }

              void test(Client client, Client[] clients, int i, String policy, IOException ex) {
                Client assigned;
                client.build();
                client.setPolicy(policy = "a");
                (assigned = client).setPolicy("literal");
                clients[i++].setPolicy("literal");
                getClient().field.setPolicy("literal");
                (getClient()).setPolicy("literal");
                getClient();
                new Client();
                try {
                  client.setPolicy(readPolicy());
                  client.setPolicy(readPolicy()).build();
                  (switch (i) {
                        case 1 -> client;
                        default -> throw ex;
                      })
                      .setPolicy("literal");
                } catch (IOException e) {
                  throw new RuntimeException(e);
                }
              }
            }
            """)
        .doTest();
  }

  @Test
  public void droppedArgument_switchExpression() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            import com.google.errorprone.annotations.InlineMe;
            import java.io.Closeable;
            import java.io.IOException;

            public final class Client {
              @Deprecated
              @InlineMe(replacement = "this.call()")
              public void call(String unused) {
                call();
              }

              public void call() {}

              void testThrow(int x, IOException ex) {
                try {
                  call(
                      switch (x) {
                        case 1 -> "a";
                        default -> throw ex;
                      });
                } catch (IOException e) {
                  throw new RuntimeException(e);
                }
              }

              void testTryWithResources(int x, Closeable resource) {
                try {
                  call(
                      switch (x) {
                        case 1 -> {
                          try (resource) {
                            yield "a";
                          }
                        }
                        default -> "b";
                      });
                } catch (IOException e) {
                  throw new RuntimeException(e);
                }
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void droppedArgument_constructor() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @Deprecated
              @InlineMe(replacement = "this()")
              public Client(String unused) {
                this();
              }

              public Client() {}

              static String compute() {
                return "x";
              }

              void test() {
                Client c1 = new Client("literal");
                Client c2 = new Client(compute());
              }
            }
            """)
        .addOutputLines(
            "Client.java",
            """
            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @Deprecated
              @InlineMe(replacement = "this()")
              public Client(String unused) {
                this();
              }

              public Client() {}

              static String compute() {
                return "x";
              }

              void test() {
                Client c1 = new Client();
                Client c2 = new Client(compute());
              }
            }
            """)
        .doTest();
  }

  @Test
  public void droppedVarargsArgumentWithSideEffect() {
    refactoringTestHelper
        .addInputLines(
            "Client.java",
            """
            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @Deprecated
              @InlineMe(replacement = "this.after(first)")
              public void ignoreVarargs(int first, int... inputs) {
                after(first);
              }

              public void after(int first) {}

              static int compute() {
                return 1;
              }

              void test(Client client) {
                client.ignoreVarargs(42);
                client.ignoreVarargs(42, 1, 2);
                client.ignoreVarargs(42, compute());
                client.ignoreVarargs(42, 1, compute());
              }
            }
            """)
        .addOutputLines(
            "Client.java",
            """
            import com.google.errorprone.annotations.InlineMe;

            public final class Client {
              @Deprecated
              @InlineMe(replacement = "this.after(first)")
              public void ignoreVarargs(int first, int... inputs) {
                after(first);
              }

              public void after(int first) {}

              static int compute() {
                return 1;
              }

              void test(Client client) {
                client.after(42);
                client.after(42);
                client.ignoreVarargs(42, compute());
                client.ignoreVarargs(42, 1, compute());
              }
            }
            """)
        .doTest();
  }

  // TODO(b/584202599): Inlining a poly-expression argument into receiver position drops
  // the target type, producing uncompilable Stream<Object>.
  @Test
  public void receiverInferenceLostForPolyExpressionArgument() {
    refactoringTestHelper
        .allowBreakingChanges()
        .addInputLines(
            "Client.java",
            """
            import com.google.errorprone.annotations.InlineMe;
            import java.util.Optional;
            import java.util.stream.Stream;

            public final class Client {
              @Deprecated
              @InlineMe(replacement = "optional.stream()")
              public static <T> Stream<T> stream(Optional<T> optional) {
                return optional.stream();
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Test.java",
            """
            import java.util.Optional;
            import java.util.stream.Stream;

            class Test {
              Stream<String> empty() {
                return Client.stream(Optional.empty());
              }

              Stream<String> ternary(boolean cond) {
                return Client.stream(cond ? Optional.of("a") : Optional.empty());
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.util.Optional;
            import java.util.stream.Stream;

            class Test {
              Stream<String> empty() {
                return Optional.empty().stream();
              }

              Stream<String> ternary(boolean cond) {
                return (cond ? Optional.of("a") : Optional.empty()).stream();
              }
            }
            """)
        .doTest();
  }
}

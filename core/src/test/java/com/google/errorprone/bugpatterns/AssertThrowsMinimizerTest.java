/*
 * Copyright 2018 The Error Prone Authors.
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

/// [AssertThrowsMultipleStatements]Test
@RunWith(JUnit4.class)
public class AssertThrowsMinimizerTest {

  private final BugCheckerRefactoringTestHelper compilationHelper =
      BugCheckerRefactoringTestHelper.newInstance(AssertThrowsMinimizer.class, getClass())
          .addInputLines(
              "Foo.java",
              """
              import java.util.function.Supplier;

              interface Foo {
                static Builder builder() {
                  return null;
                }

                interface Builder {
                  Builder setBar(Bar bar);

                  Builder setBar(Supplier<Bar> bar);

                  Foo build();
                }
              }
              """)
          .expectUnchanged()
          .addInputLines(
              "Bar.java",
              """
              class Bar {}
              """)
          .expectUnchanged()
          .addInputLines(
              "Helper.java",
              """
              class Helper {
                void consume(int i) {}

                static int onlyUnchecked() {
                  return 0;
                }

                static int checked() throws java.io.IOException {
                  return 1;
                }

                static int otherChecked() throws java.sql.SQLException {
                  return 2;
                }

                static int bothChecked() throws java.io.IOException, java.sql.SQLException {
                  return 3;
                }
              }
              """)
          .expectUnchanged();

  @Test
  public void refactor() {
    compilationHelper
        .addInputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            class Test {
              void f() {
                assertThrows(
                    IllegalStateException.class,
                    () -> {
                      Foo.builder().setBar(new Bar());
                    });
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            class Test {
              void f() {
                Foo.Builder builder = Foo.builder();
                Bar bar = new Bar();
                assertThrows(IllegalStateException.class, () -> builder.setBar(bar));
              }
            }
            """)
        .doTest();
  }

  @Test
  public void variable() {
    compilationHelper
        .addInputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            class Test {
              void f() {
                IllegalStateException ise =
                    assertThrows(
                        IllegalStateException.class,
                        () -> {
                          Foo.builder().setBar(new Bar());
                        });
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            class Test {
              void f() {
                Foo.Builder builder = Foo.builder();
                Bar bar = new Bar();
                IllegalStateException ise =
                    assertThrows(IllegalStateException.class, () -> builder.setBar(bar));
              }
            }
            """)
        .doTest();
  }

  @Test
  public void negative() {
    compilationHelper
        .addInputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            import com.google.common.collect.ImmutableList;

            class Test {
              void f() {
                ImmutableList.Builder<Integer> builder =
                    ImmutableList.<Integer>builder().add(1).add(Integer.valueOf(2));
                assertThrows(IllegalStateException.class, () -> builder.add(2));
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void negativeNull() {
    compilationHelper
        .addInputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            import java.util.ArrayList;
            import java.util.List;

            class Test {
              void f() {
                List<Integer> list = new ArrayList<>();
                assertThrows(IllegalStateException.class, () -> list.add(null));
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void negativeField() {
    compilationHelper
        .addInputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            import java.util.ArrayList;
            import java.util.List;

            class Test {
              List<Integer> list = new ArrayList<>();

              void f() {
                assertThrows(IllegalStateException.class, () -> list.add(42));
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void negativeFieldQualifiedWithThis() {
    compilationHelper
        .addInputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            import java.util.ArrayList;
            import java.util.List;

            class Test {
              List<Integer> list = new ArrayList<>();

              void f() {
                assertThrows(IllegalStateException.class, () -> this.list.add(42));
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void twoAssertions() {
    compilationHelper
        .addInputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            class Test {
              void f() {
                Bar bar = new Bar();
                assertThrows(IllegalStateException.class, () -> Foo.builder().setBar(bar));
                assertThrows(IllegalStateException.class, () -> Foo.builder().setBar(bar));
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            class Test {
              void f() {
                Bar bar = new Bar();
                Foo.Builder builder = Foo.builder();
                assertThrows(IllegalStateException.class, () -> builder.setBar(bar));
                Foo.Builder builder2 = Foo.builder();
                assertThrows(IllegalStateException.class, () -> builder2.setBar(bar));
              }
            }
            """)
        .doTest();
  }

  @Test
  public void rpcClientContextCreate_isNotHoisted() {
    compilationHelper
        .addInputLines(
            "RpcClientContext.java",
            """
            package com.google.net.rpc3.client;

            public class RpcClientContext {
              public static RpcClientContext create() {
                return null;
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            import com.google.net.rpc3.client.RpcClientContext;

            class Test {
              void consume(RpcClientContext r) {}

              void m() {
                assertThrows(IllegalArgumentException.class, () -> consume(RpcClientContext.create()));
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void checkedException_argOnlyThrowsUnchecked_noHoist() {
    compilationHelper
        .addInputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            import java.io.IOException;

            class Test {
              void f(Helper helper) {
                assertThrows(IOException.class, () -> helper.consume(Helper.onlyUnchecked()));
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void binaryExpression_b498209711() {
    compilationHelper
        .addInputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            class Test {
              void f(Helper helper, int width) {
                assertThrows(IllegalStateException.class, () -> helper.consume(width + 1));
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void stringConcatenation() {
    compilationHelper
        .addInputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            import java.util.concurrent.TimeUnit;

            class Test {
              void f(String str) {
                assertThrows(IllegalArgumentException.class, () -> TimeUnit.valueOf("fail" + str));
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void complexExpression_isHoisted() {
    compilationHelper
        .addInputLines(
            "Test.java",
"""
import static org.junit.Assert.assertThrows;

class Test {
  void f(Helper helper, int width) {
    assertThrows(IllegalStateException.class, () -> helper.consume(width + Helper.onlyUnchecked()));
  }
}
""")
        .addOutputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            class Test {
              void f(Helper helper, int width) {
                int i = width + Helper.onlyUnchecked();
                assertThrows(IllegalStateException.class, () -> helper.consume(i));
              }
            }
            """)
        .doTest();
  }

  @Test
  public void uncheckedException_argOnlyThrowsUnchecked_hoist() {
    compilationHelper
        .addInputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            class Test {
              void f(Helper helper) {
                assertThrows(RuntimeException.class, () -> helper.consume(Helper.onlyUnchecked()));
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            class Test {
              void f(Helper helper) {
                int i = Helper.onlyUnchecked();
                assertThrows(RuntimeException.class, () -> helper.consume(i));
              }
            }
            """)
        .doTest();
  }

  @Test
  public void checkedException_argThrowsChecked_hoist() {
    compilationHelper
        .addInputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            import java.io.IOException;

            class Test {
              void f(Helper helper) throws Exception {
                assertThrows(IOException.class, () -> helper.consume(Helper.checked()));
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            import java.io.IOException;

            class Test {
              void f(Helper helper) throws Exception {
                int i = Helper.checked();
                assertThrows(IOException.class, () -> helper.consume(i));
              }
            }
            """)
        .doTest();
  }

  @Test
  public void checkedException_argThrowsDifferentChecked_noHoist() {
    compilationHelper
        .addInputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            import java.io.IOException;

            class Test {
              void f(Helper helper) throws Exception {
                assertThrows(IOException.class, () -> helper.consume(Helper.otherChecked()));
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void checkedException_argThrowsMultipleChecked_hoist() {
    compilationHelper
        .addInputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            import java.io.IOException;

            class Test {
              void f(Helper helper) throws Exception {
                assertThrows(IOException.class, () -> helper.consume(Helper.bothChecked()));
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            import java.io.IOException;

            class Test {
              void f(Helper helper) throws Exception {
                int i = Helper.bothChecked();
                assertThrows(IOException.class, () -> helper.consume(i));
              }
            }
            """)
        .doTest();
  }

  @Test
  public void throwsException() {
    compilationHelper
        .addInputLines(
            "Hoistable.java",
            """
            public class Hoistable {
              public static Hoistable create(Object t) throws Exception {
                return new Hoistable();
              }

              public static Object getThing() throws Exception {
                throw new Exception();
              }

              public static Object getThingUnchecked() {
                throw new RuntimeException();
              }

              public static Object getOtherThing() throws Throwable {
                throw new Throwable();
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            class Test {
              void f() {
                assertThrows(Exception.class, () -> Hoistable.create(Hoistable.getThing()));
              }

              void g() {
                assertThrows(Throwable.class, () -> Hoistable.create(Hoistable.getOtherThing()));
              }

              void h() throws Throwable {
                assertThrows(Throwable.class, () -> Hoistable.create(Hoistable.getOtherThing()));
              }

              void i() throws IllegalStateException {
                assertThrows(Throwable.class, () -> Hoistable.create(Hoistable.getOtherThing()));
              }

              void j() {
                assertThrows(Exception.class, () -> Hoistable.create(Hoistable.getThingUnchecked()));
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            class Test {
              void f() throws Exception {
                Object t = Hoistable.getThing();
                assertThrows(Exception.class, () -> Hoistable.create(t));
              }

              void g() throws Throwable {
                Object t = Hoistable.getOtherThing();
                assertThrows(Throwable.class, () -> Hoistable.create(t));
              }

              void h() throws Throwable {
                Object t = Hoistable.getOtherThing();
                assertThrows(Throwable.class, () -> Hoistable.create(t));
              }

              void i() throws IllegalStateException, Throwable {
                Object t = Hoistable.getOtherThing();
                assertThrows(Throwable.class, () -> Hoistable.create(t));
              }

              void j() {
                Object t = Hoistable.getThingUnchecked();
                assertThrows(Exception.class, () -> Hoistable.create(t));
              }
            }
            """)
        .doTest();
  }

  @Test
  public void stringWrapper() {
    compilationHelper
        .addInputLines(
            "AbstractType.java",
            """
            package com.google.android.gms.tagmanager.internal.type;

            public abstract class AbstractType {}
            """)
        .expectUnchanged()
        .addInputLines(
            "StringWrapper.java",
            """
            package com.google.android.gms.tagmanager.internal.type;

            public class StringWrapper extends AbstractType {
              public StringWrapper(String value) {}
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            import com.google.android.gms.tagmanager.internal.type.StringWrapper;

            abstract class Test {
              void f() {
                assertThrows(IllegalStateException.class, () -> doSomething(new StringWrapper("hello")));
                assertThrows(IllegalStateException.class, () -> doSomething(new StringWrapper(getString())));
              }

              abstract void doSomething(StringWrapper stringWrapper);

              abstract String getString();
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            import com.google.android.gms.tagmanager.internal.type.StringWrapper;

            abstract class Test {
              void f() {
                assertThrows(IllegalStateException.class, () -> doSomething(new StringWrapper("hello")));
                StringWrapper stringWrapper = new StringWrapper(getString());
                assertThrows(IllegalStateException.class, () -> doSomething(stringWrapper));
              }

              abstract void doSomething(StringWrapper stringWrapper);

              abstract String getString();
            }
            """)
        .doTest();
  }

  @Test
  public void constValue() {
    compilationHelper
        .addInputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            import java.util.ArrayList;
            import java.util.List;

            class Test {

              private static final String CONST = "hello";

              void f() {
                List<String> list = new ArrayList<>();
                assertThrows(IllegalStateException.class, () -> list.add(CONST));
                assertThrows(IllegalStateException.class, () -> list.add(CONST + "world"));
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void lambda() {
    compilationHelper
        .addInputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            import java.util.ArrayList;
            import java.util.List;
            import java.util.function.Supplier;

            class Test {
              void f() {
                List<Supplier<String>> list = new ArrayList<>();
                assertThrows(IllegalStateException.class, () -> list.add(() -> "hello"));
                assertThrows(IllegalStateException.class, () -> list.add(Test::m));
              }

              static String m() {
                return "hello";
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void methodReference() {
    compilationHelper
        .addInputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            class Test {
              void f() {
                Foo.Builder builder = Foo.builder();
                assertThrows(IllegalStateException.class, () -> builder.setBar(new Test()::m));
              }

              Bar m() {
                return null;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            import java.util.function.Supplier;

            class Test {
              void f() {
                Foo.Builder builder = Foo.builder();
                Supplier<Bar> bar = new Test()::m;
                assertThrows(IllegalStateException.class, () -> builder.setBar(bar));
              }

              Bar m() {
                return null;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void memberReference() {
    compilationHelper
        .addInputLines(
            "RpcClientContext.java",
            """
            package com.google.net.rpc3.client;

            public class RpcClientContext {
              public static RpcClientContext create() {
                return null;
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            import com.google.net.rpc3.client.RpcClientContext;
            import java.util.function.Supplier;

            class Test {
              void consume(Supplier<RpcClientContext> r) {}

              void m() {
                assertThrows(IllegalArgumentException.class, () -> consume(RpcClientContext::create));
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void staticMethodCall_receiverIsNotHoisted() {
    compilationHelper
        .addInputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            class Test {
              void f() {
                assertThrows(RuntimeException.class, () -> Helper.onlyUnchecked());
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void newArray() {
    compilationHelper
        .addInputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            abstract class Test {
              void f() {
                assertThrows(IllegalStateException.class, () -> doSomething(new String[] {"hello"}));
                assertThrows(IllegalStateException.class, () -> doSomething(new String[] {getString()}));
                assertThrows(IllegalStateException.class, () -> doSomething(new String[getDimension()]));
              }

              abstract void doSomething(String[] array);

              abstract String getString();

              abstract int getDimension();
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            abstract class Test {
              void f() {
                assertThrows(IllegalStateException.class, () -> doSomething(new String[] {"hello"}));
                String[] array = new String[] {getString()};
                assertThrows(IllegalStateException.class, () -> doSomething(array));
                String[] array2 = new String[getDimension()];
                assertThrows(IllegalStateException.class, () -> doSomething(array2));
              }

              abstract void doSomething(String[] array);

              abstract String getString();

              abstract int getDimension();
            }
            """)
        .doTest();
  }

  @Test
  public void anonymousClass() {
    compilationHelper
        .addInputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            import java.util.function.Supplier;

            class Test {
              void f() {
                Foo.Builder builder = Foo.builder();
                assertThrows(
                    IllegalStateException.class,
                    () ->
                        builder.setBar(
                            new Supplier<Bar>() {
                              @Override
                              public Bar get() {
                                return null;
                              }
                            }));
                assertThrows(
                    IllegalStateException.class,
                    () ->
                        builder.setBar(
                            new Supplier<Bar>() {
                              static {
                                if (true) {
                                  throw new IllegalStateException();
                                }
                              }

                              @Override
                              public Bar get() {
                                return null;
                              }
                            }));
                assertThrows(
                    IllegalStateException.class,
                    () ->
                        builder.setBar(
                            new BarSupplier(new Test()) {
                              @Override
                              public Bar get() {
                                return null;
                              }
                            }));
                assertThrows(
                    IllegalStateException.class,
                    () ->
                        builder.setBar(
                            new Test().new InstanceBarSupplier() {
                              @Override
                              public Bar get() {
                                return null;
                              }
                            }));
              }

              abstract static class BarSupplier implements Supplier<Bar> {
                BarSupplier(Test test) {}
              }

              abstract class InstanceBarSupplier extends BarSupplier {
                InstanceBarSupplier() {
                  super(Test.this);
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            import java.util.function.Supplier;

            class Test {
              void f() {
                Foo.Builder builder = Foo.builder();
                assertThrows(
                    IllegalStateException.class,
                    () ->
                        builder.setBar(
                            new Supplier<Bar>() {
                              @Override
                              public Bar get() {
                                return null;
                              }
                            }));
                Supplier<Bar> bar =
                    new Supplier<Bar>() {
                      static {
                        if (true) {
                          throw new IllegalStateException();
                        }
                      }

                      @Override
                      public Bar get() {
                        return null;
                      }
                    };
                assertThrows(IllegalStateException.class, () -> builder.setBar(bar));
                BarSupplier bar2 =
                    new BarSupplier(new Test()) {
                      @Override
                      public Bar get() {
                        return null;
                      }
                    };
                assertThrows(IllegalStateException.class, () -> builder.setBar(bar2));
                InstanceBarSupplier bar3 =
                    new Test().new InstanceBarSupplier() {
                      @Override
                      public Bar get() {
                        return null;
                      }
                    };
                assertThrows(IllegalStateException.class, () -> builder.setBar(bar3));
              }

              abstract static class BarSupplier implements Supplier<Bar> {
                BarSupplier(Test test) {}
              }

              abstract class InstanceBarSupplier extends BarSupplier {
                InstanceBarSupplier() {
                  super(Test.this);
                }
              }
            }
            """)
        .doTest();
  }

  @Test
  public void optional() {
    compilationHelper
        .addInputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            import java.util.Optional;

            abstract class Test {
              void f() {
                // This one should probably have been extracted, since it incorrectly passes!
                assertThrows(NullPointerException.class, () -> doSomething(Optional.of(null)));
                assertThrows(NullPointerException.class, () -> doSomething(Optional.of("hi")));
                assertThrows(NullPointerException.class, () -> doSomething(Optional.of(getString())));
              }

              abstract void doSomething(Optional<String> string);

              abstract String getString();
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            import java.util.Optional;

            abstract class Test {
              void f() {
                // This one should probably have been extracted, since it incorrectly passes!
                assertThrows(NullPointerException.class, () -> doSomething(Optional.of(null)));
                assertThrows(NullPointerException.class, () -> doSomething(Optional.of("hi")));
                Optional<String> string = Optional.of(getString());
                assertThrows(NullPointerException.class, () -> doSomething(string));
              }

              abstract void doSomething(Optional<String> string);

              abstract String getString();
            }
            """)
        .doTest();
  }

  @Test
  public void varArgs() {
    compilationHelper
        .addInputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            abstract class Test {
              void f() {
                assertThrows(IllegalStateException.class, () -> doSomething(getString(), getString()));
              }

              abstract String getString();

              abstract void doSomething(String... strings);
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            abstract class Test {
              void f() {
                String strings = getString();
                String strings2 = getString();
                assertThrows(IllegalStateException.class, () -> doSomething(strings, strings2));
              }

              abstract String getString();

              abstract void doSomething(String... strings);
            }
            """)
        .doTest();
  }

  @Test
  public void cast() {
    compilationHelper
        .addInputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            abstract class Test {
              void f(String s, Object o) {
                assertThrows(IllegalStateException.class, () -> doSomething((String) getString()));
                assertThrows(IllegalStateException.class, () -> doSomething((String) s));
                assertThrows(IllegalStateException.class, () -> doSomething((String) o));
                assertThrows(IllegalStateException.class, () -> doSomething((Object) s));
                assertThrows(IllegalStateException.class, () -> doSomething((Object) o));
                assertThrows(IllegalStateException.class, () -> doSomething((String) null));
              }

              abstract String getString();

              abstract Object getObject();

              abstract void doSomething(String s);

              abstract void doSomething(Object o);
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            abstract class Test {
              void f(String s, Object o) {
                String s2 = getString();
                assertThrows(IllegalStateException.class, () -> doSomething(s2));
                assertThrows(IllegalStateException.class, () -> doSomething((String) s));
                String s3 = (String) o;
                assertThrows(IllegalStateException.class, () -> doSomething(s3));
                assertThrows(IllegalStateException.class, () -> doSomething((Object) s));
                assertThrows(IllegalStateException.class, () -> doSomething((Object) o));
                assertThrows(IllegalStateException.class, () -> doSomething((String) null));
              }

              abstract String getString();

              abstract Object getObject();

              abstract void doSomething(String s);

              abstract void doSomething(Object o);
            }
            """)
        .doTest();
  }

  @Test
  public void parenthesizedTree() {
    compilationHelper
        .addInputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            abstract class Test {
              void f() {
                assertThrows(IllegalStateException.class, () -> doSomething((1 + 1)));
                assertThrows(IllegalStateException.class, () -> doSomething((getString())));
              }

              abstract void doSomething(int i);

              abstract void doSomething(String s);

              abstract String getString();
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            abstract class Test {
              void f() {
                assertThrows(IllegalStateException.class, () -> doSomething((1 + 1)));
                String s = (getString());
                assertThrows(IllegalStateException.class, () -> doSomething(s));
              }

              abstract void doSomething(int i);

              abstract void doSomething(String s);

              abstract String getString();
            }
            """)
        .doTest();
  }

  private BugCheckerRefactoringTestHelper junit5CompilationHelper() {
    return compilationHelper
        .addInputLines(
            "org/junit/jupiter/api/function/Executable.java",
            """
            package org.junit.jupiter.api.function;

            @FunctionalInterface
            public interface Executable {
              void execute() throws Throwable;
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "org/junit/jupiter/api/Assertions.java",
            """
            package org.junit.jupiter.api;

            import java.util.function.Supplier;
            import org.junit.jupiter.api.function.Executable;

            public class Assertions {
              public static <T extends Throwable> T assertThrows(Class<T> expectedType, Executable executable) {
                return null;
              }

              public static <T extends Throwable> T assertThrows(
                  Class<T> expectedType, Executable executable, String message) {
                return null;
              }

              public static <T extends Throwable> T assertThrows(
                  Class<T> expectedType, Executable executable, Supplier<String> messageSupplier) {
                return null;
              }

              public static <T extends Throwable> T assertThrowsExactly(
                  Class<T> expectedType, Executable executable) {
                return null;
              }

              public static <T extends Throwable> T assertThrowsExactly(
                  Class<T> expectedType, Executable executable, String message) {
                return null;
              }

              public static <T extends Throwable> T assertThrowsExactly(
                  Class<T> expectedType, Executable executable, Supplier<String> messageSupplier) {
                return null;
              }
            }
            """)
        .expectUnchanged();
  }

  @Test
  public void junit5() {
    junit5CompilationHelper()
        .addInputLines(
            "Test.java",
            """
            import static org.junit.jupiter.api.Assertions.assertThrows;
            import static org.junit.jupiter.api.Assertions.assertThrowsExactly;

            class Test {
              void f() {
                assertThrows(
                    IllegalStateException.class,
                    () -> {
                      Foo.builder().setBar(new Bar());
                    });
                assertThrows(IllegalStateException.class, () -> Foo.builder().setBar(new Bar()), "message");
                assertThrows(
                    IllegalStateException.class,
                    () -> Foo.builder().setBar(new Bar()),
                    () -> new Bar().toString());
                assertThrowsExactly(IllegalStateException.class, () -> Foo.builder().setBar(new Bar()));
                assertThrowsExactly(
                    IllegalStateException.class, () -> Foo.builder().setBar(new Bar()), "message");
                assertThrowsExactly(
                    IllegalStateException.class, () -> Foo.builder().setBar(new Bar()), () -> "message");
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import static org.junit.jupiter.api.Assertions.assertThrows;
            import static org.junit.jupiter.api.Assertions.assertThrowsExactly;

            class Test {
              void f() {
                Foo.Builder builder = Foo.builder();
                Bar bar = new Bar();
                assertThrows(IllegalStateException.class, () -> builder.setBar(bar));
                Foo.Builder builder2 = Foo.builder();
                Bar bar2 = new Bar();
                assertThrows(IllegalStateException.class, () -> builder2.setBar(bar2), "message");
                Foo.Builder builder3 = Foo.builder();
                Bar bar3 = new Bar();
                assertThrows(
                    IllegalStateException.class, () -> builder3.setBar(bar3), () -> new Bar().toString());
                Foo.Builder builder4 = Foo.builder();
                Bar bar4 = new Bar();
                assertThrowsExactly(IllegalStateException.class, () -> builder4.setBar(bar4));
                Foo.Builder builder5 = Foo.builder();
                Bar bar5 = new Bar();
                assertThrowsExactly(IllegalStateException.class, () -> builder5.setBar(bar5), "message");
                Foo.Builder builder6 = Foo.builder();
                Bar bar6 = new Bar();
                assertThrowsExactly(IllegalStateException.class, () -> builder6.setBar(bar6), () -> "message");
              }
            }
            """)
        .doTest();
  }

  @Test
  public void junit5_checkedException() {
    junit5CompilationHelper()
        .addInputLines(
            "Test.java",
            """
            import static org.junit.jupiter.api.Assertions.assertThrows;
            import static org.junit.jupiter.api.Assertions.assertThrowsExactly;

            import java.io.IOException;

            class Test {
              void noHoist(Helper helper) {
                assertThrows(IOException.class, () -> helper.consume(Helper.onlyUnchecked()), "message");
                assertThrowsExactly(
                    IOException.class, () -> helper.consume(Helper.onlyUnchecked()), () -> "message");
              }

              void hoist(Helper helper) {
                assertThrowsExactly(IOException.class, () -> helper.consume(Helper.checked()), "message");
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import static org.junit.jupiter.api.Assertions.assertThrows;
            import static org.junit.jupiter.api.Assertions.assertThrowsExactly;

            import java.io.IOException;

            class Test {
              void noHoist(Helper helper) {
                assertThrows(IOException.class, () -> helper.consume(Helper.onlyUnchecked()), "message");
                assertThrowsExactly(
                    IOException.class, () -> helper.consume(Helper.onlyUnchecked()), () -> "message");
              }

              void hoist(Helper helper) throws Exception {
                int i = Helper.checked();
                assertThrowsExactly(IOException.class, () -> helper.consume(i), "message");
              }
            }
            """)
        .doTest();
  }
}

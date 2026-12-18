/*
 * Copyright 2020 The Error Prone Authors.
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

/// Tests for [IdentifierName].
@RunWith(JUnit4.class)
public class IdentifierNameTest {
  private final CompilationTestHelper helper =
      CompilationTestHelper.newInstance(IdentifierName.class, getClass());
  private final BugCheckerRefactoringTestHelper refactoringHelper =
      BugCheckerRefactoringTestHelper.newInstance(IdentifierName.class, getClass());

  @Test
  public void nameWithUnderscores() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              private int foo_bar;

              int get() {
                return foo_bar;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              private int fooBar;

              int get() {
                return fooBar;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void nameWithUnderscores_findingEmphasisesInitialism() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              // BUG: Diagnostic contains: acronyms
              private int misnamedRPCClient;

              int get() {
                return misnamedRPCClient;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void staticFields() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              private static int Foo;
              private static int FooBar;
              private static int Bar_Foo;
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              private static int foo;
              private static int fooBar;
              private static int barFoo;
            }
            """)
        .doTest();
  }

  @Test
  public void nameWithUnderscores_mixedCasing() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              private int foo_barBaz;

              int get() {
                return foo_barBaz;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              private int fooBarBaz;

              int get() {
                return fooBarBaz;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void localVariable_renamed() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              int get() {
                int foo_bar = 1;
                return foo_bar;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              int get() {
                int fooBar = 1;
                return fooBar;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void localClass_renamed() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void get() {
                class MisnamedURLVisitor {}
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public void get() {
                class MisnamedUrlVisitor {}
              }
            }
            """)
        .doTest();
  }

  @Test
  public void resourceVariable_renamed() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.io.ByteArrayOutputStream;
            import java.io.IOException;

            class Test {
              void run() throws IOException {
                try (var output_stream = new ByteArrayOutputStream()) {}
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.io.ByteArrayOutputStream;
            import java.io.IOException;

            class Test {
              void run() throws IOException {
                try (var outputStream = new ByteArrayOutputStream()) {}
              }
            }
            """)
        .doTest();
  }

  @Test
  public void exceptionParameter_renamed() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              void run() {
                try {
                  run();
                } catch (StackOverflowError stack_overflow) {
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              void run() {
                try {
                  run();
                } catch (StackOverflowError stackOverflow) {
                }
              }
            }
            """)
        .doTest();
  }

  @Test
  public void nameWithUnderscores_public_notRenamed() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public int foo_bar;

              int get() {
                return foo_bar;
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void nameWithLeadingUppercase() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              // BUG: Diagnostic contains: foo
              private int Foo;

              int get() {
                return Foo;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void upperCamelCaseAndNotStatic_noFinding() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              private int FOO;
            }
            """)
        .doTest();
  }

  @Test
  public void upperCamelCaseAndStatic_noFinding() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              private static final int FOO_BAR = 1;
            }
            """)
        .doTest();
  }

  @Test
  public void methodNamedParametersFor_noFinding() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void parametersForMyFavouriteTest_whichHasUnderscores() {}
            }
            """)
        .doTest();
  }

  @Test
  public void methodAnnotatedWithAnnotationContainingTest_exempted() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              @IAmATest
              public void possibly_a_test_name() {}

              private @interface IAmATest {}
            }
            """)
        .doTest();
  }

  @Test
  public void ignoreTestMissingTestAnnotation_exempted() {
    helper
        .addSourceLines(
            "Test.java",
            """
            import org.junit.Ignore;

            class Test {
              @Ignore
              public void possibly_a_test_name() {}
            }
            """)
        .doTest();
  }

  @Test
  public void superMethodAnnotatedWithAnnotationContainingTest_exempted() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              @IAmATest
              public void possibly_a_test_name() {}

              private @interface IAmATest {}
            }
            """)
        .addSourceLines(
            "Test2.java",
            """
            class Test2 extends Test {
              @Override
              public void possibly_a_test_name() {}
            }
            """)
        .doTest();
  }

  @Test
  public void nativeMethod_ignored() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public native void possibly_a_test_name();
            }
            """)
        .doTest();
  }

  @Test
  public void methodAnnotatedWithExemptedMethod_noMatch() {
    helper
        .addSourceLines(
            "Property.java",
            """
            package com.pholser.junit.quickcheck;

            public @interface Property {}
            """)
        .addSourceLines(
            "Test.java",
            """
            class Test {
              @com.pholser.junit.quickcheck.Property
              public void possibly_a_test_name() {}
            }
            """)
        .doTest();
  }

  @Test
  public void methodWithUnderscores_overriddenFromSupertype_noFinding() {
    helper
        .addSourceLines(
            "Base.java",
            "abstract class Base {",
            "  @SuppressWarnings(\"MemberName\")", // We only care about the subtype in this test.
            "  abstract int get_some();",
            "}")
        .addSourceLines(
            "Test.java",
            """
            class Test extends Base {
              @Override
              public int get_some() {
                return 0;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void methodWithUnderscores_notOverriddenFromGeneratedSupertype_bug() {
    helper
        .addSourceLines(
            "Base.java",
            """
            import javax.annotation.Generated;

            @Generated("Hands")
            abstract class Base {}
            """)
        .addSourceLines(
            "Test.java",
            """
            class Test extends Base {
              // BUG: Diagnostic contains: get_more
              public int get_more() {
                return 0;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void nonConformantOverride_nameMatchesSuper_ignored() {
    helper
        .addSourceLines(
            "Base.java",
            """
            interface Base {
              // BUG: Diagnostic contains: a_b
              void foo(int a_b);
            }
            """)
        .addSourceLines(
            "Test.java",
            """
            class Test implements Base {
              public void foo(int a_b) {}
            }
            """)
        .doTest();
  }

  @Test
  public void nonConformantOverride_nameDoesNotMatchSuper_flagged() {
    helper
        .addSourceLines(
            "Base.java",
            """
            interface Base {
              // BUG: Diagnostic contains:
              void foo(int a_b);
            }
            """)
        .addSourceLines(
            "Test.java",
            """
            class Test implements Base {
              // BUG: Diagnostic contains:
              public void foo(int a_b_c) {}
            }
            """)
        .doTest();
  }

  @Test
  public void initialismsInMethodNames_partOfCamelCase() {
    helper
        .addSourceLines(
            "Test.java",
            """
            interface Test {
              // BUG: Diagnostic contains: getRpcPolicy
              int getRPCPolicy();

              // BUG: Diagnostic contains: getRpc
              int getRPC();
            }
            """)
        .doTest();
  }

  @Test
  public void initialismsInVariableNames_partOfCamelCase() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              // BUG: Diagnostic contains: getRpcPolicy
              int getRPCPolicy;
              // BUG: Diagnostic contains: getRpc
              int getRPC;
            }
            """)
        .doTest();
  }

  @Test
  public void initialismsInVariableNames_magicNamesExempt() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              private static final long serialVersionUID = 0;
            }
            """)
        .doTest();
  }

  @Test
  public void lambdaExpressionParameterInsideOverridingMethod() {
    helper
        .addSourceLines(
            "Test.java",
            """
            import java.util.function.Function;

            class Test {
              @Override
              public String toString() {
                // BUG: Diagnostic contains: fooBar
                Function<String, String> f = foo_bar -> foo_bar;
                return f.apply("foo");
              }
            }
            """)
        .doTest();
  }

  @Test
  public void methodReference() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              private void foo_bar() {}

              private Runnable r = this::foo_bar;
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              private void fooBar() {}

              private Runnable r = this::fooBar;
            }
            """)
        .doTest();
  }

  @Test
  public void methodNameWithMatchingReturnType() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              private Object Object() {
                return null;
              }

              void call() {
                Object();
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              private Object object() {
                return null;
              }

              void call() {
                object();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void className_badInitialism() {
    helper
        .addSourceLines(
            "Test.java",
            "// BUG: Diagnostic contains: RpcServiceTester",
            "class RPCServiceTester {",
            "}")
        .doTest();
  }

  @Test
  public void className_badInitialism_allowed() {
    helper
        .setArgs("-XepOpt:IdentifierName:AllowInitialismsInTypeName=true")
        .addSourceLines(
            "Test.java", //
            "class RPCServiceTester {",
            "}")
        .doTest();
  }

  @Test
  public void className_lowerCamelCase() {
    helper
        .addSourceLines(
            "Test.java", //
            "// BUG: Diagnostic contains: FooBar",
            "class fooBar {",
            "}")
        .doTest();
  }

  @Test
  public void className_underscore() {
    helper
        .addSourceLines(
            "Test.java", //
            "// BUG: Diagnostic contains:",
            "class Foo_Bar {",
            "}")
        .doTest();
  }

  @Test
  public void enumName() {
    helper
        .addSourceLines(
            "Test.java", //
            "enum Test {",
            "  ONE {",
            "    void f() {}",
            "  }",
            "}")
        .doTest();
  }

  @Test
  public void unnamedVariables() {
    helper
        .addSourceLines(
            "Test.java",
            """
            import java.util.Scanner;
            import java.util.function.Function;

            class Test {
              void unnamed() {
                try (var _ = new Scanner("discarded")) {
                  Function<String, String> f = _ -> "bar";
                  String _ = f.apply("foo");
                } catch (Exception _) {
                }
              }
            }
            """)
        .setArgs("--enable-preview", "--release", Integer.toString(Runtime.version().feature()))
        .doTest();
  }

  @Test
  public void bindingVariables() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              void test(Object o) {
                // BUG: Diagnostic contains: badName
                if (o instanceof Test BadName) {}
              }
            }
            """)
        .doTest();
  }

  @Test
  public void versionNumbers() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              private static final int GUAVA33_4_6 = 42;

              void test() {
                int murmur3_32;
                // BUG: Diagnostic contains: murmur332
                int murmur3__32;
                // BUG: Diagnostic contains: murmur3D
                int murmur3_d;
                // BUG: Diagnostic contains: murmur332
                int murmur_3_32;
                // BUG: Diagnostic contains: Murmur332
                int _murmur3_32;

                int addressV6_66_0;
                // BUG: Diagnostic contains: address66255
                int address_66_255;
                // BUG: Diagnostic contains: addressV666Ff
                int addressV6_66_ff;
                // BUG: Diagnostic contains: addressV6Ffffff
                int addressV6_ffffff;
              }

              class Murmur3_32 {}

              // BUG: Diagnostic contains: Murmur332
              class Murmur3__32 {}

              // BUG: Diagnostic contains: Murmur332
              class Murmur3_32_ {}

              // BUG: Diagnostic contains: Murmur3d
              class Murmur3_d {}

              // BUG: Diagnostic contains: Murmur32
              class Murmur_32 {}

              // BUG: Diagnostic contains: Murmur332
              class _Murmur3_32 {}
            }
            """)
        .doTest();
  }

  @Test
  public void versionNumbersInCode() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              private static final int GUAVA33_4_6 = 42;

              void murmur3_32() {
                int murmur3_64 = 42;
              }

              class Murmur3_32 {}
            }
            """)
        .doTest();
  }

  @Test
  public void receiverParameter() {
    helper
        .addSourceLines(
            "Super.java",
            """
            class Super {
              void test(int x) {}
            }
            """)
        .addSourceLines(
            "Test.java",
            """
            class Test extends Super {
              @Override
              void test(Test this, int x) {}
            }
            """)
        .doTest();
  }

  @Test
  public void dollarSign() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              private static final String JSON_KEY_$SCHEMA = "$schema";
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              private static final String JSON_KEY_SCHEMA = "$schema";
            }
            """)
        .doTest();
  }

  @Test
  public void dollarSignLocal() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              void test() {
                try {
                  int x = 1 / 0;
                } catch (Exception $ex) {
                  $ex.printStackTrace();
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              void test() {
                try {
                  int x = 1 / 0;
                } catch (Exception ex) {
                  ex.printStackTrace();
                }
              }
            }
            """)
        .doTest();
  }

  @Test
  public void onlyDollarSigns() {
    // TODO(kak): I'm not even really sure _what_ we should recommend here.
    helper
        .addSourceLines(
            "Test.java",
            """
            // BUG: Diagnostic contains: Classes should be named in UpperCamelCase
            class $ {
              // BUG: Diagnostic contains: non-static variables should be named in lowerCamelCase
              private int $$;
            }
            """)
        .doTest();
  }

  @Test
  public void typeNameWithDollarSign() {
    helper
        .addSourceLines(
            "Test.java",
            """
            // BUG: Diagnostic contains: MyClassName
            class MyClass$Name {}
            """)
        .doTest();
  }

  @Test
  public void lowerUnderscoreStaticAndNonStatic() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              // BUG: Diagnostic contains: MY_CONST
              private static int my_const$;
              // BUG: Diagnostic contains: myLocalVar
              private int my_local_var$;
            }
            """)
        .doTest();
  }

  @Test
  public void mxBeanInterfaces_allowed() {
    helper
        .addSourceLines(
            "MemoryPoolMXBean.java",
            """
            public interface MemoryPoolMXBean {}
            """)
        .addSourceLines(
            "MXBean.java",
            """
            public interface MXBean {}
            """)
        .addSourceLines(
            "Murmur3_32MXBean.java",
            """
            public interface Murmur3_32MXBean {}
            """)
        .addSourceLines(
            "Outer.java",
            """
            public interface Outer {
              interface ImplicitlyPublicMXBean {}
            }
            """)
        .addSourceLines(
            "Holder.java",
            """
            class Holder {
              public interface NestedMXBean {}
            }
            """)
        .doTest();
  }

  @Test
  public void nonMxBeanTypes_flagged() {
    helper
        .addSourceLines(
            "NonPublicMXBean.java",
            """
            // BUG: Diagnostic contains: NonPublicMxBean
            interface NonPublicMXBean {}
            """)
        .addSourceLines(
            "FooMXBean.java",
            """
            // BUG: Diagnostic contains: FooMxBean
            public class FooMXBean {}
            """)
        .addSourceLines(
            "BarMXBean.java",
            """
            // BUG: Diagnostic contains: BarMxBean
            public enum BarMXBean {}
            """)
        .addSourceLines(
            "BazMXBean.java",
            """
            // BUG: Diagnostic contains: BazMxBean
            public record BazMXBean() {}
            """)
        .addSourceLines(
            "QuxMXBean.java",
            """
            // BUG: Diagnostic contains: QuxMxBean
            public @interface QuxMXBean {}
            """)
        .addSourceLines(
            "FooMXBeanImpl.java",
            """
            // BUG: Diagnostic contains: FooMxBeanImpl
            public interface FooMXBeanImpl {}
            """)
        .doTest();
  }

  @Test
  public void mxBeanInterface_nonConformantPrefix_flaggedPreservingSuffix() {
    helper
        .addSourceLines(
            "HTTPServerMXBean.java",
            """
            // BUG: Diagnostic contains: HttpServerMXBean
            public interface HTTPServerMXBean {}
            """)
        .addSourceLines(
            "RPCServerMXBean.java",
            """
            // BUG: Diagnostic contains: acronyms
            public interface RPCServerMXBean {}
            """)
        .addSourceLines(
            "FooRPCMXBean.java",
            """
            // BUG: Diagnostic contains: FooRpcMXBean
            public interface FooRPCMXBean {}
            """)
        .addSourceLines(
            "Foo_BarMXBean.java",
            """
            // BUG: Diagnostic contains: FooBarMXBean
            public interface Foo_BarMXBean {}
            """)
        .addSourceLines(
            "fooMXBean.java",
            """
            // BUG: Diagnostic contains: FooMXBean
            public interface fooMXBean {}
            """)
        .addSourceLines(
            "Foo$MXBean.java",
            """
            // BUG: Diagnostic contains: FooMXBean
            public interface Foo$MXBean {}
            """)
        .addSourceLines(
            "$MXBean.java",
            """
            // BUG: Diagnostic contains: Classes should be named in UpperCamelCase
            public interface $MXBean {}
            """)
        .addSourceLines(
            "FooMXBeanMXBean.java",
            """
            // BUG: Diagnostic contains: FooMxBeanMXBean
            public interface FooMXBeanMXBean {}
            """)
        .doTest();
  }

  @Test
  public void mxBeanInterface_refactoring() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              private interface PrivateMXBean {}

              private static class PrivateHolder {
                public interface Foo_BarMXBean {}

                Foo_BarMXBean bean;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              private interface PrivateMxBean {}

              private static class PrivateHolder {
                public interface FooBarMXBean {}

                FooBarMXBean bean;
              }
            }
            """)
        .doTest();
  }
}

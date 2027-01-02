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
import org.junit.Ignore;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

/// Unit tests for [MustBeClosedChecker].
@RunWith(JUnit4.class)
public class MustBeClosedCheckerTest {

  private final BugCheckerRefactoringTestHelper refactoringHelper =
      BugCheckerRefactoringTestHelper.newInstance(MustBeClosedChecker.class, getClass());

  private final CompilationTestHelper compilationHelper =
      CompilationTestHelper.newInstance(MustBeClosedChecker.class, getClass());

  private static final String POSITIVE_CASES =
"""
package com.google.errorprone.bugpatterns.testdata;

import static java.io.OutputStream.nullOutputStream;

import com.google.errorprone.annotations.MustBeClosed;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.function.Supplier;
import java.util.stream.Stream;
import java.util.zip.GZIPOutputStream;

@SuppressWarnings({"UnusedNestedClass", "UnusedVariable"})
class MustBeClosedCheckerPositiveCases {

  class DoesNotImplementAutoCloseable {
    @MustBeClosed
    // BUG: Diagnostic contains: MustBeClosed should only annotate constructors of AutoCloseables.
    DoesNotImplementAutoCloseable() {}

    @MustBeClosed
    // BUG: Diagnostic contains: MustBeClosed should only annotate methods that return an
    // AutoCloseable.
    void doesNotReturnAutoCloseable() {}
  }

  class Closeable implements AutoCloseable {

    @Override
    public void close() {}

    public int method() {
      return 1;
    }
  }

  class Foo {

    @MustBeClosed
    Closeable mustBeClosedAnnotatedMethod() {
      return new Closeable();
    }

    void sameClass() {
      // BUG: Diagnostic contains:
      mustBeClosedAnnotatedMethod();
    }
  }

  class MustBeClosedAnnotatedConstructor extends Closeable {

    @MustBeClosed
    MustBeClosedAnnotatedConstructor() {}

    void sameClass() {
      // BUG: Diagnostic contains:
      new MustBeClosedAnnotatedConstructor();
    }
  }

  void positiveCase1() {
    // BUG: Diagnostic contains:
    new Foo().mustBeClosedAnnotatedMethod();
  }

  void positiveCase2() {
    // BUG: Diagnostic contains:
    Closeable closeable = new Foo().mustBeClosedAnnotatedMethod();
  }

  void positiveCase3() {
    try {
      // BUG: Diagnostic contains:
      new Foo().mustBeClosedAnnotatedMethod();
    } finally {
    }
  }

  void positiveCase4() {
    try (Closeable c = new Foo().mustBeClosedAnnotatedMethod()) {
      // BUG: Diagnostic contains:
      new Foo().mustBeClosedAnnotatedMethod();
    }
  }

  void positiveCase5() {
    // BUG: Diagnostic contains:
    new MustBeClosedAnnotatedConstructor();
  }

  Closeable positiveCase6() {
    // BUG: Diagnostic contains:
    return new MustBeClosedAnnotatedConstructor();
  }

  Closeable positiveCase7() {
    // BUG: Diagnostic contains:
    return new Foo().mustBeClosedAnnotatedMethod();
  }

  int existingDeclarationUsesVar() {
    // BUG: Diagnostic contains:
    var result = new Foo().mustBeClosedAnnotatedMethod();
    return 0;
  }

  boolean twoCloseablesInOneExpression() {
    // BUG: Diagnostic contains:
    return new Foo().mustBeClosedAnnotatedMethod() == new Foo().mustBeClosedAnnotatedMethod();
  }

  void voidLambda() {
    // Lambda has a fixless finding because no reasonable fix can be suggested.
    // BUG: Diagnostic contains:
    Runnable runnable = () -> new Foo().mustBeClosedAnnotatedMethod();
  }

  void expressionLambda() {
    Supplier<Closeable> supplier =
        () ->
            // BUG: Diagnostic contains:
            new Foo().mustBeClosedAnnotatedMethod();
  }

  void statementLambda() {
    Supplier<Closeable> supplier =
        () -> {
          // BUG: Diagnostic contains:
          return new Foo().mustBeClosedAnnotatedMethod();
        };
  }

  void methodReference() {
    Supplier<Closeable> supplier =
        // BUG: Diagnostic contains:
        new Foo()::mustBeClosedAnnotatedMethod;
  }

  void constructorReference() {
    Supplier<Closeable> supplier =
        // BUG: Diagnostic contains:
        MustBeClosedAnnotatedConstructor::new;
  }

  void anonymousClass() {
    new Foo() {
      @Override
      public Closeable mustBeClosedAnnotatedMethod() {
        // BUG: Diagnostic contains:
        return new MustBeClosedAnnotatedConstructor();
      }
    };
  }

  void subexpression() {
    // BUG: Diagnostic contains:
    new Foo().mustBeClosedAnnotatedMethod().method();
  }

  void ternary(boolean condition) {
    // BUG: Diagnostic contains:
    int result = condition ? new Foo().mustBeClosedAnnotatedMethod().method() : 0;
  }

  int variableDeclaration() {
    // BUG: Diagnostic contains:
    int result = new Foo().mustBeClosedAnnotatedMethod().method();
    return result;
  }

  void tryWithResources_nonFinal() {
    Foo foo = new Foo();
    // BUG: Diagnostic contains:
    Closeable closeable = foo.mustBeClosedAnnotatedMethod();
    try {
      closeable = null;
    } finally {
      closeable.close();
    }
  }

  void tryWithResources_noClose() {
    Foo foo = new Foo();
    // BUG: Diagnostic contains:
    Closeable closeable = foo.mustBeClosedAnnotatedMethod();
    try {
    } finally {
    }
  }

  class CloseableFoo implements AutoCloseable {

    @MustBeClosed
    CloseableFoo() {}

    // Doesn't autoclose Foo on Stream close.
    Stream<String> stream() {
      return null;
    }

    @Override
    public void close() {}
  }

  void twrStream() {
    // BUG: Diagnostic contains:
    try (Stream<String> stream = new CloseableFoo().stream()) {}
  }

  void constructorsTransitivelyRequiredAnnotation() {
    abstract class Parent implements AutoCloseable {
      @MustBeClosed
      Parent() {}

      // BUG: Diagnostic contains: Invoked constructor is marked @MustBeClosed
      Parent(int i) {
        this();
      }
    }

    // BUG: Diagnostic contains: Implicitly invoked constructor is marked @MustBeClosed
    abstract class ChildDefaultConstructor extends Parent {}

    abstract class ChildExplicitConstructor extends Parent {
      // BUG: Diagnostic contains: Invoked constructor is marked @MustBeClosed
      ChildExplicitConstructor() {}

      // BUG: Diagnostic contains: Invoked constructor is marked @MustBeClosed
      ChildExplicitConstructor(int a) {
        super();
      }
    }
  }

  @MustBeClosed
  OutputStream mustBeClosedOutputStream() {
    return nullOutputStream();
  }

  void decoratorConstructorThrows() throws IOException {
    // BUG: Diagnostic contains:
    try (var s = new GZIPOutputStream(mustBeClosedOutputStream())) {}
  }

  void notClosedByDecorator() throws IOException {
    class NotFilterOutputStream extends ByteArrayOutputStream {
      NotFilterOutputStream(OutputStream out) {}
    }
    // BUG: Diagnostic contains:
    try (var s = new NotFilterOutputStream(mustBeClosedOutputStream())) {}
  }

  OutputStream decoratorMustBeClosed() {
    class MustBeClosedFilter extends FilterOutputStream {
      @MustBeClosed
      MustBeClosedFilter(OutputStream out) {
        super(out);
      }
    }
    // BUG: Diagnostic contains:
    return new MustBeClosedFilter(
        // handled above
        mustBeClosedOutputStream());
  }

  OutputStream nestedDecoratorMustBeClosed() {
    class MustBeClosedFilter extends FilterOutputStream {
      @MustBeClosed
      MustBeClosedFilter(OutputStream out) {
        super(out);
      }
    }
    return new BufferedOutputStream(
      // BUG: Diagnostic contains:
        new MustBeClosedFilter(mustBeClosedOutputStream()));
  }
}
""";

  @Test
  public void positiveCases() {
    compilationHelper
        .addSourceLines("MustBeClosedCheckerPositiveCases.java", POSITIVE_CASES)
        .doTest();
  }

  @Test
  public void negativeCases() {
    compilationHelper
        .addSourceLines(
            "MustBeClosedCheckerNegativeCases.java",
"""
package com.google.errorprone.bugpatterns.testdata;

import static java.io.InputStream.nullInputStream;
import static java.io.OutputStream.nullOutputStream;
import static java.io.Reader.nullReader;
import static java.io.Writer.nullWriter;
import static org.junit.Assert.fail;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.when;

import com.google.common.collect.ImmutableList;
import com.google.errorprone.annotations.MustBeClosed;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;

@SuppressWarnings({"UnnecessaryCast", "LambdaToMemberReference"})
public class MustBeClosedCheckerNegativeCases {

  class Closeable implements AutoCloseable {

    @Override
    public void close() {}
  }

  class Foo {

    void bar() {}

    @MustBeClosed
    Closeable mustBeClosedAnnotatedMethod() {
      return new Closeable();
    }
  }

  class MustBeClosedAnnotatedConstructor extends Closeable {

    @MustBeClosed
    MustBeClosedAnnotatedConstructor() {}
  }

  @SuppressWarnings("MustBeClosedChecker")
  void respectsSuppressWarnings_onMethod() {
    new Foo().mustBeClosedAnnotatedMethod();
  }

  void respectsSuppressWarnings_onLocal() {
    @SuppressWarnings("MustBeClosedChecker")
    var unused = new Foo().mustBeClosedAnnotatedMethod();
  }

  void negativeCase3() {
    try (Closeable closeable = new Foo().mustBeClosedAnnotatedMethod()) {}
  }

  void negativeCase4() {
    Foo foo = new Foo();
    try (Closeable closeable = foo.mustBeClosedAnnotatedMethod()) {}
  }

  void negativeCase5() {
    new Foo().bar();
  }

  void negativeCase6() {
    try (MustBeClosedAnnotatedConstructor foo = new MustBeClosedAnnotatedConstructor()) {}
  }

  void negativeCase7() {
    try (MustBeClosedAnnotatedConstructor foo = new MustBeClosedAnnotatedConstructor();
        Closeable closeable = new Foo().mustBeClosedAnnotatedMethod()) {}
  }

  @MustBeClosed
  Closeable positiveCase8() {
    // This is fine since the caller method is annotated.
    return new MustBeClosedAnnotatedConstructor();
  }

  @MustBeClosed
  Closeable positiveCase7() {
    // This is fine since the caller method is annotated.
    return new Foo().mustBeClosedAnnotatedMethod();
  }

  @MustBeClosed
  Closeable ternary(boolean condition) {
    return condition ? new Foo().mustBeClosedAnnotatedMethod() : null;
  }

  @MustBeClosed
  Closeable cast() {
    // TODO(b/241012760): remove the following line after the bug is fixed.
    // BUG: Diagnostic contains:
    return (Closeable) new Foo().mustBeClosedAnnotatedMethod();
  }

  void tryWithResources() {
    Foo foo = new Foo();
    Closeable closeable = foo.mustBeClosedAnnotatedMethod();
    try {
    } finally {
      closeable.close();
    }
  }

  void mockitoWhen(Foo mockFoo) {
    when(mockFoo.mustBeClosedAnnotatedMethod()).thenReturn(null);
    doReturn(null).when(mockFoo).mustBeClosedAnnotatedMethod();
  }

  void testException() {
    try {
      ((Foo) null).mustBeClosedAnnotatedMethod();
      fail();
    } catch (NullPointerException e) {
    }
  }

  abstract class ParentWithNoArgument implements AutoCloseable {
    @MustBeClosed
    ParentWithNoArgument() {}
  }

  abstract class ParentWithArgument implements AutoCloseable {
    @MustBeClosed
    ParentWithArgument(int i) {}
  }

  abstract class ChildOfParentWithArgument extends ParentWithArgument {
    @MustBeClosed
    ChildOfParentWithArgument() {
      super(0);
    }
  }

  interface ResourceFactory {
    @MustBeClosed
    MustBeClosedAnnotatedConstructor getResource();
  }

  void consumeCloseable(ResourceFactory factory) {
    try (Closeable c = factory.getResource()) {}
  }

  void expressionLambdaReturningCloseable() {
    consumeCloseable(() -> new MustBeClosedAnnotatedConstructor());
  }

  void statementLambdaReturningCloseable() {
    consumeCloseable(
        () -> {
          return new MustBeClosedAnnotatedConstructor();
        });
  }

  void methodReferenceReturningCloseable() {
    consumeCloseable(MustBeClosedAnnotatedConstructor::new);
  }

  void ternaryFunctionalExpressionReturningCloseable(boolean condition) {
    consumeCloseable(
        condition
            ? () -> new MustBeClosedAnnotatedConstructor()
            : MustBeClosedAnnotatedConstructor::new);
  }

  void inferredFunctionalExpressionReturningCloseable(ResourceFactory factory) {
    ImmutableList.of(
            factory,
            () -> new MustBeClosedAnnotatedConstructor(),
            MustBeClosedAnnotatedConstructor::new)
        .forEach(this::consumeCloseable);
  }

  @MustBeClosed
  <C extends AutoCloseable> C mustBeClosed(C c) {
    return c;
  }

  void closedByDecorator() throws IOException {
    try (var in = new BufferedInputStream(mustBeClosed(nullInputStream()))) {}
    try (var out = new BufferedOutputStream(mustBeClosed(nullOutputStream()))) {}

    try (var in = new BufferedInputStream(mustBeClosed(nullInputStream()), 1024)) {}
    try (var out = new BufferedOutputStream(mustBeClosed(nullOutputStream()), 1024)) {}

    try (var r = new InputStreamReader(mustBeClosed(nullInputStream()))) {}
    try (var w = new OutputStreamWriter(mustBeClosed(nullOutputStream()))) {}

    try (var r = new BufferedReader(mustBeClosed(nullReader()))) {}
    try (var w = new BufferedWriter(mustBeClosed(nullWriter()))) {}
  }
}
""")
        .doTest();
  }

  @Test
  public void refactoring() {
    refactoringHelper
        .addInputLines("MustBeClosedCheckerPositiveCases.java", POSITIVE_CASES)
        .addOutputLines(
            "MustBeClosedCheckerPositiveCases_expected.java",
"""
package com.google.errorprone.bugpatterns.testdata;

import static java.io.OutputStream.nullOutputStream;

import com.google.errorprone.annotations.MustBeClosed;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.function.Supplier;
import java.util.stream.Stream;
import java.util.zip.GZIPOutputStream;

@SuppressWarnings({"UnusedNestedClass", "UnusedVariable"})
class MustBeClosedCheckerPositiveCases {

  class DoesNotImplementAutoCloseable {
    @MustBeClosed
    // BUG: Diagnostic contains: MustBeClosed should only annotate constructors of AutoCloseables.
    DoesNotImplementAutoCloseable() {}

    @MustBeClosed
    // BUG: Diagnostic contains: MustBeClosed should only annotate methods that return an
    // AutoCloseable.
    void doesNotReturnAutoCloseable() {}
  }

  class Closeable implements AutoCloseable {

    @Override
    public void close() {}

    public int method() {
      return 1;
    }
  }

  class Foo {

    @MustBeClosed
    Closeable mustBeClosedAnnotatedMethod() {
      return new Closeable();
    }

    void sameClass() {
      // BUG: Diagnostic contains:
      try (var closeable = mustBeClosedAnnotatedMethod()) {}
    }
  }

  class MustBeClosedAnnotatedConstructor extends Closeable {

    @MustBeClosed
    MustBeClosedAnnotatedConstructor() {}

    void sameClass() {
      // BUG: Diagnostic contains:
      try (var mustBeClosedAnnotatedConstructor = new MustBeClosedAnnotatedConstructor()) {}
    }
  }

  void positiveCase1() {
    // BUG: Diagnostic contains:
    try (var closeable = new Foo().mustBeClosedAnnotatedMethod()) {}
  }

  void positiveCase2() {
    // BUG: Diagnostic contains:
    try (Closeable closeable = new Foo().mustBeClosedAnnotatedMethod()) {}
  }

  void positiveCase3() {
    try {
      // BUG: Diagnostic contains:
      try (var closeable = new Foo().mustBeClosedAnnotatedMethod()) {}
    } finally {
    }
  }

  void positiveCase4() {
    try (Closeable c = new Foo().mustBeClosedAnnotatedMethod()) {
      // BUG: Diagnostic contains:
      try (var closeable = new Foo().mustBeClosedAnnotatedMethod()) {}
    }
  }

  void positiveCase5() {
    // BUG: Diagnostic contains:
    try (var mustBeClosedAnnotatedConstructor = new MustBeClosedAnnotatedConstructor()) {}
  }

  @MustBeClosed
  Closeable positiveCase6() {
    // BUG: Diagnostic contains:
    return new MustBeClosedAnnotatedConstructor();
  }

  @MustBeClosed
  Closeable positiveCase7() {
    // BUG: Diagnostic contains:
    return new Foo().mustBeClosedAnnotatedMethod();
  }

  int existingDeclarationUsesVar() {
    // BUG: Diagnostic contains:
    try (var result = new Foo().mustBeClosedAnnotatedMethod()) {
      return 0;
    }
  }

  boolean twoCloseablesInOneExpression() {
    // BUG: Diagnostic contains:
    try (var closeable = new Foo().mustBeClosedAnnotatedMethod()) {
      try (var closeable2 = new Foo().mustBeClosedAnnotatedMethod()) {
        return closeable == closeable2;
      }
    }
  }

  void voidLambda() {
    // Lambda has a fixless finding because no reasonable fix can be suggested.
    // BUG: Diagnostic contains:
    Runnable runnable = () -> new Foo().mustBeClosedAnnotatedMethod();
  }

  void expressionLambda() {
    Supplier<Closeable> supplier =
        () ->
            // BUG: Diagnostic contains:
            new Foo().mustBeClosedAnnotatedMethod();
  }

  void statementLambda() {
    Supplier<Closeable> supplier =
        () -> {
          // BUG: Diagnostic contains:
          return new Foo().mustBeClosedAnnotatedMethod();
        };
  }

  void methodReference() {
    Supplier<Closeable> supplier =
        // BUG: Diagnostic contains:
        new Foo()::mustBeClosedAnnotatedMethod;
  }

  void constructorReference() {
    Supplier<Closeable> supplier =
        // BUG: Diagnostic contains:
        MustBeClosedAnnotatedConstructor::new;
  }

  void anonymousClass() {
    new Foo() {
      @MustBeClosed
      @Override
      public Closeable mustBeClosedAnnotatedMethod() {
        // BUG: Diagnostic contains:
        return new MustBeClosedAnnotatedConstructor();
      }
    };
  }

  void subexpression() {
    // BUG: Diagnostic contains:
    try (var closeable = new Foo().mustBeClosedAnnotatedMethod()) {
      closeable.method();
    }
  }

  void ternary(boolean condition) {
    // BUG: Diagnostic contains:
    int result;
    try (var closeable = new Foo().mustBeClosedAnnotatedMethod()) {
      result = condition ? closeable.method() : 0;
    }
  }

  int variableDeclaration() {
    // BUG: Diagnostic contains:
    int result;
    try (var closeable = new Foo().mustBeClosedAnnotatedMethod()) {
      result = closeable.method();
    }
    return result;
  }

  void tryWithResources_nonFinal() {
    Foo foo = new Foo();
    // BUG: Diagnostic contains:
    try (Closeable closeable = foo.mustBeClosedAnnotatedMethod()) {
      try {
        closeable = null;
      } finally {
        closeable.close();
      }
    }
  }

  void tryWithResources_noClose() {
    Foo foo = new Foo();
    // BUG: Diagnostic contains:
    try (Closeable closeable = foo.mustBeClosedAnnotatedMethod()) {
      try {
      } finally {
      }
    }
  }

  class CloseableFoo implements AutoCloseable {

    @MustBeClosed
    CloseableFoo() {}

    // Doesn't autoclose Foo on Stream close.
    Stream<String> stream() {
      return null;
    }

    @Override
    public void close() {}
  }

  void twrStream() {
    // BUG: Diagnostic contains:
    try (CloseableFoo closeableFoo = new CloseableFoo();
        Stream<String> stream = closeableFoo.stream()) {}
  }

  void constructorsTransitivelyRequiredAnnotation() {
    abstract class Parent implements AutoCloseable {
      @MustBeClosed
      Parent() {}

      // BUG: Diagnostic contains: Invoked constructor is marked @MustBeClosed
      @MustBeClosed
      Parent(int i) {
        this();
      }
    }

    // BUG: Diagnostic contains: Implicitly invoked constructor is marked @MustBeClosed
    abstract class ChildDefaultConstructor extends Parent {}

    abstract class ChildExplicitConstructor extends Parent {
      // BUG: Diagnostic contains: Invoked constructor is marked @MustBeClosed
      @MustBeClosed
      ChildExplicitConstructor() {}

      // BUG: Diagnostic contains: Invoked constructor is marked @MustBeClosed
      @MustBeClosed
      ChildExplicitConstructor(int a) {
        super();
      }
    }
  }

  @MustBeClosed
  OutputStream mustBeClosedOutputStream() {
    return nullOutputStream();
  }

  void decoratorConstructorThrows() throws IOException {
    // BUG: Diagnostic contains:
    try (OutputStream outputStream = mustBeClosedOutputStream();
        var s = new GZIPOutputStream(outputStream)) {}
  }

  void notClosedByDecorator() throws IOException {
    class NotFilterOutputStream extends ByteArrayOutputStream {
      NotFilterOutputStream(OutputStream out) {}
    }
    // BUG: Diagnostic contains:
    try (OutputStream outputStream = mustBeClosedOutputStream();
        var s = new NotFilterOutputStream(outputStream)) {}
  }

  @MustBeClosed
  OutputStream decoratorMustBeClosed() {
    class MustBeClosedFilter extends FilterOutputStream {
      @MustBeClosed
      MustBeClosedFilter(OutputStream out) {
        super(out);
      }
    }
    // BUG: Diagnostic contains:
    return new MustBeClosedFilter(
        // handled above
        mustBeClosedOutputStream());
  }

  @MustBeClosed
  OutputStream nestedDecoratorMustBeClosed() {
    class MustBeClosedFilter extends FilterOutputStream {
      @MustBeClosed
      MustBeClosedFilter(OutputStream out) {
        super(out);
      }
    }
    return new BufferedOutputStream(
        // BUG: Diagnostic contains:
        new MustBeClosedFilter(mustBeClosedOutputStream()));
  }
}
""")
        .allowBreakingChanges() // The fix is best-effort, and some variable names may clash
        .doTest();
  }

  @Test
  public void closedInFinallyAfterDeclarations() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.MustBeClosed;
            import java.io.IOException;
            import java.io.InputStream;

            abstract class Test {
              @MustBeClosed
              abstract InputStream open();

              int read() throws IOException {
                InputStream in = open();
                int first;
                int second;
                try {
                  first = in.read();
                  second = in.read();
                } finally {
                  in.close();
                }
                return first + second;
              }

              int readBeforeTry() throws IOException {
                // BUG: Diagnostic contains:
                InputStream in = open();
                int first = in.read();
                try {
                  return first + in.read();
                } finally {
                  in.close();
                }
              }
            }
            """)
        .doTest();
  }

  @Test
  public void exceptionTesting() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import static org.junit.Assert.assertThrows;

            import com.google.errorprone.annotations.MustBeClosed;

            class Test {
              static class Resource implements AutoCloseable {
                @MustBeClosed
                Resource() {}

                @Override
                public void close() {}
              }

              @MustBeClosed
              static Resource open() {
                return new Resource();
              }

              void lambdas() {
                assertThrows(IllegalStateException.class, () -> open());
                assertThrows(IllegalStateException.class, () -> new Resource());
              }

              void methodReferences() {
                assertThrows(IllegalStateException.class, Test::open);
                assertThrows(IllegalStateException.class, Resource::new);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void methodReference_flagDisabled() {
    compilationHelper
        .setArgs("-XepOpt:MustBeClosedChecker:MatchMethodReferences=false")
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.MustBeClosed;
            import java.util.function.Supplier;

            class Test {
              static class Resource implements AutoCloseable {
                @MustBeClosed
                Resource() {}

                @Override
                public void close() {}
              }

              void methodReference() {
                Supplier<Resource> supplier = Resource::new;
              }

              void invocation() {
                // BUG: Diagnostic contains:
                new Resource();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void enumInitializer() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.MustBeClosed;
            import java.io.Closeable;

            enum Test {
              A;

              interface Foo extends Closeable {}

              @MustBeClosed
              static Foo createResource() {
                return null;
              }

              private final Foo resource;
              private final Foo resource2 = createResource();

              Test() {
                this.resource = createResource();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void forLoop() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.MustBeClosed;

            class Test {
              class Closeable implements AutoCloseable {
                @Override
                public void close() {}

                public int method() {
                  return 1;
                }
              }

              class Foo {
                @MustBeClosed
                Closeable mustBeClosedMethod() {
                  return null;
                }
              }

              void forLoopCondition() {
                for (int i = 0; i < new Foo().mustBeClosedMethod().method(); ++i) {}
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.MustBeClosed;

            class Test {
              class Closeable implements AutoCloseable {
                @Override
                public void close() {}

                public int method() {
                  return 1;
                }
              }

              class Foo {
                @MustBeClosed
                Closeable mustBeClosedMethod() {
                  return null;
                }
              }

              void forLoopCondition() {
                try (var closeable = new Foo().mustBeClosedMethod()) {
                  for (int i = 0; i < closeable.method(); ++i) {}
                }
              }
            }
            """)
        .doTest();
  }

  @Ignore("b/236715080")
  @Test
  public void forLoopUnfixable() {
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.MustBeClosed;

            class Test {
              class Closeable implements AutoCloseable {
                @Override
                public void close() {}

                public int method() {
                  return 1;
                }
              }

              class Foo {
                @MustBeClosed
                Closeable mustBeClosedMethod() {
                  return null;
                }
              }

              void forLoopInitialization() {
                for (int i = new Foo().mustBeClosedMethod().method(); i > 0; --i) {}
              }

              void forLoopUpdate() {
                for (int i = 0; i < 100; i += new Foo().mustBeClosedMethod().method()) {}
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void flexibleConstructor() {
    assume().that(Runtime.version().feature()).isAtLeast(22);

    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.MustBeClosed;

            class Test {
              static class Parent implements AutoCloseable {
                @MustBeClosed
                Parent() {}

                @Override
                public void close() {}
              }

              static class Child extends Parent {
                // BUG: Diagnostic contains: Invoked constructor is marked @MustBeClosed
                Child(int i) {
                  i++;
                  super();
                }
              }

              static class Other implements AutoCloseable {
                @MustBeClosed
                Other(int i) {}

                // BUG: Diagnostic contains: Invoked constructor is marked @MustBeClosed
                Other() {
                  int i = 1;
                  this(i);
                }

                @Override
                public void close() {}
              }
            }
            """)
        .setArgs("--enable-preview", "--release", Integer.toString(Runtime.version().feature()))
        .doTest();
  }

  @Test
  public void localVariableTypeInference() {
    refactoringHelper
        .addInputLines(
            "Closeable.java",
            """
            class Closeable implements AutoCloseable {
              @Override
              public void close() {}

              public int method() {
                return 1;
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Foo.java",
            """
            import com.google.errorprone.annotations.MustBeClosed;

            class Foo {
              @MustBeClosed
              Closeable mustBeClosedMethod() {
                return null;
              }
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Test.java",
            """
            class Test {
              void test(Foo foo) {
                var bar = foo.mustBeClosedMethod().method();
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              void test(Foo foo) {
                int bar;
                try (var closeable = foo.mustBeClosedMethod()) {
                  bar = closeable.method();
                }
              }
            }
            """)
        .doTest();
  }

  @Test
  public void arenaPositiveCases() {
    assume().that(Runtime.version().feature()).isAtLeast(22);
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import java.lang.foreign.Arena;
            import java.lang.foreign.MemorySegment;

            class Test {
              void unclosedOfConfined() {
                // BUG: Diagnostic contains: MustBeClosed
                Arena arena = Arena.ofConfined();
              }

              void unclosedOfShared() {
                // BUG: Diagnostic contains: MustBeClosed
                Arena arena = Arena.ofShared();
              }

              void unclosedExpressionStatement() {
                // BUG: Diagnostic contains: MustBeClosed
                Arena.ofConfined();
              }

              void unclosedSubexpression() {
                // BUG: Diagnostic contains: MustBeClosed
                MemorySegment segment = Arena.ofConfined().allocate(100);
              }

              Arena unclosedReturn() {
                // BUG: Diagnostic contains: MustBeClosed
                return Arena.ofConfined();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void arenaNegativeCases() {
    assume().that(Runtime.version().feature()).isAtLeast(22);
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.MustBeClosed;
            import java.lang.foreign.Arena;
            import java.lang.foreign.MemorySegment;

            class Test {
              private static final Arena CONSTANT_ARENA = Arena.ofShared();

              void tryWithResourcesOfConfined() {
                try (Arena arena = Arena.ofConfined()) {
                  MemorySegment segment = arena.allocate(100);
                }
              }

              void tryWithResourcesOfShared() {
                try (Arena arena = Arena.ofShared()) {
                  MemorySegment segment = arena.allocate(100);
                }
              }

              void closedInFinally() {
                Arena arena = Arena.ofConfined();
                try {
                  arena.allocate(100);
                } finally {
                  arena.close();
                }
              }

              @MustBeClosed
              Arena returnsMustBeClosed() {
                return Arena.ofConfined();
              }

              void autoArenaDoesNotRequireClosing() {
                Arena arena = Arena.ofAuto();
              }

              void globalArenaDoesNotRequireClosing() {
                Arena arena = Arena.global();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void arenaRefactoring() {
    assume().that(Runtime.version().feature()).isAtLeast(22);
    refactoringHelper
        .addInputLines(
            "Test.java",
            """
            import java.lang.foreign.Arena;
            import java.lang.foreign.MemorySegment;

            class Test {
              void statement() {
                Arena.ofConfined();
              }

              void variable() {
                Arena arena = Arena.ofConfined();
              }

              void varDeclaration() {
                var arena = Arena.ofShared();
              }

              void subexpression() {
                MemorySegment segment = Arena.ofConfined().allocate(100);
              }

              Arena unannotatedReturn() {
                return Arena.ofConfined();
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import com.google.errorprone.annotations.MustBeClosed;
            import java.lang.foreign.Arena;
            import java.lang.foreign.MemorySegment;

            class Test {
              void statement() {
                try (var arena = Arena.ofConfined()) {}
              }

              void variable() {
                try (Arena arena = Arena.ofConfined()) {}
              }

              void varDeclaration() {
                try (var arena = Arena.ofShared()) {}
              }

              void subexpression() {
                MemorySegment segment;
                try (var arena = Arena.ofConfined()) {
                  segment = arena.allocate(100);
                }
              }

              @MustBeClosed
              Arena unannotatedReturn() {
                return Arena.ofConfined();
              }
            }
            """)
        .doTest();
  }
}

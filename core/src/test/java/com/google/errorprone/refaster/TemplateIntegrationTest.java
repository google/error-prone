/*
 * Copyright 2014 The Error Prone Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.google.errorprone.refaster;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assert_;
import static com.google.testing.compile.JavaFileObjects.forResource;
import static com.google.testing.compile.JavaFileObjects.forSourceString;
import static com.google.testing.compile.JavaSourceSubjectFactory.javaSource;
import static org.junit.Assert.assertThrows;

import com.google.common.collect.FluentIterable;
import com.google.common.collect.Iterables;
import com.google.errorprone.CodeTransformer;
import com.google.errorprone.matchers.Description;
import com.google.googlejavaformat.java.Formatter;
import com.google.googlejavaformat.java.FormatterException;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.util.TreePath;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import javax.tools.JavaFileObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

/// Tests for Refaster templates.
///
/// @author lowasser@google.com (Louis Wasserman)
@RunWith(JUnit4.class)
public class TemplateIntegrationTest extends CompilerBasedTest {
  private CodeTransformer extractRefasterRule(JavaFileObject object) {
    compile(object);
    ClassTree classTree =
        Iterables.getOnlyElement(
            FluentIterable.from(compilationUnits)
                .transformAndConcat((CompilationUnitTree input) -> {
                  return input.getTypeDecls();
                })
                .filter(ClassTree.class));
    return Iterables.getOnlyElement(RefasterRuleBuilderScanner.extractRules(classTree, context));
  }

  private static void expectTransforms(
      CodeTransformer transformer, JavaFileObject input, JavaFileObject expectedOutput)
      throws IOException {
    JavaFileObject transformedInput =
        CodeTransformerTestHelper.create(transformer).transform(input);

    // TODO(lowasser): modify compile-testing to enable direct tree comparison
    assert_().about(javaSource()).that(transformedInput).compilesWithoutError();
    String expectedSource = expectedOutput.getCharContent(false).toString();
    String actualSource = transformedInput.getCharContent(false).toString();
    assertThat(formatSource(actualSource)).isEqualTo(formatSource(expectedSource));
  }

  private static String formatSource(String source) {
    try {
      return new Formatter().formatSource(source);
    } catch (FormatterException e) {
      throw new AssertionError("Failed to format source", e);
    }
  }

  private static final String TEMPLATE_DIR = "com/google/errorprone/refaster/testdata/template";
  private static final String INPUT_DIR = "com/google/errorprone/refaster/testdata/input";
  private static final String OUTPUT_DIR = "com/google/errorprone/refaster/testdata/output";

  private void runTest(String testName) throws IOException {
    CodeTransformer transformer =
        extractRefasterRule(forResource(String.format("%s/%s.java", TEMPLATE_DIR, testName)));

    JavaFileObject input = forResource(String.format("%s/%sExample.java", INPUT_DIR, testName));
    JavaFileObject output = forResource(String.format("%s/%sExample.java", OUTPUT_DIR, testName));
    expectTransforms(transformer, input, output);
  }

  @Test
  public void keyBindingError() {
    IllegalArgumentException failure =
        assertThrows(IllegalArgumentException.class, () -> runTest("KeyBindingErrorTemplate"));
    assertThat(failure)
        .hasMessageThat()
        .matches(
            "@AfterTemplate of .*\\.KeyBindingErrorTemplate defines arguments that are not present"
                + " in all @BeforeTemplate methods: \\[b, c\\]");
  }

  @Test
  public void binary() throws IOException {
    runTest("BinaryTemplate");
  }

  @Test
  public void parenthesesOptional() throws IOException {
    runTest("ParenthesesOptionalTemplate");
  }

  @Test
  public void multipleReferencesToIdentifier() throws IOException {
    runTest("MultipleReferencesToIdentifierTemplate");
  }

  @Test
  public void methodInvocation() throws IOException {
    runTest("MethodInvocationTemplate");
  }

  @Test
  public void explicitTypesPreserved() throws IOException {
    runTest("ExplicitTypesPreservedTemplate");
  }

  @Test
  public void implicitTypesInlined() throws IOException {
    runTest("ImplicitTypesInlinedTemplate");
  }

  @Test
  public void autoboxing() throws IOException {
    runTest("AutoboxingTemplate");
  }

  @Test
  public void array() throws IOException {
    runTest("ArrayTemplate");
  }

  @Test
  public void precedenceSensitive() throws IOException {
    runTest("PrecedenceSensitiveTemplate");
  }

  @Test
  public void staticField() throws IOException {
    runTest("StaticFieldTemplate");
  }

  @Test
  public void isInstance() throws IOException {
    runTest("IsInstanceTemplate");
  }

  @Test
  public void anyOf() throws IOException {
    runTest("AnyOfTemplate");
  }

  @Test
  public void repeated() throws IOException {
    runTest("VarargTemplate");
  }

  @Test
  public void ifTemplate() throws IOException {
    runTest("IfTemplate");
  }

  @Test
  public void expressionForbidsAllowCodeBetweenLines() throws IOException {
    IllegalArgumentException ex =
        assertThrows(
            IllegalArgumentException.class,
            () -> runTest("ExpressionForbidsAllowCodeBetweenLinesTemplate"));
    assertThat(ex).hasMessageThat().contains("@AllowCodeBetweenLines");
    assertThat(ex).hasMessageThat().contains("expression templates");
  }

  @Test
  public void variableDecl() throws IOException {
    runTest("VariableDeclTemplate");
  }

  @Test
  public void inferredThis() throws IOException {
    runTest("InferredThisTemplate");
  }

  @Test
  public void twoLinesToOne() throws IOException {
    runTest("TwoLinesToOneTemplate");
  }

  @Test
  public void oneLineToTwo() throws IOException {
    runTest("OneLineToTwoTemplate");
  }

  @Test
  public void tryCatch() throws IOException {
    runTest("TryTemplate");
  }

  @Test
  public void tryMultiCatch() throws IOException {
    runTest("TryMultiCatchTemplate");
  }

  @Test
  public void wildcard() throws IOException {
    runTest("WildcardTemplate");
  }

  @Test
  public void freeIdentWildcardCapture() throws IOException {
    runTest("WildcardUnificationTemplate");
  }

  @Test
  public void labeledStatements() throws IOException {
    runTest("LabelTemplate");
  }

  @Test
  public void expressionPlaceholder() throws IOException {
    runTest("PlaceholderTemplate");
  }

  @Test
  public void expressionPlaceholderAllowsIdentity() throws IOException {
    runTest("PlaceholderAllowsIdentityTemplate");
  }

  @Test
  public void voidExpressionPlaceholder() throws IOException {
    runTest("VoidExpressionPlaceholderTemplate");
  }

  @Test
  public void blockPlaceholder() throws IOException {
    runTest("BlockPlaceholderTemplate");
  }

  @Test
  public void genericPlaceholder() throws IOException {
    runTest("GenericPlaceholderTemplate");
  }

  @Test
  public void mayOptionallyUse() throws IOException {
    runTest("MayOptionallyUseTemplate");
  }

  @Test
  public void comparisonChain() throws IOException {
    runTest("ComparisonChainTemplate");
  }

  @Test
  public void multibound() throws IOException {
    runTest("MultiBoundTemplate");
  }

  @Test
  public void topLevel() throws IOException {
    runTest("TopLevelTemplate");
  }

  @Test
  public void diamond() throws IOException {
    runTest("DiamondTemplate");
  }

  @Test
  public void anonymousClass() throws IOException {
    runTest("AnonymousClassTemplate");
  }

  @Test
  public void returnPlaceholder() throws IOException {
    runTest("ReturnPlaceholderTemplate");
  }

  @Test
  public void literal() throws IOException {
    runTest("LiteralTemplate");
  }

  @Test
  public void importClassDirectly() throws IOException {
    runTest("ImportClassDirectlyTemplate");
  }

  @Test
  public void assertions() throws IOException {
    runTest("AssertTemplate");
  }

  @Test
  public void samePackageImports() throws IOException {
    runTest("SamePackageImportsTemplate");
  }

  @Test
  public void shadowedImport() throws IOException {
    runTest("ShadowedImportTemplate");
  }

  @Test
  public void shadowedJavaLangImport() throws IOException {
    runTest("ShadowedJavaLangImportTemplate");
  }

  @Test
  public void shadowedNestedImport() throws IOException {
    runTest("ShadowedNestedImportTemplate");
  }

  @Test
  public void shadowedImportClassDirectly() throws IOException {
    runTest("ShadowedImportClassDirectlyTemplate");
  }

  @Test
  public void importClassDirectlyConflict() throws IOException {
    runTest("ImportClassDirectlyConflictTemplate");
  }

  @Test
  public void shadowedImportSiblingTopLevelClass() throws IOException {
    CodeTransformer transformer =
        extractRefasterRule(
            forResource(String.format("%s/ShadowedImportTemplate.java", TEMPLATE_DIR)));
    JavaFileObject input =
        forSourceString(
            "Example",
            """
            import com.google.common.collect.Lists;
            import java.util.List;

            class Example {
              List<String> example() {
                return Lists.newArrayList();
              }

              List<String> unrelated() {
                return Lists.newLinkedList();
              }
            }

            class ArrayList<E> extends java.util.ArrayList<E> {}
            """);
    JavaFileObject expectedOutput =
        forSourceString(
            "Example",
            """
            import com.google.common.collect.Lists;
            import java.util.List;

            class Example {
              List<String> example() {
                return new java.util.ArrayList<>();
              }

              List<String> unrelated() {
                return Lists.newLinkedList();
              }
            }

            class ArrayList<E> extends java.util.ArrayList<E> {}
            """);
    expectTransforms(transformer, input, expectedOutput);
  }

  @Test
  public void shadowedImportTopLevelClassInSameFile() throws IOException {
    CodeTransformer transformer =
        extractRefasterRule(
            forResource(String.format("%s/ShadowedImportTemplate.java", TEMPLATE_DIR)));
    JavaFileObject input =
        forSourceString(
            "ArrayList",
            """
            import com.google.common.collect.Lists;
            import java.util.List;

            class ArrayList<E> extends java.util.ArrayList<E> {
              List<String> example() {
                return Lists.newArrayList();
              }

              List<String> unrelated() {
                return Lists.newLinkedList();
              }
            }
            """);
    JavaFileObject expectedOutput =
        forSourceString(
            "ArrayList",
            """
            import com.google.common.collect.Lists;
            import java.util.List;

            class ArrayList<E> extends java.util.ArrayList<E> {
              List<String> example() {
                return new java.util.ArrayList<>();
              }

              List<String> unrelated() {
                return Lists.newLinkedList();
              }
            }
            """);
    expectTransforms(transformer, input, expectedOutput);
  }

  @Test
  public void ifFallthrough() throws IOException {
    runTest("IfFallthroughTemplate");
  }

  @Test
  public void emitCommentBefore() throws IOException {
    runTest("EmitCommentBeforeTemplate");
  }

  @Test
  public void emitComment() throws IOException {
    runTest("EmitCommentTemplate");
  }

  @Test
  public void nestedClass() throws IOException {
    runTest("NestedClassTemplate");
  }

  @Test
  public void inferLambdaType() throws IOException {
    runTest("InferLambdaType");
  }

  @Test
  public void lambdaImplicitType() throws IOException {
    runTest("LambdaImplicitType");
  }

  @Test
  public void inferLambdaBodyType() throws IOException {
    runTest("InferLambdaBodyType");
  }

  @Test
  public void asVarargs() throws IOException {
    runTest("AsVarargsTemplate");
  }

  @Test
  public void placeholderAllowedVars() throws IOException {
    runTest("PlaceholderAllowedVarsTemplate");
  }

  @Test
  public void unnecessaryLambdaParens() throws IOException {
    runTest("UnnecessaryLambdaParens");
  }

  @Test
  public void nonJdkType() throws IOException {
    runTest("NonJdkTypeTemplate");
  }

  @Test
  public void staticImportClassToken() throws IOException {
    runTest("StaticImportClassTokenTemplate");
  }

  @Test
  public void suppressWarnings() throws IOException {
    runTest("SuppressWarningsTemplate");
  }

  @Test
  public void typeArgumentsMethodInvocation() throws IOException {
    runTest("TypeArgumentsMethodInvocationTemplate");
  }

  @Test
  public void memberSelectAndMethodParameterDisambiguation() throws IOException {
    runTest("MemberSelectAndMethodParameterDisambiguationTemplate");
  }

  @Test
  public void unqualifiedMethod() throws IOException {
    runTest("UnqualifiedMethodTemplate");
  }

  @Test
  public void placeholderWithMatchesReceivesType() throws IOException {
    CodeTransformer transformer =
        extractRefasterRule(
            forSourceString(
                "PlaceholderWithMatchesTemplate",
                """
                import com.google.errorprone.refaster.IsIntMatcher;
                import com.google.errorprone.refaster.annotation.AfterTemplate;
                import com.google.errorprone.refaster.annotation.BeforeTemplate;
                import com.google.errorprone.refaster.annotation.Matches;
                import com.google.errorprone.refaster.annotation.Placeholder;

                abstract class PlaceholderWithMatchesTemplate<T> {
                  @Placeholder
                  @Matches(IsIntMatcher.class)
                  abstract int getInt(T t);

                  @BeforeTemplate
                  int before(T t) {
                    return getInt(t) * 1;
                  }

                  @AfterTemplate
                  int after(T t) {
                    return getInt(t);
                  }
                }
                """));

    JavaFileObject input =
        forSourceString(
            "Example",
            """
            class Example {
              int intField;
              double doubleField;

              void test(Example ex) {
                int a = ex.intField * 1;
                double b = ex.doubleField * 1;
              }
            }
            """);

    JavaFileObject expectedOutput =
        forSourceString(
            "Example",
            """
            class Example {
              int intField;
              double doubleField;

              void test(Example ex) {
                int a = ex.intField;
                double b = ex.doubleField * 1;
              }
            }
            """);

    expectTransforms(transformer, input, expectedOutput);
  }

  @Test
  public void applyToSubtreeChecksEnclosingClass() {
    JavaFileObject template =
        forResource(String.format("%s/SuppressWarningsTemplate.java", TEMPLATE_DIR));
    CodeTransformer transformer = extractRefasterRule(template);

    List<Description> descriptions = new ArrayList<>();
    transformer.apply(
        TreePath.getPath(compilationUnits.getFirst(), getMethodDeclaration("abs")),
        context,
        descriptions::add);
    assertThat(descriptions).isEmpty();

    compile(forResource(String.format("%s/SuppressWarningsTemplateExample.java", INPUT_DIR)));
    transformer.apply(
        TreePath.getPath(compilationUnits.getFirst(), getMethodDeclaration("abs2")),
        context,
        descriptions::add);
    assertThat(descriptions).isEmpty();

    transformer.apply(
        TreePath.getPath(compilationUnits.getFirst(), getMethodDeclaration("abs4")),
        context,
        descriptions::add);
    assertThat(descriptions).hasSize(1);
  }

  @Test
  public void classCastInStatementContext() throws IOException {
    CodeTransformer transformer =
        extractRefasterRule(
            forSourceString(
                "ClassCastTemplate",
                """
                import com.google.errorprone.refaster.annotation.AfterTemplate;
                import com.google.errorprone.refaster.annotation.BeforeTemplate;

                public class ClassCastTemplate<T> {
                  @BeforeTemplate
                  T before(Class<T> clazz, Object o) {
                    return clazz.cast(o);
                  }

                  @AfterTemplate
                  @SuppressWarnings("unchecked")
                  T after(Object o) {
                    return (T) o;
                  }
                }
                """));

    JavaFileObject input =
        forSourceString(
            "Example",
            """
            class Example {
              void test(Object o) {
                // TODO(b/583897256): Do not rewrite clazz.cast(o) to (T) o in statement context.
                String.class.cast(o);
              }
            }
            """);

    JavaFileObject transformedInput =
        CodeTransformerTestHelper.create(transformer).transform(input);

    assertThat(transformedInput.getCharContent(false).toString())
        .isEqualTo(
            """
            class Example {
              void test(Object o) {
                // TODO(b/583897256): Do not rewrite clazz.cast(o) to (T) o in statement context.
                (String)o;
              }
            }
            """);
  }

  @Test
  public void clazz() throws IOException {
    CodeTransformer transformer =
        extractRefasterRule(
            forSourceString(
                "IsInstanceToClazzTemplate",
                """
                import com.google.errorprone.refaster.Refaster;
                import com.google.errorprone.refaster.annotation.AfterTemplate;
                import com.google.errorprone.refaster.annotation.BeforeTemplate;

                class IsInstanceToClazzTemplate<T> {
                  @BeforeTemplate
                  boolean before(Object o) {
                    return Refaster.<T>isInstance(o);
                  }

                  @AfterTemplate
                  boolean after(Object o) {
                    return Refaster.<T>clazz().isInstance(o);
                  }
                }
                """));

    JavaFileObject input =
        forSourceString(
            "Example",
            """
            import java.util.List;
            import java.util.Map;

            class Example<U> {
              class Inner {}

              boolean test(Object o) {
                return o instanceof String
                    || o instanceof List<?>
                    || o instanceof Map.Entry<?, ?>
                    || o instanceof Example<?>.Inner
                    || o instanceof List<?>[];
              }
            }
            """);
    // TODO(b/583393246): Emit compilable output for generic types (e.g., by stripping type
    // arguments from .class literals, or by not rewriting at all) and use expectTransforms
    // (currently the transformed output fails to compile).
    JavaFileObject expectedOutput =
        forSourceString(
            "Example",
            """
            import java.util.List;
            import java.util.Map;

            class Example<U> {
              class Inner {}

              boolean test(Object o) {
                return String.class.isInstance(o)
                    || List<?>.class.isInstance(o)
                    || Map.Entry<?, ?>.class.isInstance(o)
                    || Example<?>.Inner.class.isInstance(o)
                    || List<?>[].class.isInstance(o);
              }
            }
            """);
    JavaFileObject transformedInput =
        CodeTransformerTestHelper.create(transformer).transform(input);
    assertThat(transformedInput.getCharContent(false).toString())
        .isEqualTo(expectedOutput.getCharContent(false).toString());
  }

  @Test
  public void receiverPrecedence() throws IOException {
    CodeTransformer transformer =
        extractRefasterRule(
            forSourceString(
                "StringFormatTemplate",
                """
                import com.google.errorprone.refaster.annotation.AfterTemplate;
                import com.google.errorprone.refaster.annotation.BeforeTemplate;
                import com.google.errorprone.refaster.annotation.Repeated;

                public class StringFormatTemplate {
                  @BeforeTemplate
                  String before(String format, @Repeated Object more) {
                    return String.format(format, more);
                  }

                  @AfterTemplate
                  String after(String format, @Repeated Object more) {
                    return format.formatted(more);
                  }
                }
                """));

    JavaFileObject input =
        forSourceString(
            "Example",
            """
            class Example {
              String field = "%s";

              String getFormat() {
                return "%s";
              }

              void test(String a, String b, Object o, boolean cond, int n, String[] arr) {
                System.out.println(String.format("%s " + "another string", "test"));
                System.out.println(String.format(a + "%s " + "another string", "test"));
                System.out.println(String.format(a + b, "test"));
                System.out.println(String.format(cond ? "%s" : "%S", "test"));
                System.out.println(String.format((String) o, "test"));
                System.out.println(String.format(a = "%s", "test"));
                System.out.println(String.format(switch (n) { default -> "%s"; }, "test"));
                System.out.println(String.format("%s + %s", "a", "b"));
                System.out.println(String.format((a + b), "test"));
                System.out.println(String.format(a, "test"));
                System.out.println(String.format(this.field, "test"));
                System.out.println(String.format(getFormat(), "test"));
                System.out.println(String.format(arr[0], "test"));
                System.out.println(String.format(new String("%s"), "test"));
              }
            }
            """);

    JavaFileObject expectedOutput =
        forSourceString(
            "Example",
            """
            class Example {
              String field = "%s";

              String getFormat() {
                return "%s";
              }

              void test(String a, String b, Object o, boolean cond, int n, String[] arr) {
                System.out.println(("%s " + "another string").formatted("test"));
                System.out.println((a + "%s " + "another string").formatted("test"));
                System.out.println((a + b).formatted("test"));
                System.out.println((cond ? "%s" : "%S").formatted("test"));
                System.out.println(((String) o).formatted("test"));
                System.out.println((a = "%s").formatted("test"));
                System.out.println((switch (n) { default -> "%s"; }).formatted("test"));
                System.out.println("%s + %s".formatted("a", "b"));
                System.out.println((a + b).formatted("test"));
                System.out.println(a.formatted("test"));
                System.out.println(this.field.formatted("test"));
                System.out.println(getFormat().formatted("test"));
                System.out.println(arr[0].formatted("test"));
                System.out.println(new String("%s").formatted("test"));
              }
            }
            """);

    expectTransforms(transformer, input, expectedOutput);
  }

  @Test
  public void postfixIncrementAsReceiver() throws IOException {
    CodeTransformer transformer =
        extractRefasterRule(
            forSourceString(
                "ToStringTemplate",
                """
                import com.google.errorprone.refaster.annotation.AfterTemplate;
                import com.google.errorprone.refaster.annotation.BeforeTemplate;

                public class ToStringTemplate {
                  @BeforeTemplate
                  String before(Integer i) {
                    return String.valueOf(i);
                  }

                  @AfterTemplate
                  String after(Integer i) {
                    return i.toString();
                  }
                }
                """));

    JavaFileObject input =
        forSourceString(
            "Example",
            """
            class Example {
              String test(Integer i) {
                return String.valueOf(i++);
              }
            }
            """);

    JavaFileObject expectedOutput =
        forSourceString(
            "Example",
            """
            class Example {
              String test(Integer i) {
                return (i++).toString();
              }
            }
            """);

    expectTransforms(transformer, input, expectedOutput);
  }

  @Test
  public void boundExpressionPrecedenceInOperatorsAndCasts() throws IOException {
    CodeTransformer transformer =
        extractRefasterRule(
            forSourceString(
                "OperatorPrecedenceTemplate",
                """
                import com.google.errorprone.refaster.annotation.AfterTemplate;
                import com.google.errorprone.refaster.annotation.BeforeTemplate;

                public class OperatorPrecedenceTemplate {
                  @BeforeTemplate
                  int before(int a, int b) {
                    return Math.multiplyExact(a, b);
                  }

                  @AfterTemplate
                  int after(int a, int b) {
                    return a * b;
                  }
                }
                """));

    JavaFileObject input =
        forSourceString(
            "Example",
            """
            class Example {
              void test(int a, int b, int c) {
                int r1 = Math.multiplyExact(a + b, c);
                int r2 = Math.multiplyExact(a, b + c);
                int r3 = Math.multiplyExact(a * b, c);
                int r4 = Math.multiplyExact(a, b * c);
                int r5 = Math.multiplyExact(a = b, c);
              }
            }
            """);

    JavaFileObject expectedOutput =
        forSourceString(
            "Example",
            """
            class Example {
              void test(int a, int b, int c) {
                int r1 = (a + b) * c;
                int r2 = a * (b + c);
                int r3 = a * b * c;
                int r4 = a * (b * c);
                int r5 = (a = b) * c;
              }
            }
            """);

    expectTransforms(transformer, input, expectedOutput);
  }

  @Test
  public void boundExpressionPrecedenceInUnaryAndReferenceCast() throws IOException {
    CodeTransformer negTransformer =
        extractRefasterRule(
            forSourceString(
                "NegateTemplate",
                """
                import com.google.errorprone.refaster.annotation.AfterTemplate;
                import com.google.errorprone.refaster.annotation.BeforeTemplate;

                public class NegateTemplate {
                  @BeforeTemplate
                  int before(int x) {
                    return Math.negateExact(x);
                  }

                  @AfterTemplate
                  int after(int x) {
                    return -x;
                  }
                }
                """));

    expectTransforms(
        negTransformer,
        forSourceString(
            "Example",
            """
            class Example {
              void test(int x, int y) {
                int a = Math.negateExact(x + y);
                int b = Math.negateExact(-5);
                int c = Math.negateExact(-x);
                int d = Math.negateExact(--x);
                int e = Math.negateExact(x);
              }
            }
            """),
        forSourceString(
            "Example",
            """
            class Example {
              void test(int x, int y) {
                int a = -(x + y);
                int b = -(-5);
                int c = -(-x);
                int d = -(--x);
                int e = -x;
              }
            }
            """));

    CodeTransformer castTransformer =
        extractRefasterRule(
            forSourceString(
                "CastTemplate",
                """
                import com.google.errorprone.refaster.annotation.AfterTemplate;
                import com.google.errorprone.refaster.annotation.BeforeTemplate;

                public class CastTemplate {
                  @BeforeTemplate
                  Object before(int x) {
                    return Integer.valueOf(x);
                  }

                  @AfterTemplate
                  Object after(int x) {
                    return (Object) x;
                  }
                }
                """));

    expectTransforms(
        castTransformer,
        forSourceString(
            "Example",
            """
            class Example {
              void test(int x, int y) {
                Object a = Integer.valueOf(x + y);
                Object b = Integer.valueOf(-5);
                Object c = Integer.valueOf(-x);
                Object d = Integer.valueOf(+x);
                Object e = Integer.valueOf(++x);
                Object f = Integer.valueOf(0x80000000);
                Object g = Integer.valueOf(x);
                String s = Integer.valueOf(-x).toString();
              }
            }
            """),
        forSourceString(
            "Example",
            """
            class Example {
              void test(int x, int y) {
                Object a = (Object) (x + y);
                Object b = (Object) (-5);
                Object c = (Object) (-x);
                Object d = (Object) (+x);
                Object e = (Object) (++x);
                Object f = (Object) 0x80000000;
                Object g = (Object) x;
                String s = ((Object) (-x)).toString();
              }
            }
            """));
  }

  @Test
  public void memberReferenceAndGenericCallReceiverPrecedence() throws IOException {
    CodeTransformer refTransformer =
        extractRefasterRule(
            forSourceString(
                "MemberRefTemplate",
                """
                import com.google.errorprone.refaster.annotation.AfterTemplate;
                import com.google.errorprone.refaster.annotation.BeforeTemplate;
                import java.util.function.Predicate;

                public class MemberRefTemplate {
                  @BeforeTemplate
                  Predicate<Object> before(String s) {
                    return Predicate.isEqual(s);
                  }

                  @AfterTemplate
                  Predicate<Object> after(String s) {
                    return s::equals;
                  }
                }
                """));

    expectTransforms(
        refTransformer,
        forSourceString(
            "Example",
            """
            import java.util.function.Predicate;

            class Example {
              void test(String a, String b) {
                Predicate<Object> p1 = Predicate.isEqual("a" + "b");
                Predicate<Object> p2 = Predicate.isEqual(a + b);
                Predicate<Object> p3 = Predicate.isEqual(a);
              }
            }
            """),
        forSourceString(
            "Example",
            """
            import java.util.function.Predicate;

            class Example {
              void test(String a, String b) {
                Predicate<Object> p1 = ("a" + "b")::equals;
                Predicate<Object> p2 = (a + b)::equals;
                Predicate<Object> p3 = a::equals;
              }
            }
            """));

    CodeTransformer genericCallTransformer =
        extractRefasterRule(
            forSourceString(
                "GenericCallTemplate",
                """
                import com.google.errorprone.refaster.annotation.AfterTemplate;
                import com.google.errorprone.refaster.annotation.BeforeTemplate;
                import java.util.Objects;
                import java.util.Optional;
                import java.util.function.Function;

                public class GenericCallTemplate {
                  @BeforeTemplate
                  <U> Optional<U> before(Optional<String> opt, Function<String, U> fn) {
                    return Objects.requireNonNull(opt).map(fn);
                  }

                  @AfterTemplate
                  <U> Optional<U> after(Optional<String> opt, Function<String, U> fn) {
                    return opt.<U>map(fn);
                  }
                }
                """));

    expectTransforms(
        genericCallTransformer,
        forSourceString(
            "Example",
            """
            import java.util.Objects;
            import java.util.Optional;
            import java.util.function.Function;

            class Example {
              Optional<Integer> test(
                  boolean cond, Optional<String> a, Optional<String> b, Function<String, Integer> fn) {
                return Objects.requireNonNull(cond ? a : b).map(fn);
              }
            }
            """),
        forSourceString(
            "Example",
            """
            import java.util.Objects;
            import java.util.Optional;
            import java.util.function.Function;

            class Example {
              Optional<Integer> test(
                  boolean cond, Optional<String> a, Optional<String> b, Function<String, Integer> fn) {
                return (cond ? a : b).<Integer>map(fn);
              }
            }
            """));
  }

  @Test
  public void bareFreeVariableAfterTemplatePreservesOuterPrecedence() throws IOException {
    CodeTransformer transformer =
        extractRefasterRule(
            forSourceString(
                "IdentityTemplate",
                """
                import com.google.errorprone.refaster.annotation.AfterTemplate;
                import com.google.errorprone.refaster.annotation.BeforeTemplate;

                public class IdentityTemplate {
                  @BeforeTemplate
                  String before(String s) {
                    return String.valueOf(s);
                  }

                  @AfterTemplate
                  String after(String s) {
                    return s;
                  }
                }
                """));

    expectTransforms(
        transformer,
        forSourceString(
            "Example",
            """
            import java.util.function.IntSupplier;

            class Example {
              void test(String a, String b) {
                int len1 = String.valueOf("a" + "b").length();
                int len2 = String.valueOf(a + "b" + "c").length();
                int len3 = String.valueOf(a + b).length();
                int len4 = String.valueOf(a).length();
                IntSupplier sup = String.valueOf(a + b)::length;
                String s = String.valueOf(a + b);
              }
            }
            """),
        forSourceString(
            "Example",
            """
            import java.util.function.IntSupplier;

            class Example {
              void test(String a, String b) {
                int len1 = ("a" + "b").length();
                int len2 = (a + "b" + "c").length();
                int len3 = (a + b).length();
                int len4 = a.length();
                IntSupplier sup = (a + b)::length;
                String s = a + b;
              }
            }
            """));
  }

  @Test
  public void lambdaInCastNotOverParenthesized() throws IOException {
    CodeTransformer transformer =
        extractRefasterRule(
            forSourceString(
                "LambdaCastTemplate",
                """
                import com.google.errorprone.refaster.annotation.AfterTemplate;
                import com.google.errorprone.refaster.annotation.BeforeTemplate;
                import java.util.Objects;

                public class LambdaCastTemplate {
                  @BeforeTemplate
                  Object before(Runnable r) {
                    return Objects.requireNonNull(r);
                  }

                  @AfterTemplate
                  Object after(Runnable r) {
                    return (Runnable) r;
                  }
                }
                """));

    expectTransforms(
        transformer,
        forSourceString(
            "Example",
            """
            import java.util.Objects;

            class Example {
              Object test() {
                return Objects.<Runnable>requireNonNull(() -> {});
              }
            }
            """),
        forSourceString(
            "Example",
            """
            import java.util.Objects;

            class Example {
              Object test() {
                return (Runnable) () -> {};
              }
            }
            """));
  }

  @Test
  public void enclosingUnaryAndReferenceCastParenthesizeLeadingSign() throws IOException {
    CodeTransformer negTransformer =
        extractRefasterRule(
            forSourceString(
                "NegateTemplate",
                """
                import com.google.errorprone.refaster.annotation.AfterTemplate;
                import com.google.errorprone.refaster.annotation.BeforeTemplate;

                public class NegateTemplate {
                  @BeforeTemplate
                  int before(int x) {
                    return Math.negateExact(x);
                  }

                  @AfterTemplate
                  int after(int x) {
                    return -x;
                  }
                }
                """));

    expectTransforms(
        negTransformer,
        forSourceString(
            "Example",
            """
            class Example {
              void test(int x, int y) {
                int a = -Math.negateExact(x);
                Object b = (Object) Math.negateExact(x);
                int c = (int) Math.negateExact(x);
                int d = y-Math.negateExact(x);
                int e = y - Math.negateExact(x);
              }
            }
            """),
        forSourceString(
            "Example",
            """
            class Example {
              void test(int x, int y) {
                int a = -(-x);
                Object b = (Object) (-x);
                int c = (int) -x;
                int d = y - (-x);
                int e = y - -x;
              }
            }
            """));

    CodeTransformer identityTransformer =
        extractRefasterRule(
            forSourceString(
                "IntIdentityTemplate",
                """
                import com.google.errorprone.refaster.annotation.AfterTemplate;
                import com.google.errorprone.refaster.annotation.BeforeTemplate;

                public class IntIdentityTemplate {
                  @BeforeTemplate
                  int before(int x) {
                    return Integer.valueOf(x);
                  }

                  @AfterTemplate
                  int after(int x) {
                    return x;
                  }
                }
                """));

    expectTransforms(
        identityTransformer,
        forSourceString(
            "Example",
            """
            class Example {
              void test(int x, int y) {
                int a = -Integer.valueOf(-5);
                Object b = (Object) Integer.valueOf(-5);
                Object c = (Object) Integer.valueOf(++x);
                Object d = (Object) Integer.valueOf(x + y);
                int e = (int) Integer.valueOf(-5);
                int f = +Integer.valueOf(+x);
                int g = y+Integer.valueOf(+x);
                int h = y+Integer.valueOf(++x);
                int i = y + Integer.valueOf(+x);
              }
            }
            """),
        forSourceString(
            "Example",
            """
            class Example {
              void test(int x, int y) {
                int a = -(-5);
                Object b = (Object) (-5);
                Object c = (Object) (++x);
                Object d = (Object) (x + y);
                int e = (int) -5;
                int f = +(+x);
                int g = y + (+x);
                int h = y + (++x);
                int i = y + +x;
              }
            }
            """));
  }

  @Test
  public void qualifiedNewClassEnclosingPrecedence() throws IOException {
    CodeTransformer templateNewClass =
        extractRefasterRule(
            forSourceString(
                "QualifiedNewClassTemplate",
                """
                import com.google.errorprone.refaster.annotation.AfterTemplate;
                import com.google.errorprone.refaster.annotation.BeforeTemplate;
                import java.util.Objects;
                import java.util.concurrent.locks.AbstractQueuedSynchronizer;

                public class QualifiedNewClassTemplate {
                  @BeforeTemplate
                  AbstractQueuedSynchronizer.ConditionObject before(AbstractQueuedSynchronizer sync) {
                    return Objects.requireNonNull(sync).new ConditionObject();
                  }

                  @AfterTemplate
                  AbstractQueuedSynchronizer.ConditionObject after(AbstractQueuedSynchronizer sync) {
                    return sync.new ConditionObject();
                  }
                }
                """));

    expectTransforms(
        templateNewClass,
        forSourceString(
            "Example",
            """
            import java.util.Objects;
            import java.util.concurrent.locks.AbstractQueuedSynchronizer;
            import java.util.concurrent.locks.AbstractQueuedSynchronizer.ConditionObject;

            class Example {
              ConditionObject test(
                  boolean cond, AbstractQueuedSynchronizer a, AbstractQueuedSynchronizer b) {
                return Objects.requireNonNull(cond ? a : b).new ConditionObject();
              }
            }
            """),
        forSourceString(
            "Example",
            """
            import java.util.Objects;
            import java.util.concurrent.locks.AbstractQueuedSynchronizer;
            import java.util.concurrent.locks.AbstractQueuedSynchronizer.ConditionObject;

            class Example {
              ConditionObject test(
                  boolean cond, AbstractQueuedSynchronizer a, AbstractQueuedSynchronizer b) {
                return (cond ? a : b).new ConditionObject();
              }
            }
            """));

    CodeTransformer enclosingNewClass =
        extractRefasterRule(
            forSourceString(
                "UnwrapRequireNonNullTemplate",
                """
                import com.google.errorprone.refaster.annotation.AfterTemplate;
                import com.google.errorprone.refaster.annotation.BeforeTemplate;
                import java.util.Objects;
                import java.util.concurrent.locks.AbstractQueuedSynchronizer;

                public class UnwrapRequireNonNullTemplate {
                  @BeforeTemplate
                  AbstractQueuedSynchronizer before(AbstractQueuedSynchronizer sync) {
                    return Objects.requireNonNull(sync);
                  }

                  @AfterTemplate
                  AbstractQueuedSynchronizer after(AbstractQueuedSynchronizer sync) {
                    return sync;
                  }
                }
                """));

    expectTransforms(
        enclosingNewClass,
        forSourceString(
            "Example",
            """
            import java.util.Objects;
            import java.util.concurrent.locks.AbstractQueuedSynchronizer;

            class Example {
              AbstractQueuedSynchronizer.ConditionObject test(
                  boolean cond, AbstractQueuedSynchronizer a, AbstractQueuedSynchronizer b) {
                return Objects.requireNonNull(cond ? a : b).new ConditionObject();
              }
            }
            """),
        forSourceString(
            "Example",
            """
            import java.util.Objects;
            import java.util.concurrent.locks.AbstractQueuedSynchronizer;

            class Example {
              AbstractQueuedSynchronizer.ConditionObject test(
                  boolean cond, AbstractQueuedSynchronizer a, AbstractQueuedSynchronizer b) {
                return (cond ? a : b).new ConditionObject();
              }
            }
            """));
  }

  @Test
  public void typeVariableBoundReferencesCapturedType() throws IOException {
    CodeTransformer transformer =
        extractRefasterRule(
            forSourceString(
                "ListIsEmptyTemplate",
                """
                import com.google.errorprone.refaster.annotation.AfterTemplate;
                import com.google.errorprone.refaster.annotation.BeforeTemplate;
                import java.util.List;

                public class ListIsEmptyTemplate<E, L extends List<E>> {
                  @BeforeTemplate
                  boolean before(L list) {
                    return list.size() == 0;
                  }

                  @AfterTemplate
                  boolean after(L list) {
                    return list.isEmpty();
                  }
                }
                """));

    expectTransforms(
        transformer,
        forSourceString(
            "Example",
            """
            import java.util.List;

            class Example {
              boolean test(List<?> list) {
                return list.size() == 0;
              }
            }
            """),
        forSourceString(
            "Example",
            """
            import java.util.List;

            class Example {
              boolean test(List<?> list) {
                return list.isEmpty();
              }
            }
            """));
  }

  @Test
  public void unconstrainedTypeVariablesWithMutuallyDependentBounds() throws IOException {
    CodeTransformer transformer =
        extractRefasterRule(
            forSourceString(
                "IsEmptyTemplate",
                """
                import com.google.errorprone.refaster.annotation.AfterTemplate;
                import com.google.errorprone.refaster.annotation.BeforeTemplate;

                public class IsEmptyTemplate<A extends Comparable<B>, B extends Comparable<A>> {
                  @BeforeTemplate
                  boolean before(String s) {
                    return s.length() == 0;
                  }

                  @AfterTemplate
                  boolean after(String s) {
                    return s.isEmpty();
                  }
                }
                """));

    expectTransforms(
        transformer,
        forSourceString(
            "Example",
            """
            class Example {
              boolean test(String s) {
                return s.length() == 0;
              }
            }
            """),
        forSourceString(
            "Example",
            """
            class Example {
              boolean test(String s) {
                return s.isEmpty();
              }
            }
            """));
  }
}

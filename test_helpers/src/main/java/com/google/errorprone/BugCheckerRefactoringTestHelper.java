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

package com.google.errorprone;

import static com.google.common.base.Preconditions.checkState;
import static com.google.common.collect.ImmutableList.toImmutableList;
import static com.google.common.collect.ImmutableMap.toImmutableMap;
import static com.google.common.collect.Streams.stream;
import static com.google.common.truth.Truth.assertAbout;
import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;
import static com.google.errorprone.BaseErrorProneJavaCompiler.setupMessageBundle;
import static com.google.errorprone.FileObjects.forResource;
import static com.google.errorprone.FileObjects.forSourceLines;
import static com.google.testing.compile.JavaSourceSubjectFactory.javaSource;
import static org.junit.Assert.fail;

import com.google.common.base.Joiner;
import com.google.common.collect.ImmutableBiMap;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Iterables;
import com.google.common.collect.Iterators;
import com.google.errorprone.BugPattern.SeverityLevel;
import com.google.errorprone.annotations.CanIgnoreReturnValue;
import com.google.errorprone.annotations.CheckReturnValue;
import com.google.errorprone.apply.DescriptionBasedDiff;
import com.google.errorprone.apply.ImportOrganizer;
import com.google.errorprone.apply.SourceFile;
import com.google.errorprone.bugpatterns.BugChecker;
import com.google.errorprone.fixes.Fix;
import com.google.errorprone.scanner.ErrorProneScanner;
import com.google.errorprone.scanner.ErrorProneScannerTransformer;
import com.google.errorprone.scanner.Scanner;
import com.google.errorprone.scanner.ScannerSupplier;
import com.google.googlejavaformat.java.Formatter;
import com.google.googlejavaformat.java.FormatterException;
import com.google.testing.compile.JavaFileObjects;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.util.TreePath;
import com.sun.tools.javac.api.JavacTaskImpl;
import com.sun.tools.javac.main.JavaCompiler;
import com.sun.tools.javac.tree.JCTree.JCClassDecl;
import com.sun.tools.javac.tree.JCTree.JCCompilationUnit;
import com.sun.tools.javac.util.Context;
import com.sun.tools.javac.util.Log;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaFileObject;

/// Compare a file transformed as suggested by [BugChecker] to an expected source.
///
/// Inputs are a [BugChecker] instance, input file and expected file.
///
/// @author kurs@google.com (Jan Kurs)
@CheckReturnValue
public final class BugCheckerRefactoringTestHelper {

  /// Test mode for matching refactored source against expected source.
  public enum TestMode {
    TEXT_MATCH {
      @Override
      void verifyMatch(
          JavaFileObject refactoredSource,
          JavaFileObject expectedSource,
          boolean allowFormattingErrors)
          throws IOException {
        String refactoredText = refactoredSource.getCharContent(false).toString();
        String expectedText = expectedSource.getCharContent(false).toString();
        if (!refactoredText.equals(expectedText)) {
          assertThat(maybeFormat(refactoredText, allowFormattingErrors))
              .isEqualTo(maybeFormat(expectedText, allowFormattingErrors));
        }
      }

      private String maybeFormat(String input, boolean allowFormattingErrors) {
        try {
          Formatter formatter = new Formatter();
          return formatter.formatSourceAndFixImports(input);
        } catch (FormatterException e) {
          if (allowFormattingErrors) {
            return input;
          }
          throw new AssertionError(
              "Failed to format source, and allowFormattingErrors is false", e);
        }
      }
    },
    /// @deprecated prefer [#TEXT_MATCH], which formats the actual and expected output to be lenient
    ///   of whitespace differences. [#AST_MATCH] will ignore differences in comments, and may miss
    ///   other differences that aren't detectable in the AST.
    @Deprecated
    AST_MATCH {
      @Override
      void verifyMatch(
          JavaFileObject refactoredSource,
          JavaFileObject expectedSource,
          boolean allowFormattingErrors) {
        assertAbout(javaSource()).that(refactoredSource).parsesAs(expectedSource);
      }
    };

    abstract void verifyMatch(
        JavaFileObject refactoredSource,
        JavaFileObject expectedSource,
        boolean allowFormattingErrors)
        throws IOException;
  }

  /// For checks that provide multiple possible fixes, chooses the one that will be applied for the
  /// test.
  public interface FixChooser {
    Fix choose(List<Fix> fixes);
  }

  /// Predefined FixChoosers for selecting a fix by its position in the list
  public enum FixChoosers implements FixChooser {
    FIRST {
      @Override
      public Fix choose(List<Fix> fixes) {
        return fixes.get(0);
      }
    },
    SECOND {
      @Override
      public Fix choose(List<Fix> fixes) {
        return fixes.get(1);
      }
    },
    THIRD {
      @Override
      public Fix choose(List<Fix> fixes) {
        return fixes.get(2);
      }
    },
    FOURTH {
      @Override
      public Fix choose(List<Fix> fixes) {
        return fixes.get(3);
      }
    }
  }

  private final Map<JavaFileObject, JavaFileObject> sources = new HashMap<>();
  private final Class<?> clazz;
  private final ScannerSupplier scannerSupplier;

  private FixChooser fixChooser = FixChoosers.FIRST;
  private final List<String> options = new ArrayList<>();
  private boolean allowBreakingChanges = false;
  private boolean allowFormattingErrors = false;
  private String importOrder = "static-first";
  private boolean testOnly = false;

  private boolean run = false;

  private BugCheckerRefactoringTestHelper(Class<?> clazz, ScannerSupplier scannerSupplier) {
    this.clazz = clazz;
    this.scannerSupplier = scannerSupplier;
  }

  /// @deprecated prefer [#newInstance(Class, Class)]
  @Deprecated
  public static BugCheckerRefactoringTestHelper newInstance(
      BugChecker refactoringBugChecker, Class<?> clazz) {
    return new BugCheckerRefactoringTestHelper(
        clazz, new OverrideIgnoringScannerSupplier(new ErrorProneScanner(refactoringBugChecker)));
  }

  /// Returns a new [CompilationTestHelper].
  ///
  /// @param scannerSupplier the [ScannerSupplier] to test
  /// @param clazz the class to use to locate file resources
  public static BugCheckerRefactoringTestHelper newInstance(
      ScannerSupplier scannerSupplier, Class<?> clazz) {
    return new BugCheckerRefactoringTestHelper(clazz, scannerSupplier);
  }

  public static BugCheckerRefactoringTestHelper newInstance(
      Class<? extends BugChecker> checkerClass, Class<?> clazz) {
    return new BugCheckerRefactoringTestHelper(
        clazz, ScannerSupplier.fromBugCheckerClasses(checkerClass));
  }

  /// Adds an input file.
  ///
  /// @deprecated prefer [#addInputLines]. Declaring tests in the same file using text blocks is
  ///   more readable, as it encourages writing small, focussed tests.
  @Deprecated
  public BugCheckerRefactoringTestHelper.ExpectOutput addInput(String inputFilename) {
    return new ExpectOutput(forResource(clazz, inputFilename));
  }

  public BugCheckerRefactoringTestHelper.ExpectOutput addInputLines(String path, String... input) {
    return new ExpectOutput(forSourceLines(path, input));
  }

  @CanIgnoreReturnValue
  public BugCheckerRefactoringTestHelper setFixChooser(FixChooser chooser) {
    this.fixChooser = chooser;
    return this;
  }

  @CanIgnoreReturnValue
  public BugCheckerRefactoringTestHelper addModules(String... modules) {
    return setArgs(
        Arrays.stream(modules)
            .map(m -> String.format("--add-exports=%s=ALL-UNNAMED", m))
            .collect(toImmutableList()));
  }

  @CanIgnoreReturnValue
  public BugCheckerRefactoringTestHelper setArgs(ImmutableList<String> args) {
    checkState(options.isEmpty());
    this.options.addAll(args);
    return this;
  }

  @CanIgnoreReturnValue
  public BugCheckerRefactoringTestHelper setArgs(String... args) {
    this.options.clear();
    this.options.addAll(Arrays.asList(args));
    return this;
  }

  /// Configures the compilation to treat the code as test-only. Off by default.
  @CanIgnoreReturnValue
  public BugCheckerRefactoringTestHelper setTestOnly() {
    this.testOnly = true;
    return this;
  }

  /// If set, fixes that produce output that doesn't compile are allowed. Off by default.
  @CanIgnoreReturnValue
  public BugCheckerRefactoringTestHelper allowBreakingChanges() {
    allowBreakingChanges = true;
    return this;
  }

  /// If set, formatting errors in the output are allowed. Off by default.
  @CanIgnoreReturnValue
  public BugCheckerRefactoringTestHelper allowFormattingErrors() {
    allowFormattingErrors = true;
    return this;
  }

  @CanIgnoreReturnValue
  public BugCheckerRefactoringTestHelper setImportOrder(String importOrder) {
    this.importOrder = importOrder;
    return this;
  }

  /// Runs the test.
  ///
  /// By default outputs are compared with [TestMode#TEXT_MATCH].
  public void doTest() {
    this.doTest(TestMode.TEXT_MATCH);
  }

  /// Runs the test.
  ///
  /// @param testMode the comparison to use to for the test outputs. The default is
  ///   [TestMode#TEXT_MATCH].
  /// @deprecated prefer [#doTest()], which is equivalent to `doTest(TEXT_MATCH)`.
  ///   [TestMode#TEXT_MATCH] formats the actual and expected output to be lenient of whitespace
  ///   differences. [TestMode#AST_MATCH] will ignore differences in comments, and may miss other
  ///   differences that aren't detectable in the AST.
  @Deprecated
  public void doTest(TestMode testMode) {
    checkState(!run, "doTest should only be called once");

    this.run = true;
    if (!sources.isEmpty()) {
      try {
        runTest(testMode);
      } catch (IOException e) {
        throw new UncheckedIOException(e);
      }
    }
  }

  @CanIgnoreReturnValue
  private BugCheckerRefactoringTestHelper addInputAndOutput(
      JavaFileObject input, JavaFileObject output) {
    sources.put(input, output);
    return this;
  }

  private record TransformedFile(JavaFileObject transformed, JavaFileObject expected) {}

  private void runTest(TestMode testMode) throws IOException {
    Context context = new Context();
    setupMessageBundle(context);
    DiagnosticCollector<JavaFileObject> diagnosticsCollector = new DiagnosticCollector<>();
    List<TransformedFile> transformedFiles = new ArrayList<>(sources.size());
    try {
      ImmutableMap<URI, JCCompilationUnit> trees =
          doCompile(sources.keySet(), context, diagnosticsCollector);
      handleDiagnostics(diagnosticsCollector);
      for (Map.Entry<JavaFileObject, JavaFileObject> entry : sources.entrySet()) {
        JavaFileObject input = entry.getKey();
        JCCompilationUnit tree = trees.get(input.toUri());
        JavaFileObject transformed = applyDiff(input, context, tree);
        handleDiagnostics(diagnosticsCollector);
        transformedFiles.add(new TransformedFile(transformed, entry.getValue()));
      }
    } finally {
      closeCompiler(context);
    }
    for (TransformedFile file : transformedFiles) {
      testMode.verifyMatch(file.transformed(), file.expected(), allowFormattingErrors);
    }
    if (!allowBreakingChanges && !allUnchanged()) {
      Context anotherContext = new Context();
      try {
        doCompile(sources.values(), anotherContext);
      } finally {
        closeCompiler(anotherContext);
      }
    }
  }

  private boolean allUnchanged() {
    return sources.entrySet().stream().allMatch(entry -> entry.getKey().equals(entry.getValue()));
  }

  @CanIgnoreReturnValue
  private ImmutableMap<URI, JCCompilationUnit> doCompile(
      Iterable<JavaFileObject> files, Context context) throws IOException {
    DiagnosticCollector<JavaFileObject> diagnosticsCollector = new DiagnosticCollector<>();
    ImmutableMap<URI, JCCompilationUnit> units = doCompile(files, context, diagnosticsCollector);
    handleDiagnostics(diagnosticsCollector);
    return units;
  }

  @CanIgnoreReturnValue
  private ImmutableMap<URI, JCCompilationUnit> doCompile(
      Iterable<JavaFileObject> files,
      Context context,
      DiagnosticCollector<JavaFileObject> diagnosticsCollector)
      throws IOException {
    ErrorProneOptions errorProneOptions;
    try {
      errorProneOptions =
          ErrorProneOptions.processArgs(TestCompilations.withTestOnlyAndDeps(options, testOnly));
    } catch (InvalidCommandLineOptionException e) {
      throw new IllegalArgumentException("Exception during argument processing: " + e);
    }
    context.put(ErrorProneOptions.class, errorProneOptions);
    StringWriter out = new StringWriter();
    JavacTaskImpl task =
        TestCompilations.getTask(
            new PrintWriter(out, true),
            diagnosticsCollector,
            errorProneOptions.getRemainingArgs(),
            files,
            context);
    Iterable<? extends CompilationUnitTree> trees = task.parse();
    task.analyze();
    ImmutableMap<URI, JCCompilationUnit> byUri =
        stream(trees)
            .collect(toImmutableMap(t -> t.getSourceFile().toUri(), JCCompilationUnit.class::cast));
    for (JavaFileObject file : files) {
      assertWithMessage("%s%s", out, Joiner.on('\n').join(diagnosticsCollector.getDiagnostics()))
          .that(byUri)
          .containsKey(file.toUri());
    }
    return byUri;
  }

  private static void handleDiagnostics(DiagnosticCollector<JavaFileObject> diagnosticsCollector) {
    Iterable<Diagnostic<? extends JavaFileObject>> errorDiagnostics =
        Iterables.filter(
            diagnosticsCollector.getDiagnostics(), d -> d.getKind() == Diagnostic.Kind.ERROR);
    if (!Iterables.isEmpty(errorDiagnostics)) {
      fail("compilation failed unexpectedly: " + errorDiagnostics);
    }
  }

  private JavaFileObject applyDiff(
      JavaFileObject sourceFileObject, Context context, JCCompilationUnit tree) throws IOException {
    ImportOrganizer importOrganizer = ImportOrderParser.getImportOrganizer(importOrder);
    DescriptionBasedDiff diff = DescriptionBasedDiff.create(tree, importOrganizer);
    ErrorProneOptions errorProneOptions = context.get(ErrorProneOptions.class);
    try {
      ErrorProneScannerTransformer.create(scannerSupplier.applyOverrides(errorProneOptions).get())
          .apply(
              new TreePath(tree),
              context,
              description -> {
                if (!description.fixes.isEmpty()) {
                  diff.handleFix(description, fixChooser.choose(description.fixes));
                }
              });
    } catch (ErrorProneError e) {
      e.logFatalError(Log.instance(context), context);
    }
    SourceFile sourceFile = SourceFile.create(sourceFileObject);
    diff.applyDifferences(sourceFile);

    JavaFileObject transformed =
        JavaFileObjects.forSourceString(getFullyQualifiedName(tree), sourceFile.getSourceText());
    return transformed;
  }

  private static String getFullyQualifiedName(JCCompilationUnit tree) {
    Iterator<JCClassDecl> types =
        Iterables.filter(tree.getTypeDecls(), JCClassDecl.class).iterator();
    if (types.hasNext()) {
      return Iterators.getOnlyElement(types).sym.getQualifiedName().toString();
    }

    // Fallback: if no class is declared, then assume we're looking at a `package-info.java`..
    if (tree.getPackage() != null) {
      return tree.getPackage().packge.package_info.toString();
    }
    // ..or a `module-info.java`.
    if (tree.getModuleDecl() != null) {
      return tree.getModuleDecl().sym.getQualifiedName().toString();
    }
    throw new IllegalArgumentException(
        "Expected a class, package, or module declaration:\n" + tree);
  }

  /// To assert the proper `.addInput().addOutput()` chain.
  public final class ExpectOutput {
    private final JavaFileObject input;

    private ExpectOutput(JavaFileObject input) {
      this.input = input;
    }

    @CanIgnoreReturnValue
    public BugCheckerRefactoringTestHelper addOutputLines(String path, String... output) {
      return addInputAndOutput(input, forSourceLines(path, output));
    }

    /// Adds an output file.
    ///
    /// @deprecated prefer [#addOutputLines]. Declaring tests in the same file using text blocks is
    ///   more readable, as it encourages writing small, focussed tests.
    @Deprecated
    @CanIgnoreReturnValue
    public BugCheckerRefactoringTestHelper addOutput(String outputFilename) {
      return addInputAndOutput(input, forResource(clazz, outputFilename));
    }

    @CanIgnoreReturnValue
    public BugCheckerRefactoringTestHelper expectUnchanged() {
      return addInputAndOutput(input, input);
    }
  }

  private static void closeCompiler(Context context) {
    JavaCompiler compiler = context.get(JavaCompiler.compilerKey);
    if (compiler != null) {
      compiler.close();
    }
  }

  /// Wraps a `InstanceReturningScannerSupplier`, but silently skips [#applyOverrides] instead of
  /// throwing `UOE`.
  private static class OverrideIgnoringScannerSupplier extends ScannerSupplier {

    private final ScannerSupplier delegate;

    OverrideIgnoringScannerSupplier(ErrorProneScanner scanner) {
      delegate = ScannerSupplier.fromScanner(scanner);
    }

    @Override
    public Scanner get() {
      return delegate.get();
    }

    @Override
    public ScannerSupplier applyOverrides(ErrorProneOptions errorProneOptions) {
      return this;
    }

    @Override
    public ImmutableBiMap<String, BugCheckerInfo> getAllChecks() {
      throw new UnsupportedOperationException();
    }

    @Override
    public ImmutableSet<BugCheckerInfo> getEnabledChecks() {
      throw new UnsupportedOperationException();
    }

    @Override
    public ImmutableMap<String, SeverityLevel> severities() {
      throw new UnsupportedOperationException();
    }

    @Override
    protected ImmutableSet<String> disabled() {
      throw new UnsupportedOperationException();
    }

    @Override
    public ErrorProneFlags getFlags() {
      throw new UnsupportedOperationException();
    }
  }
}

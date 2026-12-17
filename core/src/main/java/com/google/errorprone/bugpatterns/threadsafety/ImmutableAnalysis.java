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

package com.google.errorprone.bugpatterns.threadsafety;

import static com.google.errorprone.matchers.Matchers.anyOf;
import static com.google.errorprone.matchers.method.MethodMatchers.instanceMethod;
import static com.google.errorprone.matchers.method.MethodMatchers.staticMethod;
import static com.google.errorprone.util.ASTHelpers.findClass;
import static com.google.errorprone.util.ASTHelpers.getSymbol;
import static com.google.errorprone.util.ASTHelpers.getType;
import static com.google.errorprone.util.ASTHelpers.hasAnnotation;
import static com.google.errorprone.util.ASTHelpers.isStatic;
import static com.google.errorprone.util.ASTHelpers.stripParentheses;
import static com.google.errorprone.util.AnnotationNames.LAZY_INIT_ANNOTATION;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import com.google.errorprone.ClassName;
import com.google.errorprone.ErrorProneFlags;
import com.google.errorprone.VisitorState;
import com.google.errorprone.annotations.CheckReturnValue;
import com.google.errorprone.annotations.ImmutableTypeParameter;
import com.google.errorprone.bugpatterns.threadsafety.ThreadSafety.Purpose;
import com.google.errorprone.bugpatterns.threadsafety.ThreadSafety.Violation;
import com.google.errorprone.fixes.SuggestedFix;
import com.google.errorprone.fixes.SuggestedFixes;
import com.google.errorprone.matchers.Description;
import com.google.errorprone.matchers.Matcher;
import com.sun.source.tree.AssignmentTree;
import com.sun.source.tree.BlockTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.ConditionalExpressionTree;
import com.sun.source.tree.ExpressionStatementTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.LambdaExpressionTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.StatementTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreeScanner;
import com.sun.tools.javac.code.Flags;
import com.sun.tools.javac.code.Symbol;
import com.sun.tools.javac.code.Symbol.ClassSymbol;
import com.sun.tools.javac.code.Symbol.MethodSymbol;
import com.sun.tools.javac.code.Symbol.TypeVariableSymbol;
import com.sun.tools.javac.code.Symbol.VarSymbol;
import com.sun.tools.javac.code.Type;
import com.sun.tools.javac.code.Type.ClassType;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import javax.inject.Inject;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.Modifier;
import javax.lang.model.type.TypeKind;
import org.jspecify.annotations.Nullable;

/// Analyzes types for deep immutability.
public final class ImmutableAnalysis {

  private static final ImmutableSet<ClassName> IMMUTABLE_COLLECTION_INTERFACES =
      ImmutableSet.of(
          ClassName.of("java.lang.Iterable"),
          ClassName.of("java.util.Collection"),
          ClassName.of("java.util.List"),
          ClassName.of("java.util.Set"),
          ClassName.of("java.util.SequencedCollection"),
          ClassName.of("java.util.SequencedSet"),
          ClassName.of("java.util.SortedSet"),
          ClassName.of("java.util.NavigableSet"),
          ClassName.of("java.util.Map"),
          ClassName.of("java.util.SequencedMap"),
          ClassName.of("java.util.SortedMap"),
          ClassName.of("java.util.NavigableMap"));

  private static final Matcher<ExpressionTree> IMMUTABLE_COLLECTION_FACTORY =
      anyOf(
          staticMethod().onClass("java.util.List").namedAnyOf("of", "copyOf"),
          staticMethod().onClass("java.util.Set").namedAnyOf("of", "copyOf"),
          staticMethod().onClass("java.util.Map").namedAnyOf("of", "ofEntries", "copyOf"),
          staticMethod()
              .onClass("java.util.Collections")
              .namedAnyOf(
                  "emptyList",
                  "emptyMap",
                  "emptyNavigableMap",
                  "emptyNavigableSet",
                  "emptySet",
                  "emptySortedMap",
                  "emptySortedSet",
                  "nCopies",
                  "singleton",
                  "singletonList",
                  "singletonMap"),
          instanceMethod()
              .onExactClass("java.util.stream.Stream")
              .named("toList")
              .withNoParameters());

  private static final Matcher<ExpressionTree> STREAM_COLLECT_UNMODIFIABLE =
      instanceMethod()
          .onExactClass("java.util.stream.Stream")
          .named("collect")
          .withParameters("java.util.stream.Collector");

  private static final Matcher<ExpressionTree> TO_UNMODIFIABLE_COLLECTOR =
      staticMethod()
          .onClass("java.util.stream.Collectors")
          .namedAnyOf("toUnmodifiableList", "toUnmodifiableSet", "toUnmodifiableMap");

  /// Factory for [ImmutableAnalysis].
  public static final class Factory {
    private final WellKnownMutability wellKnownMutability;
    private final boolean allowJdkImmutableCollections;

    @Inject
    Factory(WellKnownMutability wellKnownMutability, ErrorProneFlags flags) {
      this.wellKnownMutability = wellKnownMutability;
      this.allowJdkImmutableCollections =
          flags.getBoolean("Immutable:AllowJdkImmutableCollections").orElse(true);
    }

    public ImmutableAnalysis create(
        BiPredicate<Symbol, VisitorState> suppressionChecker,
        VisitorState state,
        ImmutableSet<String> immutableAnnotations) {
      return new ImmutableAnalysis(
          suppressionChecker,
          state,
          wellKnownMutability,
          immutableAnnotations,
          allowJdkImmutableCollections);
    }
  }

  private final BiPredicate<Symbol, VisitorState> suppressionChecker;
  private final VisitorState state;
  private final WellKnownMutability wellKnownMutability;
  private final ThreadSafety threadSafety;
  private final boolean allowJdkImmutableCollections;

  private ImmutableAnalysis(
      BiPredicate<Symbol, VisitorState> suppressionChecker,
      VisitorState state,
      WellKnownMutability wellKnownMutability,
      ImmutableSet<String> immutableAnnotations,
      boolean allowJdkImmutableCollections) {
    this.suppressionChecker = suppressionChecker;
    this.state = state;
    this.wellKnownMutability = wellKnownMutability;
    this.allowJdkImmutableCollections = allowJdkImmutableCollections;
    this.threadSafety =
        ThreadSafety.builder()
            .purpose(Purpose.FOR_IMMUTABLE_CHECKER)
            .markerAnnotationInherited(true)
            .knownTypes(wellKnownMutability)
            .markerAnnotations(immutableAnnotations)
            .typeParameterAnnotation(ImmutableSet.of(ImmutableTypeParameter.class.getName()))
            .build(state);
  }

  Violation isThreadSafeType(
      boolean allowContainerTypeParameters, Set<String> containerTypeParameters, Type type) {
    return threadSafety.isThreadSafeType(
        allowContainerTypeParameters, containerTypeParameters, type);
  }

  boolean hasThreadSafeTypeParameterAnnotation(TypeVariableSymbol sym) {
    return threadSafety.hasThreadSafeTypeParameterAnnotation(sym);
  }

  Violation checkInstantiation(
      Collection<TypeVariableSymbol> classTypeParameters, Collection<Type> typeArguments) {
    return threadSafety.checkInstantiation(classTypeParameters, typeArguments);
  }

  public Violation checkInvocation(Type methodType, Symbol symbol) {
    return threadSafety.checkInvocation(methodType, symbol);
  }

  /// Accepts [`violations`][Violation] that are found during the analysis.
  @FunctionalInterface
  public interface ViolationReporter {
    Description.Builder describe(Tree tree, Violation info);

    @CheckReturnValue
    default Description report(Tree tree, Violation info, Optional<SuggestedFix> suggestedFix) {
      Description.Builder description = describe(tree, info);
      suggestedFix.ifPresent(description::addFix);
      return description.build();
    }
  }

  /// Check that an `@Immutable`-annotated class:
  ///
  /// - does not declare or inherit any mutable fields,
  /// - any immutable supertypes are instantiated with immutable type arguments as required by their
  ///   containerOf spec, and
  /// - any enclosing instances are immutable.
  ///
  /// requiring supertypes to be annotated immutable would be too restrictive.
  public Violation checkForImmutability(
      Optional<ClassTree> tree,
      ImmutableSet<String> immutableTyParams,
      ClassType type,
      ViolationReporter reporter) {
    Violation info = areFieldsImmutable(tree, immutableTyParams, type, reporter);
    if (info.isPresent()) {
      return info;
    }

    for (Type interfaceType : state.getTypes().interfaces(type)) {
      AnnotationInfo interfaceAnnotation = getImmutableAnnotation(interfaceType.tsym, state);
      if (interfaceAnnotation == null) {
        continue;
      }
      Violation superInfo =
          threadSafety.checkSuperInstantiation(
              immutableTyParams, interfaceAnnotation, interfaceType);
      if (superInfo.isPresent()) {
        return superInfo.plus(
            String.format(
                "'%s' extends '%s'",
                threadSafety.getPrettyName(type.tsym),
                threadSafety.getPrettyName(interfaceType.tsym)));
      }
    }

    if (!type.asElement().isEnum()) {
      // don't check enum super types here to avoid double-reporting errors
      Violation superInfo = checkSuper(immutableTyParams, type, reporter);
      if (superInfo.isPresent()) {
        return superInfo;
      }
    }
    Type mutableEnclosing = threadSafety.mutableEnclosingInstance(tree, type);
    if (mutableEnclosing != null) {
      return Violation.of(
          String.format(
              "'%s' has mutable enclosing instance '%s'",
              threadSafety.getPrettyName(type.tsym), mutableEnclosing));
    }
    return Violation.absent();
  }

  private Violation checkSuper(
      ImmutableSet<String> immutableTyParams, ClassType type, ViolationReporter reporter) {
    ClassType superType = (ClassType) state.getTypes().supertype(type);
    if (superType.getKind() == TypeKind.NONE
        || state.getTypes().isSameType(state.getSymtab().objectType, superType)) {
      return Violation.absent();
    }
    if (WellKnownMutability.isAnnotation(state, type)) {
      // Annotations are always immutable
      // (https://errorprone.info/bugpattern/ImmutableAnnotationChecker)
      return Violation.absent();
    }

    AnnotationInfo superannotation = getImmutableAnnotation(superType.tsym, state);
    String message =
        String.format(
            "'%s' extends '%s'",
            threadSafety.getPrettyName(type.tsym), threadSafety.getPrettyName(superType.tsym));
    if (superannotation != null) {
      // If the superclass does happen to be immutable, we don't need to recursively
      // inspect it. We just have to check that it's instantiated correctly:
      Violation info =
          threadSafety.checkSuperInstantiation(immutableTyParams, superannotation, superType);
      if (!info.isPresent()) {
        return Violation.absent();
      }
      return info.plus(message);
    }

    // Recursive case: check if the supertype is 'effectively' immutable.
    Violation info =
        checkForImmutability(Optional.<ClassTree>empty(), immutableTyParams, superType, reporter);
    if (!info.isPresent()) {
      return Violation.absent();
    }
    return info.plus(message);
  }

  /// Check a single class' fields for immutability.
  ///
  /// @param immutableTyParams the in-scope immutable type parameters
  /// @param classType the type to check the fields of
  Violation areFieldsImmutable(
      Optional<ClassTree> tree,
      ImmutableSet<String> immutableTyParams,
      ClassType classType,
      ViolationReporter reporter) {
    ClassSymbol classSym = (ClassSymbol) classType.tsym;
    if (classSym.members() == null) {
      return Violation.absent();
    }
    Predicate<Symbol> instanceFieldFilter =
        symbol -> symbol.getKind() == ElementKind.FIELD && !isStatic(symbol);
    Map<Symbol, Tree> declarations = new HashMap<>();
    if (tree.isPresent()) {
      for (Tree member : tree.get().getMembers()) {
        Symbol sym = getSymbol(member);
        if (sym != null) {
          declarations.put(sym, member);
        }
      }
    }
    // javac gives us members in reverse declaration order
    // handling them in declaration order leads to marginally better diagnostics
    ImmutableList<Symbol> members =
        ImmutableList.copyOf(classSym.members().getSymbols(instanceFieldFilter)).reverse();
    for (Symbol member : members) {
      Optional<Tree> memberTree = Optional.ofNullable(declarations.get(member));
      Violation info =
          isFieldImmutable(
              tree,
              memberTree,
              immutableTyParams,
              classSym,
              classType,
              (VarSymbol) member,
              reporter);
      if (info.isPresent()) {
        return info;
      }
    }
    return Violation.absent();
  }

  /// Check a single field for immutability.
  Violation isFieldImmutable(
      Optional<Tree> tree,
      ImmutableSet<String> immutableTyParams,
      ClassSymbol classSym,
      ClassType classType,
      VarSymbol var,
      ViolationReporter reporter) {
    return isFieldImmutable(
        Optional.empty(), tree, immutableTyParams, classSym, classType, var, reporter);
  }

  private Violation isFieldImmutable(
      Optional<ClassTree> classTree,
      Optional<Tree> tree,
      ImmutableSet<String> immutableTyParams,
      ClassSymbol classSym,
      ClassType classType,
      VarSymbol var,
      ViolationReporter reporter) {
    if (suppressionChecker.test(var, state)) {
      return Violation.absent();
    }
    if (!var.getModifiers().contains(Modifier.FINAL)
        && !hasAnnotation(var, LAZY_INIT_ANNOTATION, state)) {

      Violation info =
          Violation.of(
              String.format(
                  "'%s' has non-final field '%s'",
                  threadSafety.getPrettyName(classSym), var.getSimpleName()));
      if (tree.isPresent()) {
        // If we have a tree to attach diagnostics to, report the error immediately instead of
        // accumulating the path to the error from the top-level class being checked
        state.reportMatch(
            reporter.report(
                tree.get(), info, SuggestedFixes.addModifiers(tree.get(), state, Modifier.FINAL)));
        return Violation.absent();
      }
      return info;
    }
    Type varType = state.getTypes().memberType(classType, var);
    Violation info =
        threadSafety.isThreadSafeType(
            /* allowContainerTypeParameters= */ true, immutableTyParams, varType);
    if (info.isPresent()
        && allowJdkImmutableCollections
        && var.getModifiers().contains(Modifier.FINAL)
        && varType instanceof ClassType fieldClassType
        && isKnownCollectionInterface(fieldClassType)) {
      ClassTree resolvedClassTree = classTree.orElseGet(() -> findClass(classSym, state));
      if (resolvedClassTree != null
          && allAssignmentsAreImmutableCollections(
              resolvedClassTree, tree, var, immutableTyParams)) {
        info = checkCollectionTypeArguments(fieldClassType, immutableTyParams);
      }
    }
    if (info.isPresent()) {
      info =
          info.plus(
              String.format(
                  "'%s' has field '%s' of type '%s'",
                  threadSafety.getPrettyName(classSym), var.getSimpleName(), varType));
      if (tree.isPresent()) {
        // If we have a tree to attach diagnostics to, report the error immediately instead of
        // accumulating the path to the error from the top-level class being checked
        state.reportMatch(reporter.report(tree.get(), info, Optional.empty()));
        return Violation.absent();
      }
      return info;
    }
    return Violation.absent();
  }

  private boolean isKnownCollectionInterface(ClassType type) {
    return IMMUTABLE_COLLECTION_INTERFACES.stream()
        .anyMatch(name -> type.tsym.flatName().equals(name.binaryName(state)));
  }

  private Violation checkCollectionTypeArguments(
      ClassType type, ImmutableSet<String> immutableTyParams) {
    for (int i = 0; i < type.tsym.getTypeParameters().size(); i++) {
      TypeVariableSymbol typaram = type.tsym.getTypeParameters().get(i);
      if (type.getTypeArguments().isEmpty()) {
        return Violation.of(
            String.format(
                "'%s' required instantiation of '%s' with type parameters, but was raw",
                threadSafety.getPrettyName(type.tsym), typaram));
      }
      Type tyarg = type.getTypeArguments().get(i);
      Violation info =
          threadSafety.isThreadSafeType(
              /* allowContainerTypeParameters= */ true, immutableTyParams, tyarg);
      if (info.isPresent()) {
        return info.plus(
            String.format(
                "'%s' was instantiated with mutable type for '%s'",
                threadSafety.getPrettyName(type.tsym), typaram.getSimpleName()));
      }
    }
    return Violation.absent();
  }

  private boolean allAssignmentsAreImmutableCollections(
      ClassTree classTree,
      Optional<Tree> fieldTree,
      VarSymbol var,
      ImmutableSet<String> immutableTyParams) {
    VariableTree varTree =
        fieldTree.orElse(null) instanceof VariableTree vt
            ? vt
            : findFieldDeclaration(classTree, var);
    if (varTree != null && varTree.getInitializer() != null) {
      return isImmutableCollectionExpression(varTree.getInitializer(), immutableTyParams);
    }
    boolean foundAssignment = false;
    for (Tree member : classTree.getMembers()) {
      if (member instanceof MethodTree method
          && method.getReturnType() == null
          && method.getBody() != null) {
        MethodSymbol methodSym = getSymbol(method);
        if (methodSym != null && (methodSym.flags() & Flags.COMPACT_RECORD_CONSTRUCTOR) != 0) {
          if (!isCompactConstructorAssigningImmutableCollection(method, var, immutableTyParams)) {
            return false;
          }
          foundAssignment = true;
          continue;
        }
        AssignmentScanResult result = scanAssignments(method.getBody(), var, immutableTyParams);
        if (!result.allImmutable()) {
          return false;
        }
        foundAssignment |= result.foundAssignment();
      } else if (member instanceof BlockTree block && !block.isStatic()) {
        AssignmentScanResult result = scanAssignments(block, var, immutableTyParams);
        if (!result.allImmutable()) {
          return false;
        }
        foundAssignment |= result.foundAssignment();
      }
    }
    return foundAssignment;
  }

  private boolean isCompactConstructorAssigningImmutableCollection(
      MethodTree method, VarSymbol var, ImmutableSet<String> immutableTyParams) {
    VarSymbol paramSym = null;
    for (VariableTree param : method.getParameters()) {
      VarSymbol sym = getSymbol(param);
      if (sym != null && sym.getSimpleName().equals(var.getSimpleName())) {
        paramSym = sym;
        break;
      }
    }
    if (paramSym == null) {
      return false;
    }
    boolean hasUnconditionalAssignment = false;
    for (StatementTree stmt : method.getBody().getStatements()) {
      if (stmt instanceof ExpressionStatementTree exprStmt
          && exprStmt.getExpression() instanceof AssignmentTree assignment
          && paramSym.equals(getSymbol(stripParentheses(assignment.getVariable())))) {
        hasUnconditionalAssignment = true;
      }
    }
    if (!hasUnconditionalAssignment) {
      return false;
    }
    return scanAssignments(method.getBody(), paramSym, immutableTyParams).allImmutable();
  }

  private record AssignmentScanResult(boolean foundAssignment, boolean allImmutable) {}

  private AssignmentScanResult scanAssignments(
      Tree tree, VarSymbol target, ImmutableSet<String> immutableTyParams) {
    boolean[] foundAssignment = {false};
    boolean[] allImmutable = {true};
    new TreeScanner<Void, Void>() {
      @Override
      public Void visitClass(ClassTree node, Void unused) {
        return null;
      }

      @Override
      public Void visitLambdaExpression(LambdaExpressionTree node, Void unused) {
        return null;
      }

      @Override
      public Void visitAssignment(AssignmentTree assignment, Void unused) {
        if (target.equals(getSymbol(stripParentheses(assignment.getVariable())))) {
          foundAssignment[0] = true;
          if (!isImmutableCollectionExpression(assignment.getExpression(), immutableTyParams)) {
            allImmutable[0] = false;
          }
        }
        return super.visitAssignment(assignment, unused);
      }
    }.scan(tree, null);
    return new AssignmentScanResult(foundAssignment[0], allImmutable[0]);
  }

  private static @Nullable VariableTree findFieldDeclaration(ClassTree classTree, VarSymbol var) {
    for (Tree member : classTree.getMembers()) {
      if (member instanceof VariableTree vt && var.equals(getSymbol(vt))) {
        return vt;
      }
    }
    return null;
  }

  private boolean isImmutableCollectionExpression(
      ExpressionTree expr, ImmutableSet<String> immutableTyParams) {
    expr = stripParentheses(expr);
    if (expr instanceof ConditionalExpressionTree conditional) {
      return isImmutableCollectionExpression(conditional.getTrueExpression(), immutableTyParams)
          && isImmutableCollectionExpression(conditional.getFalseExpression(), immutableTyParams);
    }
    if (IMMUTABLE_COLLECTION_FACTORY.matches(expr, state)) {
      return true;
    }
    if (expr instanceof MethodInvocationTree mit
        && STREAM_COLLECT_UNMODIFIABLE.matches(mit, state)
        && TO_UNMODIFIABLE_COLLECTOR.matches(mit.getArguments().get(0), state)) {
      return true;
    }
    Type exprType = getType(expr);
    return exprType instanceof ClassType
        && !threadSafety
            .isThreadSafeType(/* allowContainerTypeParameters= */ true, immutableTyParams, exprType)
            .isPresent();
  }

  /// Gets the [Symbol]'s `@Immutable` annotation info, either from an annotation on the symbol or
  /// from the list of well-known immutable types.
  AnnotationInfo getImmutableAnnotation(Symbol sym, VisitorState state) {
    String nameStr = sym.flatName().toString();
    AnnotationInfo known = wellKnownMutability.getKnownImmutableClasses().get(nameStr);
    if (known != null) {
      return known;
    }
    return threadSafety.getInheritedAnnotation(sym, state);
  }

  /// Gets the [Tree]'s `@Immutable` annotation info, either from an annotation on the symbol or
  /// from the list of well-known immutable types.
  @Nullable AnnotationInfo getImmutableAnnotation(Tree tree, VisitorState state) {
    Symbol sym = getSymbol(tree);
    return sym == null ? null : threadSafety.getMarkerOrAcceptedAnnotation(sym, state);
  }
}

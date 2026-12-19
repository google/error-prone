/*
 * Copyright 2013 The Error Prone Authors.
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

import static com.google.errorprone.util.ErrorProneLog.deferredDiagnosticHandler;
import static com.google.errorprone.util.ErrorProneLog.getDiagnostics;
import static java.util.logging.Level.FINE;

import com.google.common.base.Throwables;
import com.google.common.collect.ImmutableClassToInstanceMap;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.Iterables;
import com.google.common.collect.Ordering;
import com.google.errorprone.fixes.Fix;
import com.google.errorprone.fixes.SuggestedFix;
import com.google.errorprone.refaster.PlaceholderMethod.PlaceholderExpressionKey;
import com.google.errorprone.refaster.UTypeVar.TypeWithExpression;
import com.google.errorprone.refaster.annotation.NoAutoboxing;
import com.google.errorprone.util.ErrorProneTokens;
import com.sun.source.tree.ModifiersTree;
import com.sun.source.util.TreePath;
import com.sun.tools.javac.code.Kinds.KindSelector;
import com.sun.tools.javac.code.Symbol;
import com.sun.tools.javac.code.Symbol.MethodSymbol;
import com.sun.tools.javac.code.Symtab;
import com.sun.tools.javac.code.Type;
import com.sun.tools.javac.code.Type.ForAll;
import com.sun.tools.javac.code.TypeTag;
import com.sun.tools.javac.code.Types;
import com.sun.tools.javac.comp.Attr;
import com.sun.tools.javac.comp.AttrContext;
import com.sun.tools.javac.comp.Enter;
import com.sun.tools.javac.comp.Env;
import com.sun.tools.javac.comp.Resolve;
import com.sun.tools.javac.parser.Tokens.TokenKind;
import com.sun.tools.javac.tree.JCTree;
import com.sun.tools.javac.tree.JCTree.JCAnnotation;
import com.sun.tools.javac.tree.JCTree.JCAssign;
import com.sun.tools.javac.tree.JCTree.JCAssignOp;
import com.sun.tools.javac.tree.JCTree.JCBinary;
import com.sun.tools.javac.tree.JCTree.JCCatch;
import com.sun.tools.javac.tree.JCTree.JCCompilationUnit;
import com.sun.tools.javac.tree.JCTree.JCConditional;
import com.sun.tools.javac.tree.JCTree.JCExpression;
import com.sun.tools.javac.tree.JCTree.JCExpressionStatement;
import com.sun.tools.javac.tree.JCTree.JCFieldAccess;
import com.sun.tools.javac.tree.JCTree.JCInstanceOf;
import com.sun.tools.javac.tree.JCTree.JCLambda;
import com.sun.tools.javac.tree.JCTree.JCLiteral;
import com.sun.tools.javac.tree.JCTree.JCMemberReference;
import com.sun.tools.javac.tree.JCTree.JCMethodInvocation;
import com.sun.tools.javac.tree.JCTree.JCNewClass;
import com.sun.tools.javac.tree.JCTree.JCPrimitiveTypeTree;
import com.sun.tools.javac.tree.JCTree.JCSwitchExpression;
import com.sun.tools.javac.tree.JCTree.JCTry;
import com.sun.tools.javac.tree.JCTree.JCTypeCast;
import com.sun.tools.javac.tree.JCTree.JCUnary;
import com.sun.tools.javac.tree.JCTree.JCVariableDecl;
import com.sun.tools.javac.tree.Pretty;
import com.sun.tools.javac.tree.TreeInfo;
import com.sun.tools.javac.tree.TreeMaker;
import com.sun.tools.javac.util.Context;
import com.sun.tools.javac.util.JCDiagnostic;
import com.sun.tools.javac.util.List;
import com.sun.tools.javac.util.ListBuffer;
import com.sun.tools.javac.util.Log;
import com.sun.tools.javac.util.Position;
import com.sun.tools.javac.util.Warner;
import java.io.IOException;
import java.io.Serializable;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.lang.annotation.Annotation;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.invoke.VarHandle;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Optional;
import java.util.logging.Logger;
import org.jspecify.annotations.Nullable;

/// Abstract superclass for templates that can be used to search and replace in a Java syntax tree.
///
/// @author lowasser@google.com (Louis Wasserman)
/// @param <M> Type of a match for this template.
public abstract class Template<M extends TemplateMatch> implements Serializable {
  private static final long serialVersionUID = 0;

  private static final Logger logger = Logger.getLogger(Template.class.toString());

  public abstract ImmutableClassToInstanceMap<Annotation> annotations();

  public abstract ImmutableList<UTypeVar> ruleTypeVariables();

  public abstract ImmutableList<UTypeVar> templateTypeVariables();

  public abstract Template<M> withRuleTypeVariables(Iterable<UTypeVar> ruleTypeVariables);

  public abstract ImmutableMap<String, UType> expressionArgumentTypes();

  public abstract Iterable<M> match(
      JCTree tree, Context context, JCCompilationUnit compilationUnit);

  Iterable<M> match(
      JCTree tree, Unifier.MatchContext matchContext, @Nullable TreePath currentPath) {
    return match(tree, matchContext.context(), matchContext.compilationUnit());
  }

  public abstract Fix replace(M match);

  Iterable<UTypeVar> typeVariables() {
    return Iterables.concat(ruleTypeVariables(), templateTypeVariables());
  }

  boolean autoboxing() {
    return !annotations().containsKey(NoAutoboxing.class);
  }

  /// Returns a list of the expected types to be matched. This consists of the argument types from
  /// the @BeforeTemplate method, concatenated with the return types of expression placeholders,
  /// sorted by the name of the placeholder method.
  ///
  /// @throws CouldNotResolveImportException if a referenced type could not be resolved
  protected List<Type> expectedTypes(Inliner inliner) throws CouldNotResolveImportException {
    ArrayList<Type> result = new ArrayList<>();
    ImmutableList<UType> types = expressionArgumentTypes().values().asList();
    ImmutableList<String> argNames = expressionArgumentTypes().keySet().asList();
    for (int i = 0; i < argNames.size(); i++) {
      String argName = argNames.get(i);
      Optional<JCExpression> singleBinding =
          inliner.getOptionalBinding(new UFreeIdent.Key(argName));
      if (singleBinding.isEmpty()) {
        Optional<java.util.List<JCExpression>> exprs =
            inliner.getOptionalBinding(new URepeated.Key(argName));
        if (exprs.isEmpty() || exprs.get().isEmpty()) {
          // It is a repeated template variable and matches no expressions.
          continue;
        }
      }
      result.add(types.get(i).inline(inliner));
    }
    for (PlaceholderExpressionKey key :
        Ordering.natural()
            .immutableSortedCopy(
                Iterables.filter(
                    inliner.bindings.asMap().keySet(), PlaceholderExpressionKey.class))) {
      Type type = key.method.returnType().inline(inliner);
      // Skip void placeholder expressions, because
      // a) if the expected type is void, any actual type is acceptable
      // b) these types are used as the argument types in a synthetic MethodType, and method
      //    argument types cannot be void
      if (!type.getTag().equals(TypeTag.VOID)) {
        result.add(type);
      }
    }
    return List.from(result);
  }

  /// Returns a list of the actual types to be matched. This consists of the types of the
  /// expressions bound to the @BeforeTemplate method parameters, concatenated with the types of the
  /// expressions bound to expression placeholders, sorted by the name of the placeholder method.
  protected List<Type> actualTypes(Inliner inliner) throws CouldNotResolveImportException {
    ArrayList<Type> result = new ArrayList<>();
    ImmutableList<String> argNames = expressionArgumentTypes().keySet().asList();
    for (int i = 0; i < expressionArgumentTypes().size(); i++) {
      String argName = argNames.get(i);
      Optional<JCExpression> singleBinding =
          inliner.getOptionalBinding(new UFreeIdent.Key(argName));
      if (singleBinding.isPresent()) {
        result.add(singleBinding.get().type);
      } else {
        Optional<java.util.List<JCExpression>> exprs =
            inliner.getOptionalBinding(new URepeated.Key(argName));
        if (exprs.isPresent() && !exprs.get().isEmpty()) {
          Type[] exprTys = new Type[exprs.get().size()];
          for (int j = 0; j < exprs.get().size(); j++) {
            exprTys[j] = exprs.get().get(j).type;
          }
          // Get the least upper bound of the types of all expressions that the argument matches.
          // In the special case where exprs is empty, returns the "bottom" type, which is a
          // subtype of everything.
          result.add(inliner.types().lub(List.from(exprTys)));
        }
      }
    }
    for (PlaceholderExpressionKey key :
        Ordering.natural()
            .immutableSortedCopy(
                Iterables.filter(
                    inliner.bindings.asMap().keySet(), PlaceholderExpressionKey.class))) {
      Type keyType = key.method.returnType().inline(inliner);
      // See comment in `expectedTypes` for why we skip void placeholder keys.
      if (!keyType.getTag().equals(TypeTag.VOID)) {
        result.add(inliner.getBinding(key).type);
      }
    }
    return List.from(result);
  }

  protected Optional<Unifier> typecheck(
      Unifier unifier,
      Inliner inliner,
      Warner warner,
      List<Type> expectedTypes,
      List<Type> actualTypes) {
    try {
      ImmutableList<UTypeVar> freeTypeVars = freeTypeVars(unifier);
      var unused =
          infer(
              warner,
              inliner,
              inliner.<Type>inlineList(freeTypeVars),
              expectedTypes,
              inliner.symtab().voidType,
              actualTypes);

      for (UTypeVar var : freeTypeVars) {
        Type instantiationForVar =
            infer(
                warner,
                inliner,
                inliner.<Type>inlineList(freeTypeVars),
                expectedTypes,
                var.inline(inliner),
                actualTypes);
        unifier.putBinding(
            var.key(), TypeWithExpression.create(instantiationForVar.getReturnType()));
      }

      if (!checkBounds(unifier, inliner, warner)) {
        return Optional.empty();
      }
      return Optional.of(unifier);
    } catch (CouldNotResolveImportException e) {
      logger.log(FINE, "Failure to resolve an import", e);
      return Optional.empty();
    } catch (InferException e) {
      logger.log(FINE, "No valid instantiation found: " + e.getMessage());
      return Optional.empty();
    }
  }

  private boolean checkBounds(Unifier unifier, Inliner inliner, Warner warner)
      throws CouldNotResolveImportException {
    Types types = unifier.types();
    ListBuffer<Type> varsBuffer = new ListBuffer<>();
    ListBuffer<Type> bindingsBuffer = new ListBuffer<>();
    for (UTypeVar typeVar : typeVariables()) {
      varsBuffer.add(inliner.inlineAsVar(typeVar));
      bindingsBuffer.add(unifier.getBinding(typeVar.key()).type());
    }
    List<Type> vars = varsBuffer.toList();
    List<Type> bindings = bindingsBuffer.toList();
    for (UTypeVar typeVar : typeVariables()) {
      List<Type> bounds = types.getBounds(inliner.inlineAsVar(typeVar));
      bounds = types.subst(bounds, vars, bindings);
      if (!types.isSubtypeUnchecked(unifier.getBinding(typeVar.key()).type(), bounds, warner)) {
        logger.log(
            FINE,
            String.format("%s is not a subtype of %s", inliner.getBinding(typeVar.key()), bounds));
        return false;
      }
    }
    return true;
  }

  protected static Pretty pretty(Inliner inliner, Writer writer) {
    JCCompilationUnit unit = inliner.compilationUnit();
    try {
      String unitContents = unit.getSourceFile().getCharContent(false).toString();
      return new RefasterPretty(inliner, unit, unitContents, writer);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static final class RefasterPretty extends Pretty {
    private final Inliner inliner;
    private final JCCompilationUnit unit;
    private final String unitContents;
    private final Writer writer;

    RefasterPretty(Inliner inliner, JCCompilationUnit unit, String unitContents, Writer writer) {
      super(writer, true);
      // Work-around for b/22196513
      this.width = 0;
      this.inliner = inliner;
      this.unit = unit;
      this.unitContents = unitContents;
      this.writer = writer;
    }

    @Override
    public void visitAnnotation(JCAnnotation anno) {
      if (anno.getArguments().isEmpty()) {
        try {
          print("@");
          printExpr(anno.annotationType);
        } catch (IOException e) {
          // the supertype swallows exceptions too
          throw new UncheckedIOException(e);
        }
      } else {
        super.visitAnnotation(anno);
      }
    }

    @Override
    public void printExpr(JCTree tree, int prec) throws IOException {
      // Modifiers, and specifically flags like final, appear to just need weird special handling.
      if (tree == null || tree instanceof ModifiersTree) {
        super.printExpr(tree, prec);
        return;
      }
      int endPos = getEndPos(tree, unit);
      boolean needsParens = prec > TreeInfo.noPrec && ownPrec(tree, endPos) < prec;
      if (endPos != Position.NOPOS) {
        String source = unitContents.substring(tree.getStartPosition(), endPos);
        if (needsParens) {
          writer.append('(').append(source).append(')');
        } else {
          writer.append(source);
        }
      } else if (needsParens) {
        writer.append('(');
        super.printExpr(tree, TreeInfo.noPrec);
        writer.append(')');
      } else {
        super.printExpr(tree, prec);
      }
    }

    @Override
    public void visitApply(JCMethodInvocation tree) {
      JCExpression select = tree.getMethodSelect();
      if (select != null && select.toString().equals("Refaster.emitCommentBefore")) {
        String commentLiteral = (String) ((JCLiteral) tree.getArguments().get(0)).getValue();
        JCExpression expr = tree.getArguments().get(1);
        try {
          print("/* " + commentLiteral + " */ ");
        } catch (IOException e) {
          throw new UncheckedIOException(e);
        }
        expr.accept(this);
        return;
      }
      if (!tree.typeargs.isEmpty()
          && select instanceof JCFieldAccess left
          && needsParens(left.selected, TreeInfo.postfixPrec)) {
        // Pretty.visitApply prints left.selected without passing postfixPrec.
        super.visitApply(
            inliner
                .maker()
                .Apply(
                    tree.typeargs,
                    inliner.maker().Select(inliner.maker().Parens(left.selected), left.name),
                    tree.args));
        return;
      }
      super.visitApply(tree);
    }

    @Override
    public void visitReference(JCMemberReference tree) {
      if (needsParens(tree.expr, TreeInfo.postfixPrec)) {
        // Pretty.visitReference prints tree.expr without passing postfixPrec.
        super.visitReference(
            inliner
                .maker()
                .Reference(
                    tree.getMode(), tree.name, inliner.maker().Parens(tree.expr), tree.typeargs));
      } else {
        super.visitReference(tree);
      }
    }

    @Override
    public void visitNewClass(JCNewClass tree) {
      if (tree.encl != null && needsParens(tree.encl, TreeInfo.postfixPrec)) {
        // Pretty.visitNewClass prints tree.encl without passing postfixPrec.
        JCNewClass copy =
            inliner
                .maker()
                .NewClass(
                    inliner.maker().Parens(tree.encl),
                    tree.typeargs,
                    tree.clazz,
                    tree.args,
                    tree.def);
        copy.type = tree.type;
        super.visitNewClass(copy);
      } else {
        super.visitNewClass(tree);
      }
    }

    @Override
    public void visitTypeCast(JCTypeCast tree) {
      if (!(tree.clazz instanceof JCPrimitiveTypeTree)
          && (startsWithMinus(tree.expr) || startsWithPlus(tree.expr))) {
        super.visitTypeCast(
            inliner.maker().TypeCast(tree.clazz, inliner.maker().Parens(tree.expr)));
      } else {
        super.visitTypeCast(tree);
      }
    }

    @Override
    public void visitUnary(JCUnary tree) {
      if ((tree.getTag() == JCTree.Tag.NEG && startsWithMinus(tree.arg))
          || (tree.getTag() == JCTree.Tag.POS && startsWithPlus(tree.arg))) {
        super.visitUnary(inliner.maker().Unary(tree.getTag(), inliner.maker().Parens(tree.arg)));
      } else {
        super.visitUnary(tree);
      }
    }

    @Override
    public void printStat(JCTree tree) throws IOException {
      if (tree instanceof JCExpressionStatement jCExpressionStatement
          && jCExpressionStatement.getExpression() instanceof JCMethodInvocation invocation) {
        JCExpression select = invocation.getMethodSelect();
        if (select != null && select.toString().equals("Refaster.emitComment")) {
          String commentLiteral =
              (String) ((JCLiteral) invocation.getArguments().get(0)).getValue();
          print("// " + commentLiteral);
          return;
        }
      }
      super.printStat(tree);
    }

    // Don't print parentheses around single lambda parameters without an explicit type.
    @Override
    public void visitLambda(JCLambda lambda) {
      try {
        boolean exactlyOneParamWithNoType =
            lambda.params.size() == 1 && lambda.params.get(0).vartype == null;
        if (!exactlyOneParamWithNoType) {
          print("(");
        }
        boolean first = true;
        for (JCVariableDecl param : lambda.params) {
          if (!first) {
            print(",");
          }
          if (param.vartype != null) {
            if (!first) {
              print(" ");
            }
            print(param.vartype + " ");
          }
          print(param.name);
          first = false;
        }
        if (!exactlyOneParamWithNoType) {
          print(")");
        }
        print("->");
        printExpr(lambda.body);
      } catch (IOException e) {
        throw new UncheckedIOException(e);
      }
    }

    @Override
    public void visitTry(JCTry tree) {
      if (tree.getResources().isEmpty()) {
        super.visitTry(tree);
        return;
      }
      try {
        print("try (");
        boolean first = true;
        for (JCTree resource : tree.getResources()) {
          if (!first) {
            print(";");
            println();
          }
          printExpr(resource);
          first = false;
        }
        print(")");
        printStat(tree.body);
        for (JCCatch catchStmt : tree.getCatches()) {
          printStat(catchStmt);
        }
        if (tree.getFinallyBlock() != null) {
          print(" finally ");
          printStat(tree.getFinallyBlock());
        }
      } catch (IOException e) {
        throw new UncheckedIOException(e);
      }
    }

    private boolean needsParens(JCTree tree, int prec) {
      return prec > TreeInfo.noPrec && ownPrec(tree, getEndPos(tree, unit)) < prec;
    }

    private int ownPrec(JCTree tree, int endPos) {
      return switch (tree) {
        case JCAssign unused -> TreeInfo.assignPrec;
        case JCAssignOp unused -> TreeInfo.assignopPrec;
        case JCConditional unused -> TreeInfo.condPrec;
        case JCBinary unused -> TreeInfo.opPrec(tree.getTag());
        case JCInstanceOf unused -> TreeInfo.ordPrec;
        case JCTypeCast unused -> TreeInfo.prefixPrec;
        // Treat postfix ++/-- as prefixPrec as well so `(i++).toString()` is parenthesized under
        // Pretty's postfixPrec while `-i++` and `a * i++` (prec <= prefixPrec) are not.
        case JCUnary unused -> TreeInfo.prefixPrec;
        case JCSwitchExpression unused -> TreeInfo.prefixPrec;
        case JCLiteral literal -> {
          if (literal.typetag == TypeTag.CLASS && endPos != Position.NOPOS) {
            String source = unitContents.substring(tree.getStartPosition(), endPos);
            if ((source.indexOf('+') >= 0 || source.indexOf('\\') >= 0)
                && ErrorProneTokens.getTokens(source, inliner.getContext()).stream()
                    .anyMatch(t -> t.kind() == TokenKind.PLUS)) {
              // javac folds constant string concatenations like `"a" + "b"` into a single JCLiteral
              // at parse time, so `source` still contains `+`.
              yield TreeInfo.addPrec;
            }
          }
          yield TreeInfo.precCount;
        }
        default -> TreeInfo.precCount;
      };
    }

    private boolean startsWithMinus(JCTree expr) {
      return switch (expr) {
        case JCUnary unary ->
            unary.getTag() == JCTree.Tag.NEG || unary.getTag() == JCTree.Tag.PREDEC;
        case JCLiteral lit -> {
          int endPos = getEndPos(lit, unit);
          if (endPos != Position.NOPOS) {
            yield lit.typetag != TypeTag.CLASS
                && unitContents.charAt(lit.getStartPosition()) == '-';
          }
          yield lit.value instanceof Number && lit.value.toString().startsWith("-");
        }
        default -> false;
      };
    }

    private static boolean startsWithPlus(JCTree expr) {
      return expr instanceof JCUnary unary
          && (unary.getTag() == JCTree.Tag.POS || unary.getTag() == JCTree.Tag.PREINC);
    }
  }

  private static class InferException extends Exception {
    final Collection<JCDiagnostic> diagnostics;

    InferException(Collection<JCDiagnostic> diagnostics) {
      this.diagnostics = diagnostics;
    }

    @Override
    public String getMessage() {
      return "Inference failed with the following error(s): " + diagnostics;
    }
  }

  /// Returns the inferred method type of the template based on the given actual argument types.
  ///
  /// @throws InferException if no instances of the specified type variables would allow the
  ///   `actualArgTypes` to match the `expectedArgTypes`
  private Type infer(
      Warner warner,
      Inliner inliner,
      List<Type> freeTypeVariables,
      List<Type> expectedArgTypes,
      Type returnType,
      List<Type> actualArgTypes)
      throws InferException {
    Symtab symtab = inliner.symtab();

    Type methodType =
        new Type.MethodType(expectedArgTypes, returnType, List.<Type>nil(), symtab.methodClass);
    if (!freeTypeVariables.isEmpty()) {
      methodType = new ForAll(freeTypeVariables, methodType);
    }

    Enter enter = inliner.enter();
    MethodSymbol methodSymbol =
        new MethodSymbol(0, inliner.asName("__m__"), methodType, symtab.unknownSymbol);

    Type site = symtab.methodClass.type;

    Env<AttrContext> env =
        enter.getTopLevelEnv(TreeMaker.instance(inliner.getContext()).TopLevel(List.<JCTree>nil()));

    // Set up the resolution phase:
    try {
      InferReflectionHandles.PENDING_RESOLUTION_PHASE_FIELD.set(
          env.info,
          autoboxing()
              ? InferReflectionHandles.METHOD_RESOLUTION_PHASE_BOX
              : InferReflectionHandles.METHOD_RESOLUTION_PHASE_BASIC);
    } catch (ReflectiveOperationException e) {
      throw new LinkageError(e.getMessage(), e);
    }

    Object resultInfo;
    try {
      resultInfo =
          InferReflectionHandles.RESULT_INFO_CTOR.newInstance(
              Attr.instance(inliner.getContext()), KindSelector.PCK, Type.noType);
    } catch (ReflectiveOperationException e) {
      throw new LinkageError(e.getMessage(), e);
    }

    // Type inference sometimes produces diagnostics, so we need to catch them to avoid interfering
    // with the enclosing compilation.
    Log.DeferredDiagnosticHandler handler =
        deferredDiagnosticHandler(Log.instance(inliner.getContext()));
    try {
      Type.MethodType result =
          callCheckMethod(warner, inliner, resultInfo, actualArgTypes, methodSymbol, site, env);
      Collection<JCDiagnostic> diagnostics = getDiagnostics(handler);
      if (!diagnostics.isEmpty()) {
        throw new InferException(diagnostics);
      }
      return result;
    } finally {
      Log.instance(inliner.getContext()).popDiagnosticHandler(handler);
    }
  }

  /// Lazily cached reflective handles into package-private javac type inference internals.
  private static final class InferReflectionHandles {
    static final Field PENDING_RESOLUTION_PHASE_FIELD;
    static final @Nullable Object METHOD_RESOLUTION_PHASE_BOX;
    static final @Nullable Object METHOD_RESOLUTION_PHASE_BASIC;
    static final Constructor<?> RESULT_INFO_CTOR;
    static final Method CHECK_METHOD;

    static {
      try {
        PENDING_RESOLUTION_PHASE_FIELD =
            AttrContext.class.getDeclaredField("pendingResolutionPhase");
        PENDING_RESOLUTION_PHASE_FIELD.setAccessible(true);

        Object box = null;
        Object basic = null;
        for (Class<?> c : Resolve.class.getDeclaredClasses()) {
          if (!c.getName().equals("com.sun.tools.javac.comp.Resolve$MethodResolutionPhase")) {
            continue;
          }
          for (Object e : c.getEnumConstants()) {
            if (e.toString().equals("BOX")) {
              box = e;
            } else if (e.toString().equals("BASIC")) {
              basic = e;
            }
          }
        }
        METHOD_RESOLUTION_PHASE_BOX = box;
        METHOD_RESOLUTION_PHASE_BASIC = basic;

        Class<?> resultInfoClass = Class.forName("com.sun.tools.javac.comp.Attr$ResultInfo");
        RESULT_INFO_CTOR =
            resultInfoClass.getDeclaredConstructor(Attr.class, KindSelector.class, Type.class);
        RESULT_INFO_CTOR.setAccessible(true);

        CHECK_METHOD =
            Resolve.class.getDeclaredMethod(
                "checkMethod",
                Env.class,
                Type.class,
                Symbol.class,
                resultInfoClass,
                List.class,
                List.class,
                Warner.class);
        CHECK_METHOD.setAccessible(true);
      } catch (ReflectiveOperationException e) {
        throw new LinkageError(e.getMessage(), e);
      }
    }
  }

  /// Reflectively invoke Resolve.checkMethod(), which despite being package-private is apparently
  /// the only useful entry-point into javac8's type inference implementation.
  private static Type.MethodType callCheckMethod(
      Warner warner,
      Inliner inliner,
      Object resultInfo,
      List<Type> actualArgTypes,
      MethodSymbol methodSymbol,
      Type site,
      Env<AttrContext> env)
      throws InferException {
    try {
      return (Type.MethodType)
          InferReflectionHandles.CHECK_METHOD.invoke(
              Resolve.instance(inliner.getContext()),
              env,
              site,
              methodSymbol,
              resultInfo,
              actualArgTypes,
              /* freeTypeVariables */ List.<Type>nil(),
              warner);
    } catch (InvocationTargetException e) {
      if (e.getCause() instanceof Resolve.InapplicableMethodException) {
        throw new InferException(
            ImmutableList.of(
                ((Resolve.InapplicableMethodException) e.getTargetException()).getDiagnostic()));
      }
      throw new LinkageError(e.getMessage(), e.getCause());
    } catch (ReflectiveOperationException e) {
      throw new LinkageError(e.getMessage(), e);
    }
  }

  /// Returns a list of the elements of `typeVariables` that are *not* bound in the specified
  /// [Unifier].
  private ImmutableList<UTypeVar> freeTypeVars(Unifier unifier) {
    ImmutableList.Builder<UTypeVar> builder = ImmutableList.builder();
    for (UTypeVar var : typeVariables()) {
      if (unifier.getBinding(var.key()) == null) {
        builder.add(var);
      }
    }
    return builder.build();
  }

  protected static Fix addImports(Inliner inliner, SuggestedFix.Builder fix) {
    for (String importToAdd : inliner.getImportsToAdd()) {
      fix.addImport(importToAdd);
    }
    for (String staticImportToAdd : inliner.getStaticImportsToAdd()) {
      fix.addStaticImport(staticImportToAdd);
    }
    return fix.build();
  }

  /// Note: we can't use `TreeInfo.getEndPos()` or `JCTree.getEndPosition()` here, because they will
  /// return the end position of an enclosing AST node for trees whose real end positions aren't
  /// stored.
  private static int getEndPos(JCTree tree, JCCompilationUnit unit) {
    try {
      return (int) GET_END_POS_HANDLE.invokeExact(unit, tree);
    } catch (Throwable e) {
      Throwables.throwIfUnchecked(e);
      throw new AssertionError(e);
    }
  }

  private static final MethodHandle GET_END_POS_HANDLE = getEndPosMethodHandle();

  private static MethodHandle getEndPosMethodHandle() {
    Class<?> endPosTableClass;
    try {
      endPosTableClass = Class.forName("com.sun.tools.javac.tree.EndPosTable");
    } catch (ClassNotFoundException e) {
      endPosTableClass = null;
    }
    MethodHandles.Lookup lookup = MethodHandles.lookup();
    if (endPosTableClass == null) {
      try {
        // JDK versions after https://bugs.openjdk.org/browse/JDK-8372948
        // (unit, tree) -> tree.endpos
        return MethodHandles.dropArguments(
            lookup
                .findVarHandle(JCTree.class, "endpos", int.class)
                .toMethodHandle(VarHandle.AccessMode.GET),
            0,
            JCCompilationUnit.class);
      } catch (ReflectiveOperationException e) {
        throw new LinkageError(e.getMessage(), e);
      }
    }
    try {
      // JDK versions before https://bugs.openjdk.org/browse/JDK-8372948
      // (unit, tree) -> unit.endPositions.getEndPos(tree)
      return MethodHandles.filterArguments(
          lookup.findVirtual(
              endPosTableClass, "getEndPos", MethodType.methodType(int.class, JCTree.class)),
          0,
          lookup
              .findVarHandle(JCCompilationUnit.class, "endPositions", endPosTableClass)
              .toMethodHandle(VarHandle.AccessMode.GET));
    } catch (ReflectiveOperationException e) {
      throw new LinkageError(e.getMessage(), e);
    }
  }
}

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

import static com.google.common.collect.ImmutableList.toImmutableList;
import static com.google.common.collect.ImmutableSet.toImmutableSet;
import static com.google.common.collect.Iterables.getFirst;
import static com.google.common.collect.Streams.stream;
import static com.google.errorprone.BugPattern.SeverityLevel.WARNING;
import static javax.lang.model.element.Modifier.PUBLIC;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Iterables;
import com.google.errorprone.BugPattern;
import com.google.errorprone.BugPattern.StandardTags;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker.ClassTreeMatcher;
import com.google.errorprone.bugpatterns.BugChecker.MethodTreeMatcher;
import com.google.errorprone.bugpatterns.TypeParameterNaming.TypeParameterNamingClassification;
import com.google.errorprone.fixes.SuggestedFix;
import com.google.errorprone.fixes.SuggestedFixes;
import com.google.errorprone.matchers.Description;
import com.google.errorprone.util.ASTHelpers;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.TypeParameterTree;
import com.sun.tools.javac.code.Symbol;
import com.sun.tools.javac.code.Symbol.ClassSymbol;
import com.sun.tools.javac.code.Symbol.CompletionFailure;
import com.sun.tools.javac.code.Symbol.PackageSymbol;
import com.sun.tools.javac.code.Symbol.TypeSymbol;
import com.sun.tools.javac.code.Symbol.TypeVariableSymbol;
import com.sun.tools.javac.code.Symtab;
import com.sun.tools.javac.comp.AttrContext;
import com.sun.tools.javac.comp.Enter;
import com.sun.tools.javac.comp.Env;
import com.sun.tools.javac.tree.JCTree.Tag;
import com.sun.tools.javac.util.Name;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/// Warns when a type parameter shadows another type name in scope.
///
/// @author bennostein@google.com (Benno Stein)
@BugPattern(
    summary = "Type parameter declaration shadows another named type",
    severity = WARNING,
    tags = StandardTags.STYLE)
public class TypeNameShadowing extends BugChecker implements MethodTreeMatcher, ClassTreeMatcher {

  @Override
  public Description matchMethod(MethodTree tree, VisitorState state) {
    if (tree.getTypeParameters().isEmpty()) {
      return Description.NO_MATCH;
    }
    return findShadowedTypes(tree, tree.getTypeParameters(), state);
  }

  @Override
  public Description matchClass(ClassTree tree, VisitorState state) {
    if (tree.getTypeParameters().isEmpty()) {
      return Description.NO_MATCH;
    }
    return findShadowedTypes(tree, tree.getTypeParameters(), state);
  }

  private static ImmutableList<Symbol> localSymbolsInScope(Env<AttrContext> env) {
    // Collect all visible type names declared in this source file by ascending lexical scopes,
    // collecting all members, filtering to keep type symbols and exclude TypeVariableSymbols
    // (otherwise, every type parameter spuriously shadows itself)
    return stream(env)
        .map(ctx ->
            ctx.tree.getTag() == Tag.CLASSDEF
                ? ASTHelpers.getSymbol(ctx.tree).members().getSymbols()
                : ctx.info.getLocalElements())
        .flatMap(symbols ->
            stream(symbols)
                .filter(sym -> sym instanceof TypeSymbol && !(sym instanceof TypeVariableSymbol)))
        .collect(toImmutableList());
  }

  /// Returns the highest-precedence visible type symbol shadowed by `name` in `env`, or `null`.
  private static @Nullable Symbol findShadowedType(
      Name name,
      ImmutableList<Symbol> localSymbolsInScope,
      Env<AttrContext> env,
      PackageSymbol javaLang) {
    for (Symbol sym : localSymbolsInScope) {
      if (sym.getSimpleName().equals(name)) {
        return sym;
      }
    }
    // Ignore wildcard imports here since we don't use them and they can cause issues (b/109867096)
    Symbol namedImport = getFirst(env.toplevel.namedImportScope.getSymbolsByName(name), null);
    if (namedImport != null) {
      return namedImport;
    }
    PackageSymbol packge = env.toplevel.packge;
    Symbol packageSymbol =
        getFirst(
            packge
                .members()
                .getSymbolsByName(
                    name,
                    s -> {
                      if (!(s instanceof ClassSymbol)) {
                        return false;
                      }
                      try {
                        s.complete();
                      } catch (CompletionFailure e) {
                        return false;
                      }
                      return !s.type.isErroneous() && s.owner == packge;
                    }),
            null);
    if (packageSymbol != null) {
      return packageSymbol;
    }
    return getFirst(
        javaLang
            .members()
            .getSymbolsByName(
                name,
                s ->
                    s instanceof ClassSymbol
                        && s.getModifiers().contains(PUBLIC)
                        && !s.type.isErroneous()
                        && s.owner == javaLang),
        null);
  }

  /// Iterate through a list of type parameters, looking for type names shadowed by any of them.
  private Description findShadowedTypes(
      Tree tree, List<? extends TypeParameterTree> typeParameters, VisitorState state) {

    Env<AttrContext> env =
        Enter.instance(state.context)
            .getEnv(ASTHelpers.getSymbol(state.findEnclosing(ClassTree.class)));

    Symtab symtab = state.getSymtab();
    PackageSymbol javaLang = symtab.enterPackage(symtab.java_base, state.getNames().java_lang);

    ImmutableList<Symbol> localSymbolsInScope = localSymbolsInScope(env);

    ImmutableList<Symbol> shadowedTypes =
        typeParameters.stream()
            .map(param ->
                findShadowedType(
                    ASTHelpers.getType(param).tsym.getSimpleName(),
                    localSymbolsInScope,
                    env,
                    javaLang))
            .filter(Objects::nonNull)
            .collect(toImmutableList());

    if (shadowedTypes.isEmpty()) {
      return Description.NO_MATCH;
    }

    Description.Builder descBuilder = buildDescription(tree);

    descBuilder.setMessage(buildMessage(shadowedTypes));

    ImmutableSet<String> visibleNames =
        stream(
                Iterables.concat(
                    env.info.getLocalElements(),
                    localSymbolsInScope,
                    env.toplevel.namedImportScope.getSymbols(),
                    javaLang.members().getSymbols(),
                    env.toplevel.packge.members().getSymbols()))
            .map(sym -> sym.getSimpleName().toString())
            .collect(toImmutableSet());

    SuggestedFix.Builder fixBuilder = SuggestedFix.builder();
    shadowedTypes.stream()
        .filter(tv -> TypeParameterNamingClassification.classify(tv.name.toString()).isValidName())
        .map(tv ->
            SuggestedFixes.renameTypeParameter(
                TypeParameterShadowing.typeParameterInList(typeParameters, tv),
                tree,
                TypeParameterShadowing.replacementTypeVarName(tv.name, visibleNames),
                state))
        .forEach(fixBuilder::merge);

    descBuilder.addFix(fixBuilder.build());
    return descBuilder.build();
  }

  private static String buildMessage(List<Symbol> shadowedTypes) {
    return "Found type parameters shadowing other declared types:\n\t"
        + shadowedTypes.stream()
            .map(sym ->
                "Type parameter " + sym.getSimpleName() + " shadows visible type " + sym.flatName())
            .collect(Collectors.joining("\n\t"));
  }
}

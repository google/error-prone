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

package com.google.errorprone.bugpatterns.javadoc;

import static com.google.errorprone.names.LevenshteinEditDistance.getEditDistance;
import static com.google.errorprone.util.ASTHelpers.getSymbol;
import static com.google.errorprone.util.ASTHelpers.isGeneratedConstructor;
import static com.google.errorprone.util.ASTHelpers.isRecord;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.Range;
import com.google.common.collect.RangeSet;
import com.google.common.collect.TreeRangeSet;
import com.google.errorprone.VisitorState;
import com.google.errorprone.fixes.ErrorPronePosition;
import com.google.errorprone.fixes.FixedPosition;
import com.google.errorprone.fixes.SuggestedFix;
import com.google.errorprone.util.ASTHelpers;
import com.google.errorprone.util.ErrorProneComment.ErrorProneCommentStyle;
import com.sun.source.doctree.DocCommentTree;
import com.sun.source.doctree.DocTree;
import com.sun.source.doctree.TextTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.ModuleTree;
import com.sun.source.tree.NewClassTree;
import com.sun.source.tree.PackageTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.DocSourcePositions;
import com.sun.source.util.DocTreePath;
import com.sun.source.util.DocTreeScanner;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import com.sun.tools.javac.api.JavacTrees;
import com.sun.tools.javac.code.Symbol;
import com.sun.tools.javac.code.Symbol.ClassSymbol;
import com.sun.tools.javac.parser.Tokens.Comment;
import com.sun.tools.javac.tree.DCTree;
import com.sun.tools.javac.tree.DCTree.DCDocComment;
import com.sun.tools.javac.tree.DocCommentTable;
import com.sun.tools.javac.tree.JCTree;
import com.sun.tools.javac.tree.JCTree.JCCompilationUnit;
import com.sun.tools.javac.util.JCDiagnostic.DiagnosticPosition;
import com.sun.tools.javac.util.Position;
import java.lang.reflect.Method;
import java.util.Optional;
import java.util.function.Consumer;
import javax.lang.model.element.ElementKind;
import org.commonmark.ext.gfm.tables.TablesExtension;
import org.commonmark.node.AbstractVisitor;
import org.commonmark.node.Code;
import org.commonmark.node.FencedCodeBlock;
import org.commonmark.node.IndentedCodeBlock;
import org.commonmark.node.Node;
import org.commonmark.node.SourceSpan;
import org.commonmark.parser.IncludeSourceSpans;
import org.commonmark.parser.Parser;
import org.jspecify.annotations.Nullable;

/// Common utility methods for fixing Javadocs.
public final class JavadocUtils {
  static Optional<String> getBestMatch(String to, int maxEditDistance, Iterable<String> choices) {
    String bestMatch = null;
    int minDistance = Integer.MAX_VALUE;
    for (String choice : choices) {
      int distance = getEditDistance(to, choice);
      if (distance < minDistance && distance < maxEditDistance) {
        bestMatch = choice;
        minDistance = distance;
      }
    }
    return Optional.ofNullable(bestMatch);
  }

  static DCDocComment getDocComment(VisitorState state, Tree tree) {
    return getCommentTree(
        ((JCCompilationUnit) state.getPath().getCompilationUnit()).docComments, (JCTree) tree);
  }

  private static final Method COMMENT_TREE_METHOD = getCommentTreeMethod();

  private static Method getCommentTreeMethod() {
    try {
      return DocCommentTable.class.getMethod("getCommentTree", JCTree.class);
    } catch (ReflectiveOperationException e) {
      throw new LinkageError(e.getMessage(), e);
    }
  }

  private static DCDocComment getCommentTree(DocCommentTable docCommentTable, JCTree tree) {
    try {
      return (DCDocComment) COMMENT_TREE_METHOD.invoke(docCommentTable, tree);
    } catch (ReflectiveOperationException e) {
      throw new LinkageError(e.getMessage(), e);
    }
  }

  private static final @Nullable Method RAW_TEXT_GET_CONTENT = getRawTextGetContentMethod();

  private static @Nullable Method getRawTextGetContentMethod() {
    try {
      return Class.forName("com.sun.source.doctree.RawTextTree").getMethod("getContent");
    } catch (ClassNotFoundException e) {
      return null;
    } catch (NoSuchMethodException e) {
      throw new LinkageError(e.getMessage(), e);
    }
  }

  private static final Parser MARKDOWN_PARSER =
      Parser.builder()
          .extensions(ImmutableList.of(TablesExtension.create()))
          .includeSourceSpans(IncludeSourceSpans.BLOCKS_AND_INLINES)
          .build();

  static boolean isMarkdownComment(@Nullable DocCommentTree docComment) {
    return docComment instanceof DCDocComment dcDocComment
        && ErrorProneCommentStyle.from(dcDocComment.comment.getStyle())
            == ErrorProneCommentStyle.JAVADOC_LINE;
  }

  /// Returns the text content of a [TextTree] or JDK 23+ `RawTextTree` (`DocTree.Kind.MARKDOWN`),
  /// or `null` for other [DocTree] kinds.
  static @Nullable String getTextContent(DocTree docTree) {
    if (docTree instanceof TextTree textTree) {
      return textTree.getBody();
    }
    return getRawTextContent(docTree);
  }

  /// Returns the content of a JDK 23+ `RawTextTree` (`DocTree.Kind.MARKDOWN`), or `null` if
  /// `docTree` is not a `MARKDOWN` `RawTextTree`.
  static @Nullable String getRawTextContent(DocTree docTree) {
    if (RAW_TEXT_GET_CONTENT == null || !docTree.getKind().name().equals("MARKDOWN")) {
      return null;
    }
    try {
      return (String) RAW_TEXT_GET_CONTENT.invoke(docTree);
    } catch (ReflectiveOperationException e) {
      throw new LinkageError(e.getMessage(), e);
    }
  }

  /// Visits each Markdown region (sibling list of [DocTree] nodes containing at least one
  /// `MARKDOWN` `RawTextTree`) in `docComment`, passing the parsed CommonMark AST and a
  /// source-position mapper to `consumer`.
  static void forEachMarkdownRegion(DCDocComment docComment, Consumer<MarkdownRegion> consumer) {
    new DocTreeScanner<Void, Void>() {
      @Override
      public Void visitDocComment(DocCommentTree node, Void unused) {
        scan(node.getFullBody(), null);
        scan(node.getBlockTags(), null);
        return null;
      }

      @Override
      public Void scan(Iterable<? extends DocTree> nodes, Void unused) {
        if (nodes == null) {
          return null;
        }
        StringBuilder regionText = new StringBuilder();
        ImmutableList.Builder<MarkdownSegment> segments = ImmutableList.builder();
        for (DocTree node : nodes) {
          String raw = getRawTextContent(node);
          if (raw != null) {
            int start = regionText.length();
            regionText.append(raw);
            segments.add(new MarkdownSegment(start, regionText.length(), ((DCTree) node).pos));
          } else {
            regionText.append(MarkdownCommentPrinter.PLACEHOLDER);
          }
        }
        ImmutableList<MarkdownSegment> segmentList = segments.build();
        if (!segmentList.isEmpty()) {
          String text = regionText.toString();
          consumer.accept(
              new MarkdownRegion(
                  docComment.comment, text, MARKDOWN_PARSER.parse(text), segmentList));
        }
        return super.scan(nodes, null);
      }
    }.scan(docComment, null);
  }

  /// Returns the source-file ranges of all Markdown inline code spans and fenced/indented code
  /// blocks in `docComment`.
  static RangeSet<Integer> markdownCodeRanges(DCDocComment docComment) {
    RangeSet<Integer> ranges = TreeRangeSet.create();
    forEachMarkdownRegion(
        docComment,
        region ->
            region
                .document()
                .accept(
                    new AbstractVisitor() {
                      @Override
                      public void visit(Code code) {
                        region.addNodeSourceRanges(code, ranges);
                      }

                      @Override
                      public void visit(FencedCodeBlock fencedCodeBlock) {
                        region.addNodeSourceRanges(fencedCodeBlock, ranges);
                      }

                      @Override
                      public void visit(IndentedCodeBlock indentedCodeBlock) {
                        region.addNodeSourceRanges(indentedCodeBlock, ranges);
                      }
                    }));
    return ranges;
  }

  private record MarkdownSegment(int regionStart, int regionEnd, int commentStart) {}

  /// A CommonMark-parsed region of a Markdown Javadoc comment together with coordinate mapping back
  /// to source-file offsets.
  record MarkdownRegion(
      Comment comment, String text, Node document, ImmutableList<MarkdownSegment> segments) {

    /// Maps `[regionStart, regionEnd)` in [#text] to its source-file offset range, or `null` if it
    /// does not fall within a single `RawTextTree` segment.
    @Nullable Range<Integer> toSingleSourceRange(int regionStart, int regionEnd) {
      for (MarkdownSegment seg : segments) {
        if (regionStart >= seg.regionStart() && regionEnd <= seg.regionEnd()) {
          return sourceRange(seg, regionStart, regionEnd);
        }
      }
      return null;
    }

    /// Adds the source-file ranges for all `RawTextTree` portions of `[regionStart, regionEnd)` to
    /// `target`.
    void addSourceRanges(int regionStart, int regionEnd, RangeSet<Integer> target) {
      for (MarkdownSegment seg : segments) {
        int overlapStart = Math.max(regionStart, seg.regionStart());
        int overlapEnd = Math.min(regionEnd, seg.regionEnd());
        if (overlapStart < overlapEnd) {
          target.add(sourceRange(seg, overlapStart, overlapEnd));
        }
      }
    }

    /// Adds the source-file ranges for all [SourceSpan]s of `node` to `target`.
    void addNodeSourceRanges(Node node, RangeSet<Integer> target) {
      for (SourceSpan span : node.getSourceSpans()) {
        addSourceRanges(span.getInputIndex(), span.getInputIndex() + span.getLength(), target);
      }
    }

    private Range<Integer> sourceRange(MarkdownSegment seg, int start, int end) {
      int commentStart = seg.commentStart() + start - seg.regionStart();
      int commentEnd = seg.commentStart() + end - seg.regionStart();
      return Range.closedOpen(comment.getSourcePos(commentStart), comment.getSourcePos(commentEnd));
    }
  }

  /// Returns a [SuggestedFix] replacing `docTree` (within the [DocCommentTree] attached to
  /// `state.getPath()`) with `replacement`, or an empty fix if its position is unavailable.
  public static SuggestedFix replaceDocTree(
      DocTree docTree, String replacement, VisitorState state) {
    DocSourcePositions positions = JavacTrees.instance(state.context).getSourcePositions();
    CompilationUnitTree compilationUnitTree = state.getPath().getCompilationUnit();
    int startPos = getDocTreeStartPosition(docTree, state);
    int endPos =
        (int) positions.getEndPosition(compilationUnitTree, getDocCommentTree(state), docTree);
    if (startPos == Position.NOPOS || endPos == Position.NOPOS) {
      return SuggestedFix.emptyFix();
    }
    return SuggestedFix.replace(startPos, endPos, replacement);
  }

  /// Returns the start position of `docTree` within the [DocCommentTree] attached to
  /// `state.getPath()`, or [Position#NOPOS] if unavailable.
  public static int getDocTreeStartPosition(DocTree docTree, VisitorState state) {
    DocSourcePositions positions = JavacTrees.instance(state.context).getSourcePositions();
    CompilationUnitTree compilationUnitTree = state.getPath().getCompilationUnit();
    return (int) positions.getStartPosition(compilationUnitTree, getDocCommentTree(state), docTree);
  }

  /// Returns the end position of `docTree` within the [DocCommentTree] attached to
  /// `state.getPath()`, or [Position#NOPOS] if unavailable.
  public static int getDocTreeEndPosition(DocTree docTree, VisitorState state) {
    DocSourcePositions positions = JavacTrees.instance(state.context).getSourcePositions();
    CompilationUnitTree compilationUnitTree = state.getPath().getCompilationUnit();
    return (int) positions.getEndPosition(compilationUnitTree, getDocCommentTree(state), docTree);
  }

  /// Gets a [DiagnosticPosition] for the [DocTree] pointed to by `path`, attached to the [Tree]
  /// which it documents.
  static ErrorPronePosition diagnosticPosition(DocTreePath path, VisitorState state) {
    int startPosition = getDocTreeStartPosition(path.getLeaf(), state);
    Tree tree = path.getTreePath().getLeaf();
    if (startPosition == Position.NOPOS) {
      // javac doesn't seem to store positions for e.g. trivial empty javadoc like `/** */`
      // see: https://github.com/google/error-prone/issues/1981
      startPosition = ASTHelpers.getStartPosition(tree);
    }
    return getDiagnosticPosition(startPosition, tree);
  }

  static ErrorPronePosition getDiagnosticPosition(int startPosition, Tree tree) {
    return new FixedPosition(tree, startPosition);
  }

  /// Returns the [DocTreePath] for the [DocCommentTree] attached to `state.getPath()`, or `null` if
  /// none exists.
  public static @Nullable DocTreePath getDocTreePath(VisitorState state) {
    DocCommentTree docCommentTree = getDocCommentTree(state);
    if (docCommentTree == null) {
      return null;
    }
    return new DocTreePath(state.getPath(), docCommentTree);
  }

  private static @Nullable DocCommentTree getDocCommentTree(VisitorState state) {
    return JavacTrees.instance(state.context).getDocCommentTree(state.getPath());
  }

  /// Returns a map of positions to trees which can be documented by Javadoc.
  static ImmutableMap<Integer, TreePath> getJavadoccableTrees(CompilationUnitTree tree) {
    ImmutableMap.Builder<Integer, TreePath> javadoccablePositions = ImmutableMap.builder();
    new TreePathScanner<Void, Void>() {
      @Override
      public Void visitPackage(PackageTree packageTree, Void unused) {
        javadoccablePositions.put(ASTHelpers.getStartPosition(packageTree), getCurrentPath());
        return super.visitPackage(packageTree, null);
      }

      @Override
      public Void visitClass(ClassTree classTree, Void unused) {
        if (isJavadoccableClass(getSymbol(classTree))) {
          javadoccablePositions.put(ASTHelpers.getStartPosition(classTree), getCurrentPath());
        }
        return super.visitClass(classTree, null);
      }

      @Override
      public Void visitMethod(MethodTree methodTree, Void unused) {
        if (!isGeneratedConstructor(methodTree) && isJavadoccableClass(getSymbol(methodTree))) {
          javadoccablePositions.put(ASTHelpers.getStartPosition(methodTree), getCurrentPath());
        }
        return super.visitMethod(methodTree, null);
      }

      @Override
      public Void visitVariable(VariableTree variableTree, Void unused) {
        Symbol symbol = getSymbol(variableTree);
        if (isJavadoccableClass(symbol)) {
          ElementKind kind = symbol.getKind();
          if (kind == ElementKind.FIELD && !isRecord(symbol)) {
            javadoccablePositions.put(ASTHelpers.getStartPosition(variableTree), getCurrentPath());
          }
          // For enum constants, skip past the desugared class declaration.
          if (kind == ElementKind.ENUM_CONSTANT) {
            javadoccablePositions.put(ASTHelpers.getStartPosition(variableTree), getCurrentPath());
            if (variableTree.getInitializer() instanceof NewClassTree newClassTree) {
              ClassTree classBody = newClassTree.getClassBody();
              if (classBody != null) {
                scan(classBody.getMembers(), null);
              }
              return null;
            }
          }
        }
        return super.visitVariable(variableTree, null);
      }

      @Override
      public Void visitModule(ModuleTree moduleTree, Void unused) {
        javadoccablePositions.put(ASTHelpers.getStartPosition(moduleTree), getCurrentPath());
        return super.visitModule(moduleTree, null);
      }
    }.scan(tree, null);
    return javadoccablePositions.buildKeepingLast();
  }

  /// Returns true if the given symbol represents a class that can be documented by Javadoc.
  ///
  /// Notably, anonymous classes and local classes **cannot** have Javadoc.
  private static boolean isJavadoccableClass(Symbol sym) {
    // enclClass returns sym if sym is a ClassSymbol, which is what we want in this case
    ClassSymbol classSym = sym.enclClass();
    return classSym != null && !classSym.isDirectlyOrIndirectlyLocal();
  }

  private JavadocUtils() {}
}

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

import static com.google.errorprone.BugPattern.SeverityLevel.WARNING;
import static com.google.errorprone.bugpatterns.javadoc.JavadocUtils.diagnosticPosition;
import static com.google.errorprone.bugpatterns.javadoc.JavadocUtils.forEachMarkdownRegion;
import static com.google.errorprone.bugpatterns.javadoc.JavadocUtils.getDiagnosticPosition;
import static com.google.errorprone.bugpatterns.javadoc.JavadocUtils.getDocTreeEndPosition;
import static com.google.errorprone.bugpatterns.javadoc.JavadocUtils.getDocTreeStartPosition;
import static com.google.errorprone.bugpatterns.javadoc.JavadocUtils.isMarkdownComment;
import static com.google.errorprone.bugpatterns.javadoc.JavadocUtils.replaceDocTree;
import static com.google.errorprone.matchers.Description.NO_MATCH;

import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Range;
import com.google.common.collect.RangeSet;
import com.google.common.collect.TreeRangeSet;
import com.google.errorprone.BugPattern;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker;
import com.google.errorprone.bugpatterns.BugChecker.ClassTreeMatcher;
import com.google.errorprone.bugpatterns.BugChecker.MethodTreeMatcher;
import com.google.errorprone.bugpatterns.BugChecker.VariableTreeMatcher;
import com.google.errorprone.bugpatterns.javadoc.JavadocUtils.MarkdownRegion;
import com.google.errorprone.fixes.SuggestedFix;
import com.google.errorprone.matchers.Description;
import com.sun.source.doctree.DocTree;
import com.sun.source.doctree.EndElementTree;
import com.sun.source.doctree.ErroneousTree;
import com.sun.source.doctree.LinkTree;
import com.sun.source.doctree.LiteralTree;
import com.sun.source.doctree.ReferenceTree;
import com.sun.source.doctree.SeeTree;
import com.sun.source.doctree.SnippetTree;
import com.sun.source.doctree.StartElementTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.DocTreePath;
import com.sun.source.util.DocTreePathScanner;
import com.sun.tools.javac.parser.Tokens.Comment;
import com.sun.tools.javac.tree.DCTree.DCDocComment;
import com.sun.tools.javac.util.Position;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;
import org.commonmark.node.AbstractVisitor;
import org.commonmark.node.Code;
import org.commonmark.node.FencedCodeBlock;
import org.commonmark.node.HtmlBlock;
import org.commonmark.node.HtmlInline;
import org.commonmark.node.Image;
import org.commonmark.node.IndentedCodeBlock;
import org.commonmark.node.Link;
import org.commonmark.node.LinkReferenceDefinition;
import org.commonmark.node.Node;
import org.commonmark.node.SourceSpan;
import org.jspecify.annotations.Nullable;
import org.safere.Matcher;
import org.safere.Pattern;

/// Finds unescaped entities in Javadocs.
///
/// @author ghm@google.com (Graeme Morgan)
@BugPattern(
    summary =
        "Javadoc is interpreted as HTML, so HTML entities such as &, <, > must be escaped. If this"
            + " finding seems wrong (e.g. is within a @code or @literal tag), check whether the tag"
            + " could be malformed and not recognised by the compiler.",
    severity = WARNING,
    documentSuppression = false)
public final class UnescapedEntity extends BugChecker
    implements ClassTreeMatcher, MethodTreeMatcher, VariableTreeMatcher {

  private static final ImmutableSet<String> PRE_TAGS = ImmutableSet.of("pre", "code");

  private static final String TYPE = "[A-Z][a-zA-Z0-9_]*";

  private static final String TYPE_PARAMETERS = "[A-Z][A-Za-z0-9,.& ]+";

  private static final Pattern GENERIC_PATTERN =
      Pattern.compile(
          String.format("(%s<%s>|%s<%s<%s>>)", TYPE, TYPE_PARAMETERS, TYPE, TYPE, TYPE_PARAMETERS));

  /// Pattern for code/literal tags which should not be wrapped in a code tag, as they contain HTML
  /// entities, annotations, or other tags.
  private static final Pattern SHOULD_NOT_WRAP =
      Pattern.compile("&[a-zA-Z0-9]+;|&#[0-9]+;|&#x[0-9a-fA-F]+;|\n *\\*\\s*@|\\{@(literal|code)");

  /// Matches single-type-argument angle brackets (e.g. `<String>` in `List<String>`) that
  /// CommonMark parses as `HtmlInline`.
  private static final Pattern GENERIC_HTML_TAG = Pattern.compile("^<[A-Z][a-zA-Z0-9_]*>$");

  @Override
  public Description matchClass(ClassTree classTree, VisitorState state) {
    return handle(JavadocUtils.getDocTreePath(state), state);
  }

  @Override
  public Description matchMethod(MethodTree methodTree, VisitorState state) {
    return handle(JavadocUtils.getDocTreePath(state), state);
  }

  @Override
  public Description matchVariable(VariableTree variableTree, VisitorState state) {
    return handle(JavadocUtils.getDocTreePath(state), state);
  }

  private Description handle(@Nullable DocTreePath path, VisitorState state) {
    if (path == null) {
      return NO_MATCH;
    }
    DCDocComment dcDocComment = (DCDocComment) path.getDocComment();
    Comment comment = dcDocComment.comment;
    boolean isMarkdown = isMarkdownComment(dcDocComment);
    Matcher matcher = GENERIC_PATTERN.matcher(comment.getText());
    RangeSet<Integer> generics = TreeRangeSet.create();
    while (matcher.find()) {
      generics.add(
          Range.closedOpen(
              comment.getSourcePos(matcher.start()), comment.getSourcePos(matcher.end())));
    }
    if (isMarkdown && generics.isEmpty()) {
      // javac does not parse HTML entities or elements in Markdown comments, so EntityChecker is a
      // no-op and there is nothing to check when no generics match.
      return NO_MATCH;
    }
    RangesFinder rangesFinder = new RangesFinder(state, isMarkdown);
    // In Markdown comments, StartElement/EndElement never appear, so RangesFinder only excludes
    // inline Javadoc tags ({@code}, {@literal}, {@link}, @see, @snippet).
    rangesFinder.scan(path, null);
    RangeSet<Integer> htmlBlocks = TreeRangeSet.create();
    if (isMarkdown) {
      collectMarkdownRanges(dcDocComment, rangesFinder.dontEmitCodeFix, htmlBlocks);
    }
    RangeSet<Integer> emittedFixes =
        fixGenerics(
            generics,
            rangesFinder.preTags,
            rangesFinder.dontEmitCodeFix,
            htmlBlocks,
            isMarkdown,
            state);
    if (!isMarkdown) {
      // javac does not emit ErroneousTree for HTML entities in Markdown comments.
      new EntityChecker(state, generics, rangesFinder.preTags, emittedFixes).scan(path, null);
    }
    return NO_MATCH;
  }

  private RangeSet<Integer> fixGenerics(
      RangeSet<Integer> generics,
      RangeSet<Integer> preTags,
      RangeSet<Integer> dontEmitCodeFix,
      RangeSet<Integer> htmlBlocks,
      boolean isMarkdown,
      VisitorState state) {
    RangeSet<Integer> emittedFixes = TreeRangeSet.create();
    for (Range<Integer> range : generics.asRanges()) {
      if (emittedFixes.intersects(range) || dontEmitCodeFix.intersects(range)) {
        continue;
      }
      Range<Integer> regionToWrap = preTags.rangeContaining(range.lowerEndpoint());
      if (regionToWrap == null) {
        regionToWrap = range;
      }
      emittedFixes.add(regionToWrap);
      boolean useBackticks = isMarkdown && !htmlBlocks.intersects(range);
      state.reportMatch(
          buildDescription(getDiagnosticPosition(range.lowerEndpoint(), state.getPath().getLeaf()))
              .setMessage(
                  "This looks like a type with type parameters. The < and > characters here"
                      + " will be interpreted as HTML, which can be avoided by wrapping it in"
                      + " %s.",
                  useBackticks ? "backticks" : "a {@code } tag")
              .addFix(useBackticks ? wrapInBackticks(regionToWrap) : wrapInCodeTag(regionToWrap))
              .build());
    }
    return emittedFixes;
  }

  private static void collectMarkdownRanges(
      DCDocComment docComment, RangeSet<Integer> dontEmitCodeFix, RangeSet<Integer> htmlBlocks) {
    forEachMarkdownRegion(
        docComment,
        region ->
            region
                .document()
                .accept(new MarkdownRangeCollector(region, dontEmitCodeFix, htmlBlocks)));
  }

  private static final class MarkdownRangeCollector extends AbstractVisitor {
    private final MarkdownRegion region;
    private final RangeSet<Integer> dontEmitCodeFix;
    private final RangeSet<Integer> htmlBlocks;

    private MarkdownRangeCollector(
        MarkdownRegion region, RangeSet<Integer> dontEmitCodeFix, RangeSet<Integer> htmlBlocks) {
      this.region = region;
      this.dontEmitCodeFix = dontEmitCodeFix;
      this.htmlBlocks = htmlBlocks;
    }

    @Override
    public void visit(Code code) {
      region.addNodeSourceRanges(code, dontEmitCodeFix);
    }

    @Override
    public void visit(FencedCodeBlock fencedCodeBlock) {
      region.addNodeSourceRanges(fencedCodeBlock, dontEmitCodeFix);
    }

    @Override
    public void visit(IndentedCodeBlock indentedCodeBlock) {
      region.addNodeSourceRanges(indentedCodeBlock, dontEmitCodeFix);
    }

    @Override
    public void visit(LinkReferenceDefinition linkReferenceDefinition) {
      region.addNodeSourceRanges(linkReferenceDefinition, dontEmitCodeFix);
    }

    @Override
    public void visit(Link link) {
      handleLinkOrImage(link);
    }

    @Override
    public void visit(Image image) {
      handleLinkOrImage(image);
    }

    @Override
    public void visit(HtmlBlock htmlBlock) {
      // CommonMark does not parse backticks inside HTML blocks, so generics
      // there must use {@code ...}. Ignore HTML comments altogether.
      RangeSet<Integer> target =
          htmlBlock.getLiteral().stripLeading().startsWith("<!--") ? dontEmitCodeFix : htmlBlocks;
      region.addNodeSourceRanges(htmlBlock, target);
    }

    @Override
    public void visit(HtmlInline htmlInline) {
      // CommonMark parses single generic type arguments like `<String>` in
      // `List<String>` as HtmlInline. Exclude other inline HTML (comments and
      // tag attributes) without excluding generics.
      if (!GENERIC_HTML_TAG.matcher(htmlInline.getLiteral()).matches()) {
        region.addNodeSourceRanges(htmlInline, dontEmitCodeFix);
      }
    }

    private void handleLinkOrImage(Node node) {
      // Visit the link/image label so unescaped generics in label text are still
      // checked, while excluding the destination and title after the label.
      visitChildren(node);
      if (node.getSourceSpans().isEmpty()) {
        return;
      }
      int afterLabel = node.getSourceSpans().getFirst().getInputIndex();
      for (Node child = node.getLastChild(); child != null; child = child.getPrevious()) {
        if (!child.getSourceSpans().isEmpty()) {
          SourceSpan lastSpan = child.getSourceSpans().getLast();
          afterLabel = lastSpan.getInputIndex() + lastSpan.getLength();
          break;
        }
      }
      for (SourceSpan span : node.getSourceSpans()) {
        int spanStart = Math.max(span.getInputIndex(), afterLabel);
        int spanEnd = span.getInputIndex() + span.getLength();
        if (spanStart < spanEnd) {
          region.addSourceRanges(spanStart, spanEnd, dontEmitCodeFix);
        }
      }
    }
  }

  private static final class RangesFinder extends DocTreePathScanner<Void, Void> {
    private final VisitorState state;
    private final boolean isMarkdown;

    /// Ranges of `<pre>` and `<code>` tags that could reasonably have an inner `@code` tag put
    /// inside them to escape HTML.
    private final RangeSet<Integer> preTags = TreeRangeSet.create();

    /// Ranges of source code which should not have an inner `@code` tag. This could be because
    /// they're already escaping literals, or because it's a `<pre>` block with already-escaped
    /// HTML.
    private final RangeSet<Integer> dontEmitCodeFix = TreeRangeSet.create();

    private final Deque<Integer> startPosStack = new ArrayDeque<>();
    private boolean containsAnotherTag = false;

    private RangesFinder(VisitorState state, boolean isMarkdown) {
      this.state = state;
      this.isMarkdown = isMarkdown;
    }

    @Override
    public Void visitStartElement(StartElementTree startTree, Void unused) {
      if (PRE_TAGS.contains(startTree.getName().toString())) {
        startPosStack.offerLast(getDocTreeEndPosition(startTree, state));
        containsAnotherTag = false;
      }
      return super.visitStartElement(startTree, null);
    }

    @Override
    public Void visitEndElement(EndElementTree endTree, Void unused) {
      if (PRE_TAGS.contains(endTree.getName().toString())) {
        if (!containsAnotherTag) {
          Integer startPos = startPosStack.pollLast();
          if (startPos != null) {
            int endPos = getDocTreeStartPosition(endTree, state);
            String source = state.getSourceCode(startPos, endPos).toString();
            if (SHOULD_NOT_WRAP.matcher(source).find()) {
              dontEmitCodeFix.add(Range.closed(startPos, endPos));
            } else {
              preTags.add(Range.closed(startPos, endPos));
            }
          }
        }
        containsAnotherTag = true;
        return super.visitEndElement(endTree, null);
      }
      return super.visitEndElement(endTree, null);
    }

    @Override
    public Void visitLink(LinkTree linkTree, Void unused) {
      if (!isMarkdown) {
        excludeFromCodeFixes(linkTree);
      }
      return super.visitLink(linkTree, null);
    }

    @Override
    public Void visitLiteral(LiteralTree literalTree, Void unused) {
      excludeFromCodeFixes(literalTree);
      return super.visitLiteral(literalTree, null);
    }

    @Override
    public Void visitReference(ReferenceTree referenceTree, Void unused) {
      excludeFromCodeFixes(referenceTree);
      return super.visitReference(referenceTree, null);
    }

    @Override
    public Void visitSee(SeeTree seeTree, Void unused) {
      excludeFromCodeFixes(seeTree);
      return super.visitSee(seeTree, null);
    }

    @Override
    public Void visitSnippet(SnippetTree snippetTree, Void unused) {
      excludeFromCodeFixes(snippetTree);
      return super.visitSnippet(snippetTree, null);
    }

    private void excludeFromCodeFixes(DocTree tree) {
      int startPos = getDocTreeStartPosition(tree, state);
      int endPos = getDocTreeEndPosition(tree, state);
      if (startPos != Position.NOPOS && endPos != Position.NOPOS) {
        dontEmitCodeFix.add(Range.closed(startPos, endPos));
      }
    }
  }

  private final class EntityChecker extends DocTreePathScanner<Void, Void> {
    private final VisitorState state;
    private final RangeSet<Integer> generics;
    private final RangeSet<Integer> preTags;
    private final RangeSet<Integer> emittedFixes;

    private EntityChecker(
        VisitorState state,
        RangeSet<Integer> generics,
        RangeSet<Integer> preTags,
        RangeSet<Integer> emittedFixes) {
      this.state = state;
      this.generics = generics;
      this.preTags = preTags;
      this.emittedFixes = emittedFixes;
    }

    @Override
    public Void visitErroneous(ErroneousTree erroneousTree, Void unused) {
      if (erroneousTree.getBody().equals("&")) {
        generateFix("&amp;").ifPresent(state::reportMatch);
        return super.visitErroneous(erroneousTree, null);
      }
      if (erroneousTree.getBody().equals("<")) {
        generateFix("&lt;").ifPresent(state::reportMatch);
        return super.visitErroneous(erroneousTree, null);
      }
      if (erroneousTree.getBody().equals(">")) {
        generateFix("&gt;").ifPresent(state::reportMatch);
        return super.visitErroneous(erroneousTree, null);
      }
      return super.visitErroneous(erroneousTree, null);
    }

    private Optional<Description> generateFix(String replacement) {
      int startPosition = getDocTreeStartPosition(getCurrentPath().getLeaf(), state);
      if (emittedFixes.contains(startPosition)) {
        // We already emitted a fix surrounding this location.
        return Optional.empty();
      }
      Range<Integer> containingPre = preTags.rangeContaining(startPosition);
      if (containingPre == null) {
        return generics.contains(startPosition)
            ? Optional.of(replacementFix(replacement))
            : Optional.empty();
      }
      if (emittedFixes.intersects(containingPre)) {
        return Optional.empty();
      }

      emittedFixes.add(containingPre);

      SuggestedFix fix = wrapInCodeTag(containingPre);
      return Optional.of(
          buildDescription(diagnosticPosition(getCurrentPath(), state))
              .setMessage(
                  "This HTML entity is invalid. Enclosing the code in this <pre>/<code> tag with"
                      + " a {@code } block will force Javadoc to interpret HTML literally.")
              .addFix(fix)
              .build());
    }

    private Description replacementFix(String replacement) {
      return describeMatch(
          diagnosticPosition(getCurrentPath(), state),
          replaceDocTree(getCurrentPath().getLeaf(), replacement, state));
    }
  }

  private static SuggestedFix wrapInCodeTag(Range<Integer> containingPre) {
    return SuggestedFix.builder()
        .replace(containingPre.lowerEndpoint(), containingPre.lowerEndpoint(), "{@code ")
        .replace(containingPre.upperEndpoint(), containingPre.upperEndpoint(), "}")
        .build();
  }

  private static SuggestedFix wrapInBackticks(Range<Integer> range) {
    return SuggestedFix.builder()
        .replace(range.lowerEndpoint(), range.lowerEndpoint(), "`")
        .replace(range.upperEndpoint(), range.upperEndpoint(), "`")
        .build();
  }
}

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

import static com.google.common.collect.ImmutableSet.toImmutableSet;
import static com.google.common.collect.Iterables.getFirst;
import static com.google.errorprone.BugPattern.SeverityLevel.WARNING;
import static com.google.errorprone.bugpatterns.javadoc.JavadocTag.inlineTag;
import static com.google.errorprone.bugpatterns.javadoc.JavadocUtils.diagnosticPosition;
import static com.google.errorprone.bugpatterns.javadoc.JavadocUtils.getDiagnosticPosition;
import static com.google.errorprone.bugpatterns.javadoc.JavadocUtils.getRawTextContent;
import static com.google.errorprone.bugpatterns.javadoc.JavadocUtils.isMarkdownComment;
import static com.google.errorprone.bugpatterns.javadoc.JavadocUtils.markdownCodeRanges;
import static java.util.stream.Collectors.joining;

import com.google.common.base.Splitter;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.RangeSet;
import com.google.errorprone.BugPattern;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker;
import com.google.errorprone.bugpatterns.BugChecker.ClassTreeMatcher;
import com.google.errorprone.bugpatterns.BugChecker.MethodTreeMatcher;
import com.google.errorprone.bugpatterns.BugChecker.VariableTreeMatcher;
import com.google.errorprone.bugpatterns.javadoc.JavadocTag.TagType;
import com.google.errorprone.fixes.SuggestedFix;
import com.google.errorprone.matchers.Description;
import com.google.errorprone.util.FindIdentifiers;
import com.sun.source.doctree.DocTree;
import com.sun.source.doctree.ErroneousTree;
import com.sun.source.doctree.TextTree;
import com.sun.source.doctree.UnknownInlineTagTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.DocTreePath;
import com.sun.source.util.DocTreePathScanner;
import com.sun.tools.javac.code.Kinds.KindSelector;
import com.sun.tools.javac.code.Symbol;
import com.sun.tools.javac.code.Symbol.TypeSymbol;
import com.sun.tools.javac.parser.Tokens.Comment;
import com.sun.tools.javac.tree.DCTree;
import com.sun.tools.javac.tree.DCTree.DCDocComment;
import com.sun.tools.javac.tree.DCTree.DCInlineTag;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import javax.inject.Inject;
import org.jspecify.annotations.Nullable;
import org.safere.Matcher;
import org.safere.Pattern;

/// Matches invalid Javadoc tags, and tries to suggest fixes.
///
/// @author ghm@google.com (Graeme Morgan)
@BugPattern(summary = "This tag is invalid.", severity = WARNING, documentSuppression = false)
public final class InvalidInlineTag extends BugChecker
    implements ClassTreeMatcher, MethodTreeMatcher, VariableTreeMatcher {

  private static final Pattern PARAM_MATCHER = Pattern.compile("\\{?@param ([a-zA-Z0-9]+)}?");

  private static final Pattern ANCHORED_PARAM_MATCHER =
      Pattern.compile("^\\{?@param ([a-zA-Z0-9]+)}?");

  private static final Splitter DOT_SPLITTER = Splitter.on('.');

  private final KnownTags knownTags;

  @Inject
  InvalidInlineTag(KnownTags knownTags) {
    this.knownTags = knownTags;
  }

  private void scanTags(
      VisitorState state, Context context, ImmutableSet<String> parameters, DocTreePath path) {
    new InvalidTagChecker(state, context, parameters, isMarkdownComment(path.getDocComment()))
        .scan(path, null);
  }

  private enum Context {
    CLASS(JavadocTag.VALID_CLASS_TAGS),
    METHOD(JavadocTag.VALID_METHOD_TAGS),
    VARIABLE(JavadocTag.VALID_VARIABLE_TAGS);

    final ImmutableSet<JavadocTag> validTags;
    final Pattern misplacedCurly;
    final Pattern parensRatherThanCurly;

    Context(ImmutableSet<JavadocTag> validTags) {
      this.validTags = validTags;
      String validInlineTags =
          validTags.stream()
              .filter(tag -> tag.type() == TagType.INLINE)
              .map(JavadocTag::name)
              .collect(joining("|"));
      this.misplacedCurly = Pattern.compile(String.format("@(%s)\\{", validInlineTags));
      this.parensRatherThanCurly = Pattern.compile(String.format("\\(@(%s)", validInlineTags));
    }
  }

  @Override
  public Description matchClass(ClassTree classTree, VisitorState state) {
    DocTreePath path = JavadocUtils.getDocTreePath(state);
    if (path != null) {
      ImmutableSet<String> parameters = ImmutableSet.of();
      scanTags(state, Context.CLASS, parameters, path);
    }
    return Description.NO_MATCH;
  }

  @Override
  public Description matchMethod(MethodTree methodTree, VisitorState state) {
    DocTreePath path = JavadocUtils.getDocTreePath(state);
    if (path != null) {
      ImmutableSet<String> parameters =
          methodTree.getParameters().stream()
              .map(v -> v.getName().toString())
              .collect(toImmutableSet());
      scanTags(state, Context.METHOD, parameters, path);
    }
    return Description.NO_MATCH;
  }

  @Override
  public Description matchVariable(VariableTree variableTree, VisitorState state) {
    DocTreePath path = JavadocUtils.getDocTreePath(state);
    if (path != null) {
      scanTags(state, Context.VARIABLE, /* parameters= */ ImmutableSet.of(), path);
    }
    return Description.NO_MATCH;
  }

  static String getMessageForInvalidTagInTraditionalJavadoc(String paramName) {
    return getMessageForInvalidTag(paramName, String.format("{@code %s}", paramName));
  }

  private static String getMessageForInvalidTag(String paramName, String formattedCode) {
    return String.format(
        "@%1$s is not a valid tag, but is a parameter name. "
            + "Use %2$s to refer to parameter names inline.",
        paramName, formattedCode);
  }

  final class InvalidTagChecker extends DocTreePathScanner<Void, Void> {
    private final VisitorState state;

    private final ImmutableSet<String> parameters;
    private final Context context;
    private final boolean isMarkdown;

    private final Set<DocTree> fixedTags = new HashSet<>();
    private @Nullable RangeSet<Integer> markdownCodeRanges;

    private InvalidTagChecker(
        VisitorState state, Context context, ImmutableSet<String> parameters, boolean isMarkdown) {
      this.state = state;
      this.context = context;
      this.parameters = parameters;
      this.isMarkdown = isMarkdown;
    }

    @Override
    public Void visitErroneous(ErroneousTree erroneousTree, Void unused) {
      Matcher matcher = ANCHORED_PARAM_MATCHER.matcher(erroneousTree.getBody());
      if (matcher.find()) {
        String parameterName = matcher.group(1);
        if (parameters.contains(parameterName)) {
          String formattedCode = formatAsCode(parameterName);
          String message =
              String.format(
                  "@param cannot be used inline to refer to parameters; %s is recommended",
                  formattedCode);
          state.reportMatch(
              buildDescription(diagnosticPosition(getCurrentPath(), state))
                  .setMessage(message)
                  .addFix(JavadocUtils.replaceDocTree(erroneousTree, formattedCode, state))
                  .build());
        }
      }
      return null;
    }

    @Override
    public Void visitText(TextTree node, Void unused) {
      handleTextNode(node, node.getBody(), /* isRawMarkdown= */ false);
      return super.visitText(node, null);
    }

    private void handleTextNode(DocTree node, String body, boolean isRawMarkdown) {
      handleMalformedTags(node, body, isRawMarkdown);
      handleIncorrectParens(node, body, isRawMarkdown);
      handleDanglingParams(node, body, isRawMarkdown);
    }

    private void handleMalformedTags(DocTree node, String body, boolean isRawMarkdown) {
      int nodePos = ((DCTree) node).pos;
      Matcher matcher = context.misplacedCurly.matcher(body);
      Comment comment = ((DCDocComment) getCurrentPath().getDocComment()).comment;
      while (matcher.find()) {
        int beforeAt = comment.getSourcePos(nodePos + matcher.start());
        if (isRawMarkdown && isInMarkdownCode(beforeAt)) {
          continue;
        }
        int startOfCurly = comment.getSourcePos(nodePos + matcher.end(1));
        SuggestedFix fix =
            SuggestedFix.builder()
                .replace(beforeAt, beforeAt, "{")
                .replace(startOfCurly, startOfCurly + 1, " ")
                .build();
        state.reportMatch(
            describeMatch(
                getDiagnosticPosition(beforeAt, getCurrentPath().getTreePath().getLeaf()), fix));
      }
    }

    private void handleIncorrectParens(DocTree node, String body, boolean isRawMarkdown) {
      int nodePos = ((DCTree) node).pos;
      Matcher matcher = context.parensRatherThanCurly.matcher(body);
      Comment comment = ((DCDocComment) getCurrentPath().getDocComment()).comment;
      while (matcher.find()) {
        int beforeAt = comment.getSourcePos(nodePos + matcher.start());
        if (isRawMarkdown && isInMarkdownCode(beforeAt)) {
          continue;
        }
        SuggestedFix.Builder fix = SuggestedFix.builder().replace(beforeAt, beforeAt + 1, "{");

        Optional<Integer> found = findClosingBrace(body, matcher.start(1));
        found.ifPresent(pos -> {
          int closing = comment.getSourcePos(nodePos + pos);
          fix.replace(closing, closing + 1, "}");
        });

        state.reportMatch(
            buildDescription(
                    getDiagnosticPosition(beforeAt, getCurrentPath().getTreePath().getLeaf()))
                .setMessage(
                    String.format(
                        "Curly braces should be used for inline Javadoc tags: {@%s ...}",
                        matcher.group(1)))
                .addFix(fix.build())
                .build());
      }
    }

    /// Looks for a matching closing brace, if one is found.
    private Optional<Integer> findClosingBrace(String body, int startPos) {
      int parenDepth = 0;
      for (int pos = startPos; pos < body.length(); ++pos) {
        char c = body.charAt(pos);
        switch (c) {
          case '(' -> {
            parenDepth++;
            continue;
          }
          case ')' -> {
            if (parenDepth == 0) {
              return Optional.of(pos);
            }
            parenDepth--;
          }
          case '}' -> {
            return Optional.empty();
          }
          default -> {}
        }
      }
      return Optional.empty();
    }

    private void handleDanglingParams(DocTree node, String body, boolean isRawMarkdown) {
      int nodePos = ((DCTree) node).pos;
      Matcher matcher = PARAM_MATCHER.matcher(body);
      Comment comment = ((DCDocComment) getCurrentPath().getDocComment()).comment;
      while (matcher.find()) {
        int startPos = comment.getSourcePos(nodePos + matcher.start());
        if (isRawMarkdown && isInMarkdownCode(startPos)) {
          continue;
        }
        int endPos = comment.getSourcePos(nodePos + matcher.end());
        SuggestedFix fix = SuggestedFix.replace(startPos, endPos, formatAsCode(matcher.group(1)));
        state.reportMatch(
            describeMatch(
                getDiagnosticPosition(startPos, getCurrentPath().getTreePath().getLeaf()), fix));
      }
    }

    private boolean isInMarkdownCode(int sourcePos) {
      if (markdownCodeRanges == null) {
        markdownCodeRanges = markdownCodeRanges((DCDocComment) getCurrentPath().getDocComment());
      }
      return markdownCodeRanges.contains(sourcePos);
    }

    private String formatAsCode(String text) {
      return isMarkdown ? String.format("`%s`", text) : String.format("{@code %s}", text);
    }

    @Override
    public Void visitUnknownInlineTag(UnknownInlineTagTree unknownInlineTagTree, Void unused) {
      String name = unknownInlineTagTree.getTagName();
      if (knownTags.isKnownTag(inlineTag(name))) {
        return null;
      }
      if (name.equals("param")) {
        CharSequence text =
            state.getSourceCode(
                JavadocUtils.getDocTreeStartPosition(unknownInlineTagTree, state),
                JavadocUtils.getDocTreeEndPosition(unknownInlineTagTree, state));
        Matcher matcher = PARAM_MATCHER.matcher(text);
        if (matcher.find()) {
          String parameterName = matcher.group(1);
          if (parameters.contains(parameterName)) {
            String formattedCode = formatAsCode(parameterName);
            String message =
                String.format(
                    "@param cannot be used inline to refer to parameters; %s is recommended",
                    formattedCode);
            state.reportMatch(
                buildDescription(diagnosticPosition(getCurrentPath(), state))
                    .setMessage(message)
                    .addFix(JavadocUtils.replaceDocTree(unknownInlineTagTree, formattedCode, state))
                    .build());
          }
          fixedTags.add(unknownInlineTagTree);
          return super.visitUnknownInlineTag(unknownInlineTagTree, null);
        }
      }
      if (parameters.contains(name)) {
        String formattedCode = formatAsCode(name);
        state.reportMatch(
            buildDescription(diagnosticPosition(getCurrentPath(), state))
                .setMessage(getMessageForInvalidTag(name, formattedCode))
                .addFix(JavadocUtils.replaceDocTree(unknownInlineTagTree, formattedCode, state))
                .build());
        fixedTags.add(unknownInlineTagTree);
        return super.visitUnknownInlineTag(unknownInlineTagTree, null);
      }
      if (isProbablyType(name)) {
        int startPos = JavadocUtils.getDocTreeStartPosition(unknownInlineTagTree, state);
        String message =
            String.format(
                "The tag {@%1$s} is not valid, and will not display or cross-link "
                    + "to the type %1$s correctly. Prefer {@link %1$s}.",
                name);
        state.reportMatch(
            buildDescription(diagnosticPosition(getCurrentPath(), state))
                .setMessage(message)
                .addFix(SuggestedFix.replace(startPos, startPos + 2, "{@link "))
                .build());
        fixedTags.add(unknownInlineTagTree);
        return super.visitUnknownInlineTag(unknownInlineTagTree, null);
      }
      reportUnknownTag(unknownInlineTagTree, inlineTag(name));
      return super.visitUnknownInlineTag(unknownInlineTagTree, null);
    }

    private boolean isProbablyType(String name) {
      Symbol typeSymbol =
          FindIdentifiers.findIdent(
              getFirst(DOT_SPLITTER.split(name), null), state, KindSelector.TYP);
      return typeSymbol instanceof TypeSymbol
          || name.chars().filter(c -> c == '.').count() >= 3
          || name.contains("#");
    }

    private void reportUnknownTag(DocTree docTree, JavadocTag tag) {
      if (context.validTags.contains(JavadocTag.blockTag(tag.name()))) {
        state.reportMatch(
            buildDescription(diagnosticPosition(getCurrentPath(), state))
                .setMessage(
                    String.format(
                        "Tag name `%s` is not a valid inline tag, but it is a valid block tag.",
                        tag.name()))
                .build());
        fixedTags.add(docTree);
        return;
      }
      Optional<String> bestMatch =
          JavadocUtils.getBestMatch(
              tag.name(),
              /* maxEditDistance= */ 2,
              context.validTags.stream()
                  .filter(t -> t.type().equals(tag.type()))
                  .map(JavadocTag::name)
                  .collect(toImmutableSet()));
      int pos =
          JavadocUtils.getDocTreeStartPosition(docTree, state)
              + docTree.toString().indexOf(tag.name());
      String message = String.format("Tag name `%s` is unknown.", tag.name());
      state.reportMatch(
          bestMatch
              .map(bm ->
                  buildDescription(diagnosticPosition(getCurrentPath(), state))
                      .setMessage(message + String.format(" Did you mean tag `%s`?", bm))
                      .addFix(SuggestedFix.replace(pos, pos + tag.name().length(), bm))
                      .build())
              .orElse(
                  buildDescription(diagnosticPosition(getCurrentPath(), state))
                      .setMessage(
                          message
                              + " If this is a commonly-used custom tag, please "
                              + "click 'not useful' and file a bug.")
                      .build()));
      fixedTags.add(docTree);
    }

    @Override
    public Void scan(DocTree docTree, Void unused) {
      // Intercept JDK 23+ RawTextTree here rather than overriding visitRawText to stay compatible
      // with --source 21.
      if (isMarkdown && docTree != null) {
        String rawContent = getRawTextContent(docTree);
        if (rawContent != null) {
          handleTextNode(docTree, rawContent, /* isRawMarkdown= */ true);
          return null;
        }
      }
      super.scan(docTree, null);
      // Don't complain about this unknown tag if we already generated a better fix for it.
      if (fixedTags.contains(docTree)) {
        return null;
      }
      if (!(docTree instanceof DCInlineTag<?> dCInlineTag)) {
        return null;
      }
      String tagName = dCInlineTag.getTagName();
      JavadocTag tag = inlineTag(tagName);
      if (context.validTags.contains(tag) || knownTags.isKnownTag(tag)) {
        return null;
      }
      String message =
          String.format("The tag @%s is not allowed on this type of element.", tag.name());
      state.reportMatch(
          buildDescription(diagnosticPosition(getCurrentPath(), state))
              .setMessage(message)
              .addFix(JavadocUtils.replaceDocTree(docTree, "", state))
              .build());
      return null;
    }
  }
}

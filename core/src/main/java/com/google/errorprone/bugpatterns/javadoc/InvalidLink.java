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
import static com.google.errorprone.BugPattern.SeverityLevel.WARNING;
import static com.google.errorprone.bugpatterns.javadoc.JavadocUtils.diagnosticPosition;
import static com.google.errorprone.bugpatterns.javadoc.JavadocUtils.getDocComment;
import static com.google.errorprone.bugpatterns.javadoc.JavadocUtils.getDocTreePath;
import static com.google.errorprone.bugpatterns.javadoc.JavadocUtils.getDocTreeStartPosition;
import static com.google.errorprone.bugpatterns.javadoc.JavadocUtils.isMarkdownComment;
import static com.google.errorprone.bugpatterns.javadoc.JavadocUtils.isSyntheticMarkdownLink;
import static com.google.errorprone.bugpatterns.javadoc.JavadocUtils.replaceDocTree;
import static com.google.errorprone.matchers.Description.NO_MATCH;
import static com.google.errorprone.util.ErrorProneLog.deferredDiagnosticHandler;

import com.google.common.collect.ImmutableSet;
import com.google.errorprone.BugPattern;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker;
import com.google.errorprone.bugpatterns.BugChecker.ClassTreeMatcher;
import com.google.errorprone.bugpatterns.BugChecker.MethodTreeMatcher;
import com.google.errorprone.bugpatterns.BugChecker.VariableTreeMatcher;
import com.google.errorprone.fixes.SuggestedFix;
import com.google.errorprone.matchers.Description;
import com.sun.source.doctree.DocTree;
import com.sun.source.doctree.ErroneousTree;
import com.sun.source.doctree.LinkTree;
import com.sun.source.doctree.ReferenceTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.DocTreePath;
import com.sun.source.util.DocTreePathScanner;
import com.sun.tools.javac.api.JavacTrees;
import com.sun.tools.javac.tree.DCTree;
import com.sun.tools.javac.tree.DCTree.DCDocComment;
import com.sun.tools.javac.tree.DCTree.DCText;
import com.sun.tools.javac.tree.DocTreeMaker;
import com.sun.tools.javac.util.Log;
import com.sun.tools.javac.util.Position;
import javax.lang.model.element.Element;
import org.safere.Matcher;
import org.safere.Pattern;

/// Finds some common errors in `@link` tags.
@BugPattern(summary = "This @link tag looks wrong.", severity = WARNING)
public final class InvalidLink extends BugChecker
    implements ClassTreeMatcher, MethodTreeMatcher, VariableTreeMatcher {

  private static final Pattern EXTRACT_TARGET = Pattern.compile("([^}]*)}");

  @Override
  public Description matchClass(ClassTree classTree, VisitorState state) {
    DocTreePath path = getDocTreePath(state);
    if (path != null) {
      new InvalidLinkChecker(
              state,
              classTree,
              /* parameters= */ ImmutableSet.of(),
              isMarkdownComment(path.getDocComment()))
          .scan(path, null);
    }
    return NO_MATCH;
  }

  @Override
  public Description matchMethod(MethodTree methodTree, VisitorState state) {
    DocTreePath path = getDocTreePath(state);
    if (path != null) {
      ImmutableSet<String> parameters =
          methodTree.getParameters().stream()
              .map(v -> v.getName().toString())
              .collect(toImmutableSet());
      new InvalidLinkChecker(state, methodTree, parameters, isMarkdownComment(path.getDocComment()))
          .scan(path, null);
    }
    return NO_MATCH;
  }

  @Override
  public Description matchVariable(VariableTree variableTree, VisitorState state) {
    DocTreePath path = getDocTreePath(state);
    if (path != null) {
      new InvalidLinkChecker(
              state,
              variableTree,
              /* parameters= */ ImmutableSet.of(),
              isMarkdownComment(path.getDocComment()))
          .scan(path, null);
    }
    return NO_MATCH;
  }

  private final class InvalidLinkChecker extends DocTreePathScanner<Void, Void> {
    private final VisitorState state;
    private final Tree tree;
    private final ImmutableSet<String> parameters;
    private final boolean isMarkdown;

    private InvalidLinkChecker(
        VisitorState state, Tree tree, ImmutableSet<String> parameters, boolean isMarkdown) {
      this.state = state;
      this.tree = tree;
      this.parameters = parameters;
      this.isMarkdown = isMarkdown;
    }

    @Override
    public Void visitErroneous(ErroneousTree erroneousTree, Void unused) {
      String body = erroneousTree.getBody();
      if (body.startsWith("{@link ")) {
        DocTree parent = getCurrentPath().getParentPath().getLeaf();
        if (!(parent instanceof DCDocComment comment)) {
          return null;
        }
        int nextIndex = comment.getFullBody().indexOf(erroneousTree) + 1;
        if (nextIndex >= comment.getFullBody().size()) {
          return null;
        }
        DocTree next = comment.getFullBody().get(nextIndex);
        Matcher match = EXTRACT_TARGET.matcher(next.toString());
        if (!match.matches()) {
          return null;
        }
        String target = match.group(1).trim();
        String reference = erroneousTree.getBody().replaceFirst("\\{@link ", "").trim();
        String fixedLink = fixLink(reference, target);
        DCDocComment docComment = getDocComment(state, tree);
        String nextBody;
        if (next instanceof DCText nextText) {
          nextBody = nextText.text;
        } else if (next.getKind().name().equals("MARKDOWN")) {
          nextBody = next.toString();
        } else {
          return null;
        }
        int closeBrace = nextBody.indexOf('}');
        int nextPos = ((DCTree) next).pos;
        if (closeBrace == -1 || nextPos == Position.NOPOS) {
          return null;
        }
        int startPos = getDocTreeStartPosition(erroneousTree, state);
        int endPos = docComment.comment.getSourcePos(nextPos + closeBrace + 1);
        if (startPos == Position.NOPOS || endPos == Position.NOPOS || startPos > endPos) {
          return null;
        }
        SuggestedFix fix = SuggestedFix.replace(startPos, endPos, fixedLink);
        state.reportMatch(
            buildDescription(diagnosticPosition(getCurrentPath(), state))
                .setMessage(httpLinkMessage())
                .addFix(fix)
                .build());
      }
      return super.visitErroneous(erroneousTree, null);
    }

    @Override
    public Void visitLink(LinkTree linkTree, Void unused) {
      if (linkTree.getReference() == null) {
        return super.visitLink(linkTree, null);
      }
      String reference = linkTree.getReference().getSignature();
      Element element = null;
      boolean crashed = false;
      try {
        element = getElement(linkTree.getReference());
      } catch (NullPointerException | AssertionError e) {
        crashed = true;
      }
      if (crashed) {
        // If the @link crashed javac, report a finding.
        // TODO: cushon - remove if https://bugs.openjdk.org/browse/JDK-8371248 is fixed
        state.reportMatch(
            buildDescription(diagnosticPosition(getCurrentPath(), state))
                .addFix(replaceDocTree(linkTree, formatCode(reference), state))
                .build());
      }
      // Don't warn about fully qualified types; they won't always be known at compile-time.
      if (element != null || (reference.contains(".") && !reference.contains("#"))) {
        return super.visitLink(linkTree, null);
      }
      if (reference.contains("#")) {
        String classPart = reference.substring(0, reference.indexOf('#'));
        if (classPart.isEmpty() || referenceExists(classPart)) {
          state.reportMatch(
              buildDescription(diagnosticPosition(getCurrentPath(), state))
                  .setMessage(
                      String.format(
                          "The reference `%s` to a method doesn't resolve to anything. Is it"
                              + " misspelt, or is the parameter list not correct? See"
                              + " https://docs.oracle.com/javase/8/docs/technotes/tools/unix/javadoc.html#JSSOR654"
                              + " for documentation on how to form method links.%s",
                          reference,
                          reference.contains("<")
                              ? " Note, in particular, that the _erasure_ of generic types should"
                                  + " be used (for example, List rather than List<Foo>)."
                              : ""))
                  .build());
          return super.visitLink(linkTree, null);
        }
      }
      if (parameters.contains(reference)) {
        String message =
            isMarkdown
                ? String.format(
                    "`%1$s` is a parameter; use backticks (`%1$s`) to refer to parameters inline.",
                    reference)
                : String.format(
                    "`%s` is a parameter; use {@code paramName} to refer to parameters inline.",
                    reference);
        state.reportMatch(
            buildDescription(diagnosticPosition(getCurrentPath(), state))
                .setMessage(message)
                .addFix(replaceDocTree(linkTree, formatCode(reference), state))
                .build());
        return super.visitLink(linkTree, null);
      }
      if (!reference.isEmpty()
          && Character.isLowerCase(reference.charAt(0))
          && !reference.contains("#")
          && (!isSyntheticMarkdownLink(linkTree)
              || (!reference.contains("/") && referenceExists("#" + reference)))) {
        String message =
            String.format(
                "`%s` is not known here. Should it be a reference to a method?", reference);
        // TODO(ghm): Find a way (JavacTrees#searchMethod?) to check whether the suggestion is
        // valid.
        int pos = getDocTreeStartPosition(linkTree.getReference(), state);
        Description.Builder description =
            buildDescription(diagnosticPosition(getCurrentPath(), state)).setMessage(message);
        if (pos != Position.NOPOS) {
          description.addFix(SuggestedFix.replace(pos, pos, "#"));
        }
        state.reportMatch(description.build());
        return super.visitLink(linkTree, null);
      }
      return super.visitLink(linkTree, null);
    }

    private boolean referenceExists(String signature) {
      try {
        DocTreeMaker maker = DocTreeMaker.instance(state.context);
        ReferenceTree reference = maker.newReferenceTree(signature);
        return getElement(reference) != null;
      } catch (IllegalArgumentException | NullPointerException | AssertionError e) {
        return false;
      }
    }

    private Element getElement(ReferenceTree reference) {
      Log log = Log.instance(state.context);
      Log.DeferredDiagnosticHandler handler = deferredDiagnosticHandler(log);
      try {
        return JavacTrees.instance(state.context)
            .getElement(new DocTreePath(getCurrentPath(), reference));
      } finally {
        log.popDiagnosticHandler(handler);
      }
    }

    private String fixLink(String reference, String label) {
      if (isMarkdown) {
        label = label.replaceAll("\\s+", " ").trim();
      }
      if (label.isEmpty()) {
        label = "link";
      }
      return isMarkdown
          ? String.format("[%s](%s)", label, reference)
          : String.format("<a href=\"%s\">%s</a>", reference, label);
    }

    private String formatCode(String code) {
      return isMarkdown
          ? String.format("`%s`", code.replaceAll("\\s+", " ").trim())
          : String.format("{@code %s}", code);
    }

    private String httpLinkMessage() {
      return isMarkdown
          ? "Javadoc links cannot be used for HTTP links. Use a Markdown link instead."
          : "{@link} cannot be used for HTTP links. Use an <a> tag instead.";
    }
  }
}

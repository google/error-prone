/*
 * Copyright 2017 The Error Prone Authors.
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

import com.google.common.collect.ImmutableList;
import com.google.errorprone.CompilationTestHelper;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

/// [AvoidCommonTypeNames]Test
@RunWith(JUnit4.class)
public class AvoidCommonTypeNamesTest {

  private final CompilationTestHelper testHelper =
      CompilationTestHelper.newInstance(AvoidCommonTypeNames.class, getClass());

  // TODO(b/67718586): javac 9 doesn't want to compile sources in java.lang
  private static final ImmutableList<String> JAVA8_JAVACOPTS =
      ImmutableList.of("-source", "8", "-target", "8");

  @Test
  public void positive() {
    testHelper
        .addSourceLines(
            "foo/String.java",
            """
            package foo;

            // BUG: Diagnostic contains: foo.String clashes with java.lang.String
            public class String {}
            """)
        .doTest();
  }

  @Test
  public void positiveTypeParameter() {
    testHelper
        .addSourceLines(
            "java/lang/Foo.java",
            """
            package java.lang;

            // BUG: Diagnostic contains: String clashes with java.lang.String
            public class Foo<String> {}
            """)
        .setArgs(JAVA8_JAVACOPTS)
        .doTest();
  }

  @Test
  public void negative() {
    testHelper
        .addSourceLines(
            "java/lang/String.java",
            """
            package java.lang;

            public class String {}
            """)
        .setArgs(JAVA8_JAVACOPTS)
        .doTest();
  }

  @Test
  public void negativeNonPublic() {
    testHelper
        .addSourceLines(
            "test/AssertionStatusDirectives.java",
            """
            package Test;

            public class AssertionStatusDirectives {}
            """)
        .addSourceLines(
            "test/AbstractStringBuilder.java",
            """
            package Test;

            public class AbstractStringBuilder {}
            """)
        .doTest();
  }

  @Test
  public void negativeNonPublicUnderRelease() {
    testHelper
        .addSourceLines(
            "test/AbstractStringBuilder.java",
            """
            package Test;

            public class AbstractStringBuilder {}
            """)
        .setArgs("--release", Integer.toString(Runtime.version().feature()))
        .doTest();
  }

  @Test
  public void negative_compiler() {
    testHelper
        .addSourceLines(
            "Compiler.java",
            """
            package p;

            public class Compiler {}
            """)
        .doTest();
  }

  @Test
  public void negative_module() {
    testHelper
        .addSourceLines(
            "Module.java",
            """
            package p;

            public class Module {}
            """)
        .doTest();
  }

  @Test
  public void negative_nestedJavaLangTypeUnderRelease() {
    testHelper
        .addSourceLines(
            "Info.java",
            """
            class Info {}
            """)
        .addSourceLines(
            "UnicodeScript.java",
            """
            class UnicodeScript {}
            """)
        .addSourceLines(
            "LoggerFinder.java",
            """
            class LoggerFinder {}
            """)
        .addSourceLines(
            "StackFrame.java",
            """
            class StackFrame {}
            """)
        .addSourceLines(
            "State.java",
            """
            class State {}
            """)
        .addSourceLines(
            "ProcessHandle$Info.java",
            """
            class ProcessHandle$Info {}
            """)
        .setArgs("--release", Integer.toString(Runtime.version().feature()))
        .doTest();
  }

  @Test
  public void negative_nestedJavaLangTypeUnderRelease8() {
    testHelper
        .addSourceLines(
            "UnicodeScript.java",
            """
            class UnicodeScript {}
            """)
        .setArgs("--release", "8")
        .doTest();
  }

  @Test
  public void positive_underRelease() {
    testHelper
        .addSourceLines(
            "foo/String.java",
            """
            package foo;

            // BUG: Diagnostic contains: foo.String clashes with java.lang.String
            public class String {}
            """)
        .setArgs("--release", Integer.toString(Runtime.version().feature()))
        .doTest();
  }
}

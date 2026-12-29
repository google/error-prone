---
title: CheckReturnValue
summary: The result of this call must be used
layout: bugpattern
tags: ''
severity: ERROR
---

<!--
*** AUTO-GENERATED, DO NOT MODIFY ***
To make changes, edit the @BugPattern annotation or the explanation in docs/bugpattern.
-->

_Alternate names: ResultOfMethodCallIgnored, ReturnValueIgnored_

## The problem
When code calls a non-`void` method, it should usually use the value that the
method returns.

Consider the following code, which ignores the return value of `concat`:

```java
string.concat("\n");
```

That code is a no-op because `concat` doesn't modify `string`; it returns a new
string for the caller to use, as in:

```java
string = string.concat("\n");
```

To avoid this bug, Error Prone requires callers to use the return value of
`concat` and some other well-known methods.

Additionally, Error Prone can be configured to require callers to use the return
value of any methods that you choose.

### How to tell Error Prone which methods to check

Most methods are like `concat`: Calls to those methods must use their return
values.

However, there are exceptions. For example, `set.add(element)` returns a
`boolean`: The return value is `false` if `element` was *already* contained in
`set`. Typically, callers don't need to know this, so they don't need to use the
return value.

For Error Prone's `CheckReturnValue` check to be useful, it needs to know which
methods are like `concat` and which are like `add`.

#### `@CheckReturnValue` and `@CanIgnoreReturnValue`

Error Prone's [`@CheckReturnValue`][epcrv] annotation (in
`com.google.errorprone.annotations`) marks methods and constructors whose return
values must be used. This error is triggered when one of these methods or
constructors is called (or used in a `void`-returning method reference or
lambda) without using its result.

Error Prone recognizes any annotation with the simple name `CheckReturnValue`,
regardless of package (such as custom annotations defined by libraries or
JSR-305's `javax.annotation.CheckReturnValue`[^jsr]), as well as Kotlin's
[`@MustUseReturnValues`][ktmurv].

[^jsr]: Of note, the JSR-305 project was [never fully approved][jsr305], so the
    JSR-305 version of the annotation is not actually official and causes
    issues with Java 9 and the [Module System][j9jsr305]. Prefer to use the
    Error Prone version.

`@CheckReturnValue` may be applied to a class or package[^package-info] to
indicate that all methods and constructors in that class or package must have
their return values used.

For convenience, Error Prone provides [`@CanIgnoreReturnValue`][epcirv] (in
`com.google.errorprone.annotations`) to exempt specific methods, constructors,
or classes from this behavior. As with `@CheckReturnValue`, Error Prone
recognizes any annotation with the simple name `CanIgnoreReturnValue` (as well
as Kotlin's [`@IgnorableReturnValue`][ktirv]). When applied to a method,
`@CanIgnoreReturnValue` is also inherited by overriding methods in subtypes.

[^package-info]: To annotate a package, create a
    `package-info.java` file in the package directory, add a package statement,
    and annotate the package statement.

If you really want to ignore the return value of a method annotated with
`@CheckReturnValue`, a cleaner alternative to `@SuppressWarnings` is to assign
the result to an unnamed variable (`_` on Java 22+) or a variable that starts
with `unused`:

```java
public void setNameFormat(String nameFormat) {
  var _ = format(nameFormat, 0); // fail fast if the format is bad or null
  this.nameFormat = nameFormat;
}
```

On Java 21 and earlier, use `var unused = ...` (or an explicit type such as
`String unused = ...`).


### Ignored contexts

`@CheckReturnValue` is ignored under the following conditions (which saves users
from having to use an unnamed/`unused` variable or `@SuppressWarnings`):

1.  Calls from `Mockito.verify()`, `InOrder.verify()`, or `Stubber.when()`;
    e.g., `Mockito.verify(t).foo()`, `inOrder.verify(t).foo()`, or
    `doReturn(val).when(t).foo()` (where `foo()` is annotated with
    `@CheckReturnValue`). Here, the method calls are just used to program or
    verify the mock object, not to be consumed directly.

2.  Code that does exception testing, where the intent is that the method call
    should throw an exception:

    *   The body (or last statement) of a lambda or anonymous class, or a method
        reference, implementing a throwing functional interface (such as JUnit's
        `assertThrows` or AssertJ's `assertThatThrownBy`):

        ```java
        assertThrows(IndexOutOfBoundsException.class, () -> list.get(-1));
        ```

        Specifically, implementations (including subtypes) of:

        *   JUnit 4: `org.junit.function.ThrowingRunnable`
        *   JUnit 5: `org.junit.jupiter.api.function.Executable`
        *   TestNG: `org.testng.Assert.ThrowingRunnable`
        *   AssertJ: `org.assertj.core.api.ThrowableAssert.ThrowingCallable`
        *   Truth:
            *   `com.google.common.truth.ExpectFailure.AssertionCallback`
            *   `com.google.common.truth.ExpectFailure.DelegatedAssertionCallback`
            *   `com.google.common.truth.ExpectFailure.StandardSubjectBuilderCallback`
            *   `com.google.common.truth.ExpectFailure.SimpleSubjectBuilderCallback`
        *   Bazel:
            `com.google.devtools.build.lib.testutil.MoreAsserts.ThrowingRunnable`
        *   Gerrit: `com.google.gerrit.testing.GerritJUnit.ThrowingRunnable`

    *   The `try/execute/fail/catch` pattern (recognizing `fail()` from JUnit
        3/4, JUnit 5, TestNG, and Truth)

        ```java
        try {
          list.get(-1);
          fail("Expected an IndexOutOfBoundsException to be thrown on a negative index");
        } catch (IndexOutOfBoundsException expected) {
        }
        ```

    *   JUnit 4's `ExpectedException` rule (when the call is the last statement
        in the block immediately after an `ExpectedException`
        call)

        ```java
        expectedException.expect(IndexOutOfBoundsException.class);
        list.get(-1); // If this throws IOOBE, the test passes.
        ```

    *   JUnit 4's `@Test(expected = ...)` (when the call is the sole statement
        in the test method)

        ```java
        @Test(expected = IndexOutOfBoundsException.class)
        public void getNegativeIndex() {
          list.get(-1);
        }
        ```

3.  Calls or method references whose return type is `java.lang.Void` (for
    example, calling `get()` on a `Future<Void>`).

[epcrv]: https://errorprone.info/api/latest/com/google/errorprone/annotations/CheckReturnValue.html
[epcirv]: https://errorprone.info/api/latest/com/google/errorprone/annotations/CanIgnoreReturnValue.html
[j9jsr305]: https://blog.codefx.org/java/jsr-305-java-9/
[jsr305]: https://jcp.org/en/jsr/detail?id=305
[ktirv]: https://kotlinlang.org/api/core/kotlin-stdlib/kotlin/-ignorable-return-value/
[ktmurv]: https://kotlinlang.org/api/core/kotlin-stdlib/kotlin/-must-use-return-values/


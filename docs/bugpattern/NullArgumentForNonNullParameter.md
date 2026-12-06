This check reports method and constructor calls that pass a definitely-null
argument to a parameter known to require a non-null value.

For example, `Optional.of` rejects null values, so the following call fails at
runtime:

```java
Optional<String> optional = Optional.of(null);
```

The check also covers null values that would be unboxed into a primitive
parameter:

```java
void increment(int value) {}

Optional<Integer> count = Optional.empty();
increment(count.orElse(null));
```

These can be corrected by supplying a non-null value or by making the missing
value explicit before the call:

```java
Optional<String> optional = Optional.of("value");

Optional<Integer> count = Optional.of(1);
increment(count.orElse(0));
```

The recognized non-null contracts include JDK and selected library APIs, such
as `Optional.of` and `ArgumentCaptor.forClass`, primitive parameters, and
supported nullness annotations. Explicit `@Nullable` parameters are respected.
Trust in other `@NonNull` annotations and `@NullMarked` scopes depends on the
`Nullness:Conservative` flag.

This is a targeted call-site check, not a complete nullness verifier. It only
reports nullness that it can establish for the argument and does not attempt
to prove that arbitrary fields, return values, or expressions are non-null.
Varargs calls and the implicit enclosing-instance parameter of some nested
constructors are not currently checked.

Discarding an exception after calling `printStackTrace` should usually be
avoided.

This check reports only when the catch block consists of a single expression
statement that calls the no-argument `printStackTrace` method. A catch block
that calls `printStackTrace` along with another statement is not reported.

```java
try {
  // ...
} catch (IOException e) {
  logger.log(INFO, "something has gone terribly wrong", e);
}
```

```java
try {
  // ...
} catch (IOException e) {
  throw new UncheckedIOException(e); // New in Java 8
}
```

```java
try {
  // ...
} catch (IOException e) {
  e.printStackTrace();
}
```

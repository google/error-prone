The default implementations of `write(byte[], int, int)` in `OutputStream` and
`FilterOutputStream` call `write(int)` once for each byte. This can make writes
slow when a concrete stream inherits either implementation.

Override `write(byte[], int, int)` to handle the entire range in bulk. A
`FilterOutputStream` wrapper that only delegates writes can pass the range to
the wrapped stream.

```java
@Override
public void write(byte[] bytes, int offset, int length) throws IOException {
  out.write(bytes, offset, length);
}
```

If `write(int)` transforms bytes or updates state, preserve that behavior in the
bulk override.

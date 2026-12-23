A type check in `equals(Object)` can accidentally refer to another class when an
implementation is copied. This can reject objects of the intended type or leave
a cast guarded by the wrong check.

For example, css4j's `HWBColorValue.equals` tested its parameter against
`HSLColorValue` before casting it to `HWBColorValue`. The two classes are
siblings, so the guard rejected other `HWBColorValue` instances.
[css4j fix](https://github.com/css4j/css4j/commit/cda9ad56ea0b001ab41f6942c029f8424c971b02)

This check is opt-in because some classes intentionally support equality across
types. You can enable it with `-Xep:EqualsUnrelatedType:WARN`.

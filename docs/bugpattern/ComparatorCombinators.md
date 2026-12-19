A comparator lambda that compares the same key of both arguments repeats that
key, which makes it easy to mix up the arguments or to compare two different
keys by accident. The factory methods on `Comparator` name each key once:

```java
people.sort((a, b) -> a.getName().compareTo(b.getName()));

people.sort(
    (a, b) -> {
      int result = a.getName().compareTo(b.getName());
      if (result == 0) {
        result = a.getAge() - b.getAge();
      }
      return result;
    });
```

```java
people.sort(Comparator.comparing(Person::getName));

people.sort(Comparator.comparing(Person::getName).thenComparingInt(Person::getAge));
```

Comparing `int` keys by subtraction gives the wrong order when the difference
overflows. `comparingInt` does not have that problem, so the suggested fix
changes the result for such keys.

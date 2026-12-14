/*
 * Copyright 2015 The Error Prone Authors.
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

package com.google.errorprone.bugpatterns.threadsafety;

import static com.google.common.base.Preconditions.checkNotNull;
import static com.google.common.collect.ImmutableList.toImmutableList;
import static com.google.errorprone.matchers.ProtobufMatchers.ENUM_LITE;
import static com.google.errorprone.matchers.ProtobufMatchers.MESSAGE_LITE;
import static com.google.errorprone.matchers.ProtobufMatchers.MUTABLE_MESSAGE_LITE;
import static com.google.errorprone.matchers.RegexMatchers.NON_CLOSEABLE_PATTERN_CLASSES;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.google.common.primitives.Primitives;
import com.google.errorprone.ClassName;
import com.google.errorprone.ErrorProneFlags;
import com.google.errorprone.VisitorState;
import com.google.errorprone.annotations.Immutable;
import com.google.errorprone.bugpatterns.ImmutableCollections;
import com.google.errorprone.suppliers.Supplier;
import com.google.errorprone.suppliers.Suppliers;
import com.sun.tools.javac.code.Type;
import java.util.List;
import java.util.stream.Stream;
import javax.inject.Inject;

/// A collection of types with known mutability.
@Immutable
public final class WellKnownMutability implements ThreadSafetyKnownTypes {

  /// Types that are known to be immutable.
  private final ImmutableMap<String, AnnotationInfo> knownImmutableClasses;

  /// Types that are known to be mutable.
  private final ImmutableSet<String> knownMutableClasses;

  @Inject
  WellKnownMutability(ErrorProneFlags flags) {
    ImmutableList<String> immutable = flags.getListOrEmpty("Immutable:KnownImmutable");
    ImmutableList<String> mutable =
        // Please use "KnownMutable", as it's a bit clearer what we mean. "KnownUnsafe" is kept
        // for a while for backwards compatibility.
        Stream.of("Immutable:KnownMutable", "Immutable:KnownUnsafe")
            .flatMap(f -> flags.getListOrEmpty(f).stream())
            .collect(toImmutableList());
    this.knownImmutableClasses = buildImmutableClasses(immutable);
    this.knownMutableClasses = buildMutableClasses(mutable);
  }

  public static WellKnownMutability fromFlags(ErrorProneFlags flags) {
    return new WellKnownMutability(flags);
  }

  public ImmutableMap<String, AnnotationInfo> getKnownImmutableClasses() {
    return knownImmutableClasses;
  }

  /// @deprecated [#getKnownImmutableClasses()] is clearer if you're dealing with this specific
  ///   class.
  @Override
  @Deprecated
  public ImmutableMap<String, AnnotationInfo> getKnownSafeClasses() {
    return getKnownImmutableClasses();
  }

  public ImmutableSet<String> getKnownMutableClasses() {
    return knownMutableClasses;
  }

  /// @deprecated [#getKnownMutableClasses()] is clearer if you're dealing with this specific class.
  @Override
  @Deprecated
  public ImmutableSet<String> getKnownUnsafeClasses() {
    return getKnownMutableClasses();
  }

  // TODO(b/35724557): share this list with other code analyzing types for immutability
  // TODO(cushon): generate this at build-time to get type-safety without added compile-time deps
  @SuppressWarnings("UnnecessarilyFullyQualified") // intentional
  private static ImmutableMap<String, AnnotationInfo> buildImmutableClasses(
      List<String> extraKnownImmutables) {
    return new MapBuilder()
        .addStrings(extraKnownImmutables)
        .addStrings(
            NON_CLOSEABLE_PATTERN_CLASSES.stream()
                .map(ClassName::toString)
                .collect(toImmutableList()))
        .addClasses(Primitives.allPrimitiveTypes())
        .addClasses(Primitives.allWrapperTypes())
        .add("com.github.zafarkhaja.semver.Version")
        .add("com.google.protobuf.ByteString")
        .add("com.google.protobuf.Descriptors$Descriptor")
        .add("com.google.protobuf.Descriptors$EnumDescriptor")
        .add("com.google.protobuf.Descriptors$EnumValueDescriptor")
        .add("com.google.protobuf.Descriptors$FieldDescriptor")
        .add("com.google.protobuf.Descriptors$FileDescriptor")
        .add("com.google.protobuf.Descriptors$OneofDescriptor")
        .add("com.google.protobuf.Descriptors$ServiceDescriptor")
        .add("com.google.protobuf.Extension")
        .add("com.google.protobuf.ExtensionRegistry$ExtensionInfo")
        // NOTE: GeneratedMessage is included here for external tests that use this class for
        // checking whether classes are immutable. Within error prone, protos are verified
        // using isProto2MessageClass from this class.
        .add("com.google.protobuf.GeneratedMessage")
        .add("com.google.protobuf.Parser")
        .add("com.google.gson.reflect.TypeToken")
        .add("com.google.inject.TypeLiteral")
        .add("com.google.inject.Key")
        .add(com.google.common.base.CharMatcher.class)
        .add(com.google.common.base.Converter.class)
        .add(com.google.common.base.Joiner.class)
        .add(com.google.common.base.Optional.class, "T")
        .add(com.google.common.base.Splitter.class)
        .add(com.google.common.collect.ContiguousSet.class, "C")
        .add(com.google.common.collect.ImmutableBiMap.class, "K", "V")
        .add(com.google.common.collect.ImmutableCollection.class, "E")
        .add(com.google.common.collect.ImmutableList.class, "E")
        .add(com.google.common.collect.ImmutableListMultimap.class, "K", "V")
        .add(com.google.common.collect.ImmutableMap.class, "K", "V")
        .add(com.google.common.collect.ImmutableMultimap.class, "K", "V")
        .add(com.google.common.collect.ImmutableMultiset.class, "E")
        .add(com.google.common.collect.ImmutableRangeMap.class, "K", "V")
        .add(com.google.common.collect.ImmutableRangeSet.class, "C")
        .add(com.google.common.collect.ImmutableSet.class, "E")
        .add(com.google.common.collect.ImmutableSetMultimap.class, "K", "V")
        .add(com.google.common.collect.ImmutableSortedMap.class, "K", "V")
        .add(com.google.common.collect.ImmutableSortedMultiset.class, "E")
        .add(com.google.common.collect.ImmutableSortedSet.class, "E")
        .add(com.google.common.collect.ImmutableTable.class, "R", "C", "V")
        .add(com.google.common.collect.Range.class, "C")
        .add(com.google.common.graph.ImmutableGraph.class, "N")
        .add(com.google.common.graph.ImmutableNetwork.class, "N", "E")
        .add(com.google.common.graph.ImmutableValueGraph.class, "N", "V")
        .add("com.google.common.hash.AbstractHashFunction") // package-private
        .add(com.google.common.hash.HashCode.class)
        .add(com.google.common.io.BaseEncoding.class)
        .add(com.google.common.net.MediaType.class)
        .add(com.google.common.primitives.UnsignedInteger.class)
        .add(com.google.common.primitives.UnsignedLong.class)
        .add("com.google.common.reflect.TypeToken")
        .add("com.ibm.icu.number.LocalizedNumberFormatter")
        .add("com.ibm.icu.number.LocalizedNumberRangeFormatter")
        .add("com.ibm.icu.number.UnlocalizedNumberFormatter")
        .add("com.ibm.icu.number.UnlocalizedNumberRangeFormatter")
        .add("com.ibm.icu.util.Currency")
        .add("com.ibm.icu.util.ULocale")
        .add(java.lang.Class.class)
        .add(java.lang.Enum.class)
        .add(java.lang.String.class)
        .add(java.lang.annotation.Annotation.class)
        .add(java.math.BigDecimal.class)
        .add(java.math.BigInteger.class)
        .add(java.net.Inet4Address.class)
        .add(java.net.Inet6Address.class)
        .add(java.net.InetAddress.class)
        .add(java.net.URI.class)
        .add("java.net.http.HttpClient")
        .add(java.nio.ByteOrder.class)
        .add(java.nio.charset.Charset.class)
        .add(java.nio.file.Path.class)
        .add(java.nio.file.WatchEvent.class)
        .add(java.nio.file.attribute.AclEntry.class)
        .add(java.nio.file.attribute.FileTime.class)
        .add(java.util.UUID.class)
        .add(java.util.Locale.class)
        .add("android.net.Uri")
        .add("android.util.Size")
        .add("java.awt.Color")
        .add("java.lang.invoke.MethodHandle")
        .add("java.util.AbstractMap$SimpleImmutableEntry", "K", "V")
        .add("java.util.Optional", "T")
        .add("java.util.OptionalDouble")
        .add("java.util.OptionalInt")
        .add("java.util.OptionalLong")
        .add("java.time.Clock")
        .add("java.time.Duration")
        .add("java.time.Instant")
        .add("java.time.LocalDate")
        .add("java.time.LocalDateTime")
        .add("java.time.LocalTime")
        .add("java.time.MonthDay")
        .add("java.time.OffsetDateTime")
        .add("java.time.OffsetTime")
        .add("java.time.Period")
        .add("java.time.Year")
        .add("java.time.YearMonth")
        .add("java.time.ZoneId")
        .add("java.time.ZoneOffset")
        .add("java.time.ZonedDateTime")
        .add("java.time.chrono.AbstractChronology")
        .add("java.time.chrono.ChronoLocalDate")
        .add("java.time.chrono.ChronoLocalDateTime", "D")
        .add("java.time.chrono.ChronoPeriod")
        .add("java.time.chrono.ChronoZonedDateTime", "D")
        .add("java.time.chrono.Chronology")
        .add("java.time.chrono.Era")
        .add("java.time.chrono.HijrahChronology")
        .add("java.time.chrono.HijrahDate")
        .add("java.time.chrono.IsoChronology")
        .add("java.time.chrono.JapaneseChronology")
        .add("java.time.chrono.JapaneseDate")
        .add("java.time.chrono.JapaneseEra")
        .add("java.time.chrono.MinguoChronology")
        .add("java.time.chrono.MinguoDate")
        .add("java.time.chrono.ThaiBuddhistChronology")
        .add("java.time.chrono.ThaiBuddhistDate")
        .add("java.time.format.DateTimeFormatter")
        .add("java.time.format.DecimalStyle")
        .add("java.time.temporal.TemporalField")
        .add("java.time.temporal.TemporalUnit")
        .add("java.time.temporal.ValueRange")
        .add("java.time.temporal.WeekFields")
        .add("java.time.zone.ZoneOffsetTransition")
        .add("java.time.zone.ZoneOffsetTransitionRule")
        .add("java.time.zone.ZoneRules")
        .add("java.time.zone.ZoneRulesProvider")
        .add("kotlin.Lazy", "T")
        .add("kotlin.Pair", "A", "B")
        .add("kotlin.Result", "T")
        .add("kotlin.Triple", "A", "B", "C")
        .add("kotlin.UByte")
        .add("kotlin.UInt")
        .add("kotlin.ULong")
        .add("kotlin.UShort")
        .add("kotlin.Unit")
        .add("kotlin.coroutines.CoroutineContext$Key")
        .add("kotlin.coroutines.EmptyCoroutineContext")
        .add("kotlin.enums.EnumEntries", "E")
        .add("kotlin.ranges.CharProgression")
        .add("kotlin.ranges.CharRange")
        .add("kotlin.ranges.ClosedFloatingPointRange", "T")
        .add("kotlin.ranges.ClosedRange", "T")
        .add("kotlin.ranges.IntProgression")
        .add("kotlin.ranges.IntRange")
        .add("kotlin.ranges.LongProgression")
        .add("kotlin.ranges.LongRange")
        .add("kotlin.ranges.OpenEndRange", "T")
        .add("kotlin.ranges.UIntProgression")
        .add("kotlin.ranges.UIntRange")
        .add("kotlin.ranges.ULongProgression")
        .add("kotlin.ranges.ULongRange")
        .add("kotlin.reflect.KCallable")
        .add("kotlin.reflect.KClass")
        .add("kotlin.reflect.KFunction")
        .add("kotlin.reflect.KParameter")
        .add("kotlin.reflect.KProperty")
        .add("kotlin.reflect.KType")
        .add("kotlin.reflect.KTypeParameter")
        .add("kotlin.reflect.KTypeProjection")
        .add("kotlin.text.HexFormat")
        .add("kotlin.text.HexFormat$BytesHexFormat")
        .add("kotlin.text.HexFormat$NumberHexFormat")
        .add("kotlin.text.MatchGroup")
        .add("kotlin.text.Regex")
        .add("kotlin.time.ComparableTimeMark")
        .add("kotlin.time.Duration")
        .add("kotlin.time.Instant")
        .add("kotlin.time.TimeMark")
        .add("kotlin.uuid.Uuid")
        .add("kotlinx.coroutines.CoroutineName")
        .add("kotlinx.coroutines.NonCancellable")
        .add("org.threeten.bp.Duration")
        .add("org.threeten.bp.Instant")
        .add("org.threeten.bp.LocalDate")
        .add("org.threeten.bp.LocalDateTime")
        .add("org.threeten.bp.LocalTime")
        .add("org.threeten.bp.MonthDay")
        .add("org.threeten.bp.OffsetDateTime")
        .add("org.threeten.bp.OffsetTime")
        .add("org.threeten.bp.Period")
        .add("org.threeten.bp.Year")
        .add("org.threeten.bp.YearMonth")
        .add("org.threeten.bp.ZoneId")
        .add("org.threeten.bp.ZoneOffset")
        .add("org.threeten.bp.ZonedDateTime")
        .add("org.threeten.bp.chrono.AbstractChronology")
        .add("org.threeten.bp.chrono.ChronoLocalDate")
        .add("org.threeten.bp.chrono.ChronoLocalDateTime", "D")
        .add("org.threeten.bp.chrono.ChronoPeriod")
        .add("org.threeten.bp.chrono.ChronoZonedDateTime", "D")
        .add("org.threeten.bp.chrono.Chronology")
        .add("org.threeten.bp.chrono.Era")
        .add("org.threeten.bp.chrono.HijrahChronology")
        .add("org.threeten.bp.chrono.HijrahDate")
        .add("org.threeten.bp.chrono.IsoChronology")
        .add("org.threeten.bp.chrono.JapaneseChronology")
        .add("org.threeten.bp.chrono.JapaneseDate")
        .add("org.threeten.bp.chrono.JapaneseEra")
        .add("org.threeten.bp.chrono.MinguoChronology")
        .add("org.threeten.bp.chrono.MinguoDate")
        .add("org.threeten.bp.chrono.ThaiBuddhistChronology")
        .add("org.threeten.bp.chrono.ThaiBuddhistDate")
        .add("org.threeten.bp.format.DateTimeFormatter")
        .add("org.threeten.bp.format.DecimalStyle")
        .add("org.threeten.bp.temporal.TemporalField")
        .add("org.threeten.bp.temporal.TemporalUnit")
        .add("org.threeten.bp.temporal.ValueRange")
        .add("org.threeten.bp.temporal.WeekFields")
        .add("org.threeten.bp.zone.ZoneOffsetTransition")
        .add("org.threeten.bp.zone.ZoneOffsetTransitionRule")
        .add("org.threeten.bp.zone.ZoneRules")
        .add("org.threeten.bp.zone.ZoneRulesProvider")
        .add("org.threeten.extra.DayOfMonth")
        .add("org.threeten.extra.DayOfYear")
        .add("org.threeten.extra.Days")
        .add("org.threeten.extra.Hours")
        .add("org.threeten.extra.Interval")
        .add("org.threeten.extra.LocalDateRange")
        .add("org.threeten.extra.Minutes")
        .add("org.threeten.extra.Months")
        .add("org.threeten.extra.PeriodDuration")
        .add("org.threeten.extra.Seconds")
        .add("org.threeten.extra.Weeks")
        .add("org.threeten.extra.YearQuarter")
        .add("org.threeten.extra.YearWeek")
        .add("org.threeten.extra.Years")
        .add("org.joda.time.DateTime")
        .add("org.joda.time.DateTimeZone")
        .add("org.joda.time.Days")
        .add("org.joda.time.Duration")
        .add("org.joda.time.Instant")
        .add("org.joda.time.Interval")
        .add("org.joda.time.LocalDate")
        .add("org.joda.time.LocalDateTime")
        .add("org.joda.time.Period")
        .add("org.joda.time.format.DateTimeFormatter")
        .add("org.openqa.selenium.Dimension")
        .add("org.openqa.selenium.DeviceRotation")
        .add("org.openqa.selenium.ImmutableCapabilities")
        .build();
  }

  private static ImmutableSet<String> buildMutableClasses(List<String> knownMutables) {
    return ImmutableSet.<String>builder()
        .addAll(knownMutables)
        .addAll(ImmutableCollections.MUTABLE_TO_IMMUTABLE_CLASS_NAME_MAP.keySet())
        .add("com.google.common.util.concurrent.AtomicDouble")
        .add("com.google.common.util.concurrent.AtomicLongMap")
        .add("com.google.protobuf.util.FieldMaskUtil.MergeOptions")
        .add(java.util.BitSet.class.getName())
        .add(java.util.Calendar.class.getName())
        .add(java.lang.Iterable.class.getName())
        .add(java.lang.Object.class.getName())
        .add("java.text.DateFormat")
        .add(java.util.ArrayList.class.getName())
        .add(java.util.Collection.class.getName())
        .add(java.util.EnumMap.class.getName())
        .add(java.util.EnumSet.class.getName())
        .add(java.util.List.class.getName())
        .add(java.util.logging.Logger.class.getName())
        .add(java.util.Map.class.getName())
        .add(java.util.HashMap.class.getName())
        .add(java.util.HashSet.class.getName())
        .add(java.util.NavigableMap.class.getName())
        .add(java.util.NavigableSet.class.getName())
        .add(java.util.Random.class.getName())
        .add(java.util.TreeMap.class.getName())
        .add(java.util.TreeSet.class.getName())
        .add(java.util.Vector.class.getName())
        .add(java.util.Set.class.getName())
        .add(java.util.concurrent.atomic.AtomicBoolean.class.getName())
        .add(java.util.concurrent.atomic.AtomicInteger.class.getName())
        .add(java.util.concurrent.atomic.AtomicIntegerArray.class.getName())
        .add(java.util.concurrent.atomic.AtomicLong.class.getName())
        .add(java.util.concurrent.atomic.AtomicLongArray.class.getName())
        .add(java.util.concurrent.atomic.AtomicMarkableReference.class.getName())
        .add(java.util.concurrent.atomic.AtomicReference.class.getName())
        .add(java.util.concurrent.atomic.DoubleAccumulator.class.getName())
        .add(java.util.concurrent.atomic.DoubleAdder.class.getName())
        .add(java.util.concurrent.atomic.LongAccumulator.class.getName())
        .add(java.util.concurrent.atomic.LongAdder.class.getName())
        .build();
  }

  private static final ClassName PROTOCOL_MESSAGE_TYPE =
      ClassName.of("com.google.io.protocol.ProtocolMessage");

  private static boolean isAssignableTo(Type type, ClassName className, VisitorState state) {
    return isAssignableTo(type, className.type(state), state);
  }

  private static boolean isAssignableTo(Type type, Supplier<Type> supplier, VisitorState state) {
    return isAssignableTo(type, supplier.get(state), state);
  }

  private static boolean isAssignableTo(Type type, Type to, VisitorState state) {
    if (to == null) {
      // the type couldn't be loaded
      return false;
    }
    to = state.getTypes().erasure(to);
    return state.getTypes().isAssignable(type, to);
  }

  /// Compile-time equivalent of `com.google.io.protocol.ProtocolSupport#isProto2MessageClass`.
  public static boolean isProto2MessageClass(VisitorState state, Type type) {
    checkNotNull(type);
    return isAssignableTo(type, MESSAGE_LITE, state)
        && !isAssignableTo(type, PROTOCOL_MESSAGE_TYPE, state);
  }

  /// Compile-time equivalent of
  /// `com.google.io.protocol.ProtocolSupport#isProto2MutableMessageClass`.
  public static boolean isProto2MutableMessageClass(VisitorState state, Type type) {
    checkNotNull(type);
    return isAssignableTo(type, MUTABLE_MESSAGE_LITE, state)
        && !isAssignableTo(type, PROTOCOL_MESSAGE_TYPE, state);
  }

  public static boolean isProtoEnum(VisitorState state, Type type) {
    checkNotNull(type);
    return isAssignableTo(type, ENUM_LITE, state);
  }

  /// Returns true if the type is an annotation.
  public static boolean isAnnotation(VisitorState state, Type type) {
    return isAssignableTo(type, Suppliers.ANNOTATION_TYPE, state);
  }
}

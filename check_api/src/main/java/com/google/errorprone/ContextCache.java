/*
 * Copyright 2026 The Error Prone Authors.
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

package com.google.errorprone;

import com.google.common.collect.MapMaker;
import com.sun.tools.javac.util.Context;
import java.lang.ref.WeakReference;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicLong;
import org.jspecify.annotations.Nullable;

/// A per-compilation cache owned by a javac [Context], so cached values (such as javac `Type`s,
/// `Symbol`s, and `Name`s) stay alive for the duration of their compilation and are released as
/// soon as the compilation's [Context] is collected.
final class ContextCache {

  private static final Context.Key<ContextCache> contextKey = new Context.Key<>();
  private static final AtomicLong nextId = new AtomicLong();

  static ContextCache instance(Context context) {
    ContextCache cache = context.get(contextKey);
    if (cache == null) {
      cache = new ContextCache();
      context.put(contextKey, cache);
    }
    return cache;
  }

  /// Monotonically increasing identifier for this compilation's cache, avoiding any reference to
  /// the [Context] or [ContextCache] from [Slot]'s inline cache.
  final long id = nextId.incrementAndGet();

  // Weak identity keys so dynamically created Slots (not stored in static fields) do not accumulate
  // for the rest of the compilation. Single-segment concurrency level because each javac Context is
  // normally accessed by a single thread.
  private final ConcurrentMap<Slot<?>, Object> entries =
      new MapMaker().weakKeys().concurrencyLevel(1).makeMap();

  private ContextCache() {}

  /// A handle for a single cached value stored in each compilation's [ContextCache].
  ///
  /// Safe to hold in a `static final` field: the strong reference to each compilation's value is
  /// owned by that compilation's [ContextCache], while this slot retains only a [WeakReference]
  /// inline cache for the most recently written compilation.
  static final class Slot<T> {

    private static final class InlineCache<T> extends WeakReference<T> {
      final long cacheId;

      InlineCache(long cacheId, T value) {
        super(value);
        this.cacheId = cacheId;
      }
    }

    private volatile @Nullable InlineCache<T> inlineCache;

    /// Returns the value cached for `state`'s compilation, or `null` if absent.
    @Nullable T get(VisitorState state) {
      InlineCache<T> cached = inlineCache;
      if (cached != null && cached.cacheId == state.contextCacheId()) {
        T value = cached.get();
        if (value != null) {
          return value;
        }
      }
      return getFromContext(state);
    }

    @SuppressWarnings("unchecked") // Each Slot only stores values of type T under itself.
    private @Nullable T getFromContext(VisitorState state) {
      return (T) state.contextCache().entries.get(this);
    }

    /// Stores `value` for `state`'s compilation.
    void put(VisitorState state, T value) {
      ContextCache cache = state.contextCache();
      // Store strongly in ContextCache before publishing the weak inline cache so the value is
      // strongly reachable for the lifetime of the compilation.
      cache.entries.put(this, value);
      inlineCache = new InlineCache<>(cache.id, value);
    }
  }
}

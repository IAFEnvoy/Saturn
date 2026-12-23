package com.iafenvoy.saturn.data.naming;

import com.iafenvoy.saturn.data.naming.Naming.*;

import java.text.Normalizer;
import java.util.*;
import java.util.function.ToLongFunction;

/** Caller-owned, single-writer index. Each successful allocation owns one reservation. */
public final class NameAllocator {
    private record Display(String language, String text) {}
    private final NameTranslations translations;
    private final CollisionPolicy policy;
    private final ExhaustionPolicy exhaustion;
    private final int retries;
    private final Map<Name, Integer> owners = new HashMap<>();
    private final Map<Object, Integer> counts = new HashMap<>();
    private final Map<Object, Long> next = new HashMap<>();

    public static NameAllocator terms() {
        return new NameAllocator(NameTranslations.EMPTY_VOCABULARY, CollisionPolicy.TERMS, ExhaustionPolicy.QUALIFY, 8);
    }

    public NameAllocator(NameTranslations translations, CollisionPolicy policy, ExhaustionPolicy exhaustion, int retries) {
        this.translations = Objects.requireNonNull(translations);
        this.policy = Objects.requireNonNull(policy);
        this.exhaustion = Objects.requireNonNull(exhaustion);
        if (retries < 0 || retries > 1024) throw new IllegalArgumentException("retries outside 0..1024");
        this.retries = retries;
    }
    private List<?> keys(Name name) {
        return switch (policy) {
            case NONE -> List.of();
            case TERMS -> List.of(name.pattern().identity(name));
            case LOCALIZED -> {
                LocalizedName rendered = translations.render(name);
                var keys = new ArrayList<Display>();
                for (String lang : translations.languages().keySet())
                    keys.add(new Display(lang, Normalizer.normalize(rendered.localized(lang).strip(), Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)));
                yield keys;
            }
        };
    }
    public boolean occupied(Name name) {
        if (policy == CollisionPolicy.NONE) return false;
        if (owners.containsKey(name)) return true;
        for (Object key : keys(name)) if (counts.containsKey(key)) return true;
        return false;
    }
    public void reserve(Name name) {
        var keys = keys(name);
        owners.merge(name, 1, Math::addExact);
        for (Object key : keys) counts.merge(key, 1, Math::addExact);
    }
    public boolean release(Name name) {
        if (!owners.containsKey(name)) return false;
        owners.compute(name, (ignored, n) -> n == 1 ? null : n - 1);
        for (Object key : keys(name)) counts.compute(key, (ignored, n) -> n == 1 ? null : n - 1);
        // Other templates can collide in just one language. Invalidate all affected search hints conservatively.
        if (!owners.containsKey(name)) {
            if (policy == CollisionPolicy.LOCALIZED) next.clear();
            else if (policy == CollisionPolicy.TERMS && !name.qualifier().isEmpty()) {
                try {
                    long number = Long.parseLong(name.qualifier());
                    if (number >= 2) next.computeIfPresent(family(name), (ignored, hint) -> Math.min(number, hint));
                } catch (NumberFormatException ignored) {
                    // Non-decimal custom qualifiers cannot occupy a generated decimal suffix.
                }
            }
        }
        return true;
    }
    public Name allocate(CompiledNamePool pool, long seed) {
        Name base = pool.draw(seed);
        Name chosen = base;
        for (int i = 0; ; i++) {
            if (!occupied(chosen)) break;
            if (i == retries) {
                chosen = switch (exhaustion) {
                    case FAIL -> throw new IllegalStateException("No free name within retry budget: " + base.template());
                    case ALLOW_DUPLICATE -> base;
                    case QUALIFY -> qualify(base);
                };
                break;
            }
            chosen = pool.draw(Naming.key(seed, Naming.RETRY_SALT + i));
        }
        reserve(chosen);
        return chosen;
    }
    private Object family(Name name) {
        if (policy == CollisionPolicy.LOCALIZED) return name;
        return name.pattern().identity(name.qualifier().isEmpty() ? name : name.qualify(""));
    }
    private Name qualify(Name base) {
        Object family = family(base);
        // Each occupied key blocks at most one decimal suffix per language.
        for (long n = next.getOrDefault(family, 2L), end = counts.size() + 2L; n <= end; n++) {
            Name candidate = base.qualify(Long.toString(n));
            if (!occupied(candidate)) {
                next.put(family, n + 1);
                return candidate;
            }
        }
        throw new IllegalStateException("Non-distinguishing qualifier format: " + base.template());
    }
    /** Commit in natural key order, independent of producer completion order. */
    public <K extends Comparable<? super K>> Map<K, Name> assign(CompiledNamePool pool, ToLongFunction<K> keys, Collection<K> ids) {
        Map<K, Name> result = new TreeMap<>();
        for (K id : new TreeSet<>(ids)) result.put(id, allocate(pool, keys.applyAsLong(id)));
        return Collections.unmodifiableMap(result);
    }
}

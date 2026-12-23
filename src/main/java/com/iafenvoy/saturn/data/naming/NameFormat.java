package com.iafenvoy.saturn.data.naming;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;

import java.util.*;
import java.util.function.Function;
import java.util.regex.Pattern;

/** A parsed, immutable format. The same binding may appear more than once. */
public final class NameFormat {
    static final Pattern SLOT = Pattern.compile("[a-z][a-z0-9_]{0,31}");
    private static final Pattern TOKEN = Pattern.compile("[{]([a-z][a-z0-9_]{0,31}(?:#[1-9][0-9]?)?)[}]");
    public static final Codec<NameFormat> CODEC = Codec.string(1, 256).comapFlatMap(text -> {
        try { return DataResult.success(new NameFormat(text)); }
        catch (IllegalArgumentException e) { return DataResult.error(e::getMessage); }
    }, NameFormat::toString);

    private final String source;
    private final List<String> literals, refs, bindings;

    public NameFormat(String source) {
        if (source.isBlank() || source.length() > 256 || source.chars().anyMatch(c -> Character.isISOControl(c) || c == '§'))
            throw new IllegalArgumentException("Invalid format text: " + source);
        this.source = source;
        List<String> parts = new ArrayList<>(), names = new ArrayList<>();
        var matcher = TOKEN.matcher(source);
        int start = 0;
        while (matcher.find()) {
            parts.add(source.substring(start, matcher.start()));
            names.add(matcher.group(1));
            start = matcher.end();
        }
        parts.add(source.substring(start));
        if (names.size() > 32 || parts.stream().anyMatch(v -> v.contains("{") || v.contains("}")))
            throw new IllegalArgumentException("Invalid placeholder or too many references: " + source);
        literals = List.copyOf(parts);
        refs = List.copyOf(names);
        bindings = refs.stream().distinct().toList();
    }

    public List<String> bindings() { return bindings; }
    static String slot(String ref) { int i = ref.indexOf('#'); return i < 0 ? ref : ref.substring(0, i); }
    String apply(Function<String, String> resolver) {
        StringBuilder text = new StringBuilder(literals.getFirst());
        for (int i = 0; i < refs.size(); i++) text.append(resolver.apply(refs.get(i))).append(literals.get(i + 1));
        return text.toString();
    }
    List<Object> identity(Naming.Name name) {
        List<Object> parts = new ArrayList<>();
        for (int i = 0; i < refs.size(); i++) {
            parts.add(literals.get(i));
            parts.add(name.terms().get(refs.get(i)));
        }
        parts.add(literals.getLast());
        parts.add(name.qualifier());
        return List.copyOf(parts);
    }
    @Override public String toString() { return source; }
    @Override public boolean equals(Object other) { return other instanceof NameFormat f && source.equals(f.source); }
    @Override public int hashCode() { return source.hashCode(); }
}

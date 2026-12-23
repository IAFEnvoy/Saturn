package com.iafenvoy.saturn.data.naming;

import net.minecraft.resources.ResourceLocation;

import java.util.*;
import java.util.function.ToIntFunction;

/** No registry handles, mutable random streams or language state. */
public final class CompiledNamePool {
    private static final class Table<T> {
        private final List<T> entries;
        private final long[] sums;
        Table(List<T> entries, ToIntFunction<T> weight, String path) {
            if (entries.isEmpty()) throw new IllegalArgumentException(path + " is empty");
            this.entries = List.copyOf(entries);
            sums = new long[entries.size()];
            long sum = 0;
            for (int i = 0; i < entries.size(); i++) {
                int w = weight.applyAsInt(entries.get(i));
                if (w < 1 || w > 1_000_000) throw new IllegalArgumentException(path + "[" + i + "].weight=" + w);
                sums[i] = sum += w;
            }
        }
        T pick(long key) {
            long n = Long.remainderUnsigned(key, sums[sums.length - 1]) + 1;
            int i = Arrays.binarySearch(sums, n);
            return entries.get(i < 0 ? ~i : i);
        }
    }
    private record Binding(String ref, long salt, Table<NamePool.Term> table) {}
    private record Plan(NamePool.Template template, List<Binding> bindings) {}
    private final Table<Plan> plans;
    private final Map<String, Table<NamePool.Term>> slots;

    CompiledNamePool(NamePool raw) {
        if (raw.slots().size() > 64 || raw.patterns().size() > 256) throw new IllegalArgumentException("Too many slots or patterns");
        Map<String, Table<NamePool.Term>> tables = new TreeMap<>();
        raw.slots().forEach((slot, terms) -> {
            if (!NameFormat.SLOT.matcher(slot).matches() || terms.size() > 65536) throw new IllegalArgumentException("Invalid slots." + slot);
            var unique = new LinkedHashMap<ResourceLocation, NamePool.Term>();
            for (var t : terms) {
                var prior = unique.putIfAbsent(t.term(), t);
                if (prior != null && !prior.equals(t)) throw new IllegalArgumentException("Conflicting weights: slots." + slot + "/" + t.term());
            }
            tables.put(slot, new Table<>(List.copyOf(unique.values()), NamePool.Term::weight, "slots." + slot));
        });
        slots = Map.copyOf(tables);
        Map<ResourceLocation, Plan> compiled = new LinkedHashMap<>();
        for (var template : raw.patterns()) {
            if (template.pattern().bindings().contains("qualifier") || template.pattern().apply(ignored -> "x").length() > LocalizedName.MAX_LENGTH)
                throw new IllegalArgumentException("patterns." + template.id() + ": reserved qualifier or oversized pattern");
            var bindings = new ArrayList<Binding>();
            for (String ref : template.pattern().bindings()) {
                var table = slots.get(NameFormat.slot(ref));
                if (table == null) throw new IllegalArgumentException("patterns." + template.id() + " missing slot " + ref);
                bindings.add(new Binding(ref, Naming.key(0, ref), table));
            }
            var prior = compiled.putIfAbsent(template.id(), new Plan(template, List.copyOf(bindings)));
            if (prior != null && !prior.template.equals(template)) throw new IllegalArgumentException("Conflicting patterns." + template.id());
        }
        plans = new Table<>(List.copyOf(compiled.values()), plan -> plan.template.weight(), "patterns");
    }
    public List<NamePool.Term> terms(String slot) { return slots.get(slot).entries; }
    public List<NamePool.Template> patterns() { return plans.entries.stream().map(Plan::template).toList(); }
    public Naming.Name draw(long seed) {
        Plan plan = plans.pick(Naming.key(seed, 0x7123c5a42b38d415L));
        Map<String, ResourceLocation> terms = new HashMap<>();
        for (Binding b : plan.bindings) terms.put(b.ref, b.table.pick(Naming.key(seed, b.salt)).term());
        return new Naming.Name(plan.template.id(), plan.template.pattern(), terms, "");
    }
}

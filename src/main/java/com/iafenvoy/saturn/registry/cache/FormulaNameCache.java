package com.iafenvoy.saturn.registry.cache;

import com.iafenvoy.saturn.util.HolderHelper;
import com.iafenvoy.saturn.util.formula.FormulaVariables;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.*;

public class FormulaNameCache<T> extends RegistryCache<Map<String, Holder<T>>> {
    private final ResourceKey<Registry<T>> registry;
    private final String kind;
    private volatile Map<String, Holder<T>> data = Map.of();

    public FormulaNameCache(ResourceKey<Registry<T>> registry, String kind) {
        this.registry = registry;
        this.kind = kind;
    }

    @Override
    protected boolean replacesSnapshot() {
        return true;
    }

    @Override
    protected void build(RegistryAccess access) {
        Map<String, Holder<T>> next = new LinkedHashMap<>();
        Map<String, List<ResourceLocation>> aliases = new LinkedHashMap<>();
        access.lookupOrThrow(this.registry).listElements().forEach(holder -> {
            ResourceLocation id = HolderHelper.id(holder);
            next.put(this.exactName(id), holder);
            String alias = flatten(id);
            aliases.computeIfAbsent(alias, ignored -> new ArrayList<>()).add(id);
            next.putIfAbsent(alias, holder);
        });
        aliases.forEach((alias, ids) -> {
            if (ids.size() == 1) return;
            next.remove(alias);
            FormulaVariables.LOGGER.log("Ambiguous formula " + this.kind + " name '" + alias + "' for " + ids
                    + "; use exact names " + ids.stream().map(id -> "caster_" + this.exactName(id)).toList());
        });
        this.data = Collections.unmodifiableMap(next);
    }

    @Override
    protected void clear() {
        this.data = Map.of();
    }

    @Override
    public Map<String, Holder<T>> get() {
        return this.data;
    }

    @Nullable
    public Holder<T> get(String key) {
        return this.data.get(key);
    }

    /**
     * A unique formula suffix for this registry kind and ResourceLocation. The uppercase prefix is outside the legacy
     * alias alphabet.
     */
    public String exactName(ResourceLocation id) {
        return "ID_" + this.kind + "_" + HexFormat.of().formatHex(id.toString().getBytes(StandardCharsets.UTF_8));
    }

    // The flat id shape every formula name uses: exp4j identifiers cannot hold / . -
    public static String flatten(ResourceLocation id) {
        return (id.getNamespace() + "_" + id.getPath()).replace('/', '_').replace('.', '_').replace('-', '_');
    }
}

package com.iafenvoy.saturn.data.information.getter.builtin;

import com.iafenvoy.saturn.Saturn;
import com.iafenvoy.saturn.attachment.ResourceHolderAttachment;
import com.iafenvoy.saturn.data.information.getter.EntityValueGetter;
import com.iafenvoy.saturn.data.information.model.PlayerViewData;
import com.iafenvoy.saturn.data.information.model.SavedPlayerViewContext;
import com.iafenvoy.saturn.data.information.model.ValueOrigin;
import com.iafenvoy.saturn.data.information.model.ViewValue;
import com.iafenvoy.saturn.registry.SaturnAttachments;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public enum ResourcesGetter implements EntityValueGetter<List<PlayerViewData.Resource>> {
    INSTANCE;

    public static final MapCodec<ResourcesGetter> CODEC = MapCodec.unit(INSTANCE);

    @Override
    public MapCodec<ResourcesGetter> codec() {
        return CODEC;
    }

    @Override
    public Codec<List<PlayerViewData.Resource>> valueCodec() {
        return PlayerViewData.Resource.CODEC.listOf();
    }

    @Override
    public ViewValue<List<PlayerViewData.Resource>> capture(Entity entity) {
        List<PlayerViewData.Resource> resources = new ArrayList<>();
        entity.getExistingData(SaturnAttachments.RESOURCE_HOLDER).ifPresent(attachment -> attachment.values().forEach((holder, value) -> {
            ResourceHolderAttachment.Audit audit = attachment.audit().get(holder);
            resources.add(new PlayerViewData.Resource(holder.unwrapKey().orElseThrow().location(), value,
                    audit == null ? Optional.empty() : Optional.of(audit.minSnapshot()),
                    audit == null ? Optional.empty() : Optional.of(audit.maxSnapshot()), audit == null ? -1 : audit.lastChangedTick()));
        }));
        return ViewValue.known(resources, ValueOrigin.CAPTURED);
    }

    @Override
    public ViewValue<List<PlayerViewData.Resource>> readSaved(SavedPlayerViewContext context) {
        CompoundTag attachments = context.player().getCompound("neoforge:attachments");
        return GetterSupport.saved(attachments, Saturn.MOD_ID + ":resource_holder", data -> {
            CompoundTag resource = data.getCompound(Saturn.MOD_ID + ":resource_holder");
            CompoundTag values = resource.getCompound("values");
            CompoundTag audits = resource.getCompound("audit");
            List<PlayerViewData.Resource> resources = new ArrayList<>();
            for (String key : values.getAllKeys()) {
                CompoundTag audit = audits.getCompound(key);
                resources.add(new PlayerViewData.Resource(ResourceLocation.parse(key), GetterSupport.getDouble(values, key),
                        audit.contains("min_snapshot") ? Optional.of(GetterSupport.getDouble(audit, "min_snapshot")) : Optional.empty(),
                        audit.contains("max_snapshot") ? Optional.of(GetterSupport.getDouble(audit, "max_snapshot")) : Optional.empty(),
                        audit.contains("last_changed_tick") ? GetterSupport.getLong(audit, "last_changed_tick") : -1L));
            }
            return resources;
        });
    }
}

package com.iafenvoy.saturn.runtime.wheel;

import com.iafenvoy.saturn.Saturn;
import com.iafenvoy.saturn.api.wheel.WheelEntryKind;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

import java.util.List;

public record WheelSlot(WheelEntryKind kind, ResourceLocation id) {
    // Never looked up, and the server forces it onto empty slots.
    public static final ResourceLocation EMPTY_ID = ResourceLocation.fromNamespaceAndPath(Saturn.MOD_ID, "empty");
    public static final WheelSlot EMPTY = new WheelSlot(WheelEntryKinds.EMPTY, EMPTY_ID);
    public static final Codec<WheelSlot> CODEC = RecordCodecBuilder.create(i -> i.group(
            WheelEntryKinds.CODEC.fieldOf("kind").forGetter(WheelSlot::kind),
            ResourceLocation.CODEC.fieldOf("id").forGetter(WheelSlot::id)
    ).apply(i, WheelSlot::new));
    public static final StreamCodec<RegistryFriendlyByteBuf, WheelSlot> STREAM_CODEC = StreamCodec.composite(
            WheelEntryKinds.STREAM_CODEC, WheelSlot::kind,
            ResourceLocation.STREAM_CODEC, WheelSlot::id,
            WheelSlot::new);
    public static final Codec<List<WheelSlot>> LIST_CODEC = CODEC.listOf();
    public static final StreamCodec<RegistryFriendlyByteBuf, List<WheelSlot>> LIST_STREAM_CODEC =
            STREAM_CODEC.apply(ByteBufCodecs.list());

    public static WheelSlot of(WheelEntryKind kind, ResourceLocation id) {
        return kind.holdsEntry() && id != null ? new WheelSlot(kind, id) : EMPTY;
    }

    public boolean isEmpty() {
        return !this.kind.holdsEntry();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof WheelSlot(
                WheelEntryKind kind1, ResourceLocation id1
        ) && this.kind.is(kind1) && this.id.equals(id1);
    }

    @Override
    public int hashCode() {
        return 31 * this.kind.id().hashCode() + this.id.hashCode();
    }

    @Override
    public @NotNull String toString() {
        return "WheelSlot[" + this.kind.id() + " " + this.id + "]";
    }
}

package com.iafenvoy.saturn.network.payload;

import com.iafenvoy.saturn.Saturn;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

import java.util.Optional;

// Both forms validate the source before the registered kind handles the request.
public record WheelActionC2SPayload(ResourceLocation source, ResourceLocation kind, ResourceLocation id,
                                    Optional<Boolean> enabled) implements CustomPacketPayload {
    public static final Type<WheelActionC2SPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Saturn.MOD_ID, "wheel_action_c2s"));
    public static final StreamCodec<RegistryFriendlyByteBuf, WheelActionC2SPayload> STREAM_CODEC = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC, WheelActionC2SPayload::source,
            ResourceLocation.STREAM_CODEC, WheelActionC2SPayload::kind,
            ResourceLocation.STREAM_CODEC, WheelActionC2SPayload::id,
            ByteBufCodecs.optional(ByteBufCodecs.BOOL), WheelActionC2SPayload::enabled,
            WheelActionC2SPayload::new);

    // What a cell press sends: the direction, if the entry has one, is read on the server.
    public static WheelActionC2SPayload press(ResourceLocation source, ResourceLocation kind, ResourceLocation id) {
        return new WheelActionC2SPayload(source, kind, id, Optional.empty());
    }

    @Override
    public @NotNull Type<WheelActionC2SPayload> type() {
        return TYPE;
    }
}

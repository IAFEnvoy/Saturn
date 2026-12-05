package com.iafenvoy.saturn.network.payload;

import com.iafenvoy.saturn.Saturn;
import com.iafenvoy.saturn.runtime.keybind.ServerKey;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

public record KeybindChangeC2SPayload(ServerKey key, boolean pressed) implements CustomPacketPayload {
    public static final Type<KeybindChangeC2SPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Saturn.MOD_ID, "keybind_change_c2s"));
    public static final StreamCodec<RegistryFriendlyByteBuf, KeybindChangeC2SPayload> STREAM_CODEC = StreamCodec.composite(
            ServerKey.STREAM_CODEC, KeybindChangeC2SPayload::key,
            ByteBufCodecs.BOOL, KeybindChangeC2SPayload::pressed,
            KeybindChangeC2SPayload::new);

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}

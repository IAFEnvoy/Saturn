package com.iafenvoy.saturn.runtime.keybind;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

public record ServerKey(String key) {
    public static final StreamCodec<ByteBuf, ServerKey> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, ServerKey::key,
            ServerKey::new);
}

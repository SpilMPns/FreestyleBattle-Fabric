package com.freestyle.mod.network;

import com.freestyle.mod.FreestyleMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** Server-to-client command to start or stop a synchronized battle beat. */
public record BeatPlaybackPayload(String action, String beatId, long startAtMillis) implements CustomPayload {
    public static final Id<BeatPlaybackPayload> ID =
        new Id<>(Identifier.of(FreestyleMod.MOD_ID, "beat_playback"));

    public static final PacketCodec<RegistryByteBuf, BeatPlaybackPayload> CODEC =
        PacketCodec.tuple(
            PacketCodecs.STRING, BeatPlaybackPayload::action,
            PacketCodecs.STRING, BeatPlaybackPayload::beatId,
            PacketCodecs.VAR_LONG, BeatPlaybackPayload::startAtMillis,
            BeatPlaybackPayload::new
        );

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}

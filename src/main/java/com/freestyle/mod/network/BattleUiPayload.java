package com.freestyle.mod.network;

import com.freestyle.mod.FreestyleMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** Server-to-client state for the dedicated freestyle battle screen. */
public record BattleUiPayload(String json) implements CustomPayload {
    public static final Id<BattleUiPayload> ID =
        new Id<>(Identifier.of(FreestyleMod.MOD_ID, "battle_ui"));
    public static final PacketCodec<RegistryByteBuf, BattleUiPayload> CODEC =
        PacketCodec.tuple(PacketCodecs.STRING, BattleUiPayload::json, BattleUiPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}

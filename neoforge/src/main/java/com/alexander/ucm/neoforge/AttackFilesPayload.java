package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.neoforge.client.move.ClientAttacks;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.HashMap;
import java.util.Map;

public record AttackFilesPayload(Map<ResourceLocation, String> files) implements CustomPacketPayload {
	public static final Type<AttackFilesPayload> TYPE = new Type<>(Constants.id("attack_files"));
	public static final StreamCodec<ByteBuf, AttackFilesPayload> CODEC = ByteBufCodecs.<ByteBuf, ResourceLocation, String, Map<ResourceLocation, String>>map(
		HashMap::new, ResourceLocation.STREAM_CODEC, ByteBufCodecs.stringUtf8(1 << 22)).map(AttackFilesPayload::new, AttackFilesPayload::files);

	public void handle(IPayloadContext context) {
		ClientAttacks.load(files, context.player().registryAccess());
	}

	@Override
	public Type<AttackFilesPayload> type() {
		return TYPE;
	}
}

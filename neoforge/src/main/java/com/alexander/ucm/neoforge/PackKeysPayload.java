package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.input.PackKey;
import com.alexander.ucm.neoforge.client.PackKeys;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

public record PackKeysPayload(List<PackKey> keys) implements CustomPacketPayload {
	public static final Type<PackKeysPayload> TYPE = new Type<>(Constants.id("pack_keys"));
	public static final StreamCodec<RegistryFriendlyByteBuf, PackKeysPayload> CODEC = PackKey.STREAM_CODEC.apply(ByteBufCodecs.list()).map(PackKeysPayload::new, PackKeysPayload::keys);

	public void handle(IPayloadContext context) {
		PackKeys.load(keys);
	}

	@Override
	public Type<PackKeysPayload> type() {
		return TYPE;
	}
}

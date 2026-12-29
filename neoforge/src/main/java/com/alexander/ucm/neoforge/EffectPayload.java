package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.effect.PlayedEffect;
import com.alexander.ucm.neoforge.client.ClientEffects;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record EffectPayload(PlayedEffect effect) implements CustomPacketPayload {
	public static final Type<EffectPayload> TYPE = new Type<>(Constants.id("effect"));
	public static final StreamCodec<FriendlyByteBuf, EffectPayload> CODEC = PlayedEffect.STREAM_CODEC.map(EffectPayload::new, EffectPayload::effect);

	public void handle(IPayloadContext context) {
		ClientEffects.play(effect);
	}

	@Override
	public Type<EffectPayload> type() {
		return TYPE;
	}
}

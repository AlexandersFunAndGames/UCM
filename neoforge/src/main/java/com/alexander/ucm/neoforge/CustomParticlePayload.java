package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.neoforge.client.ClientParticles;
import com.alexander.ucm.neoforge.client.EffectStage;
import com.alexander.ucm.script.CustomParticle;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record CustomParticlePayload(CustomParticle particle) implements CustomPacketPayload {
	public static final Type<CustomParticlePayload> TYPE = new Type<>(Constants.id("custom_particle"));
	public static final StreamCodec<FriendlyByteBuf, CustomParticlePayload> CODEC =
		CustomParticle.STREAM_CODEC.map(CustomParticlePayload::new, CustomParticlePayload::particle);

	public void handle(IPayloadContext context) {
		ClientParticles.spawn(EffectStage.GAME, particle);
	}

	@Override
	public Type<CustomParticlePayload> type() {
		return TYPE;
	}
}

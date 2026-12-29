package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.HashMap;
import java.util.Map;

public record QueryValuesPayload(int entity, Map<ResourceLocation, Float> values) implements CustomPacketPayload {
	public static final Type<QueryValuesPayload> TYPE = new Type<>(Constants.id("query_values"));
	public static final StreamCodec<ByteBuf, QueryValuesPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, QueryValuesPayload::entity,
		ByteBufCodecs.map(HashMap::new, ResourceLocation.STREAM_CODEC, ByteBufCodecs.FLOAT), QueryValuesPayload::values,
		QueryValuesPayload::new);

	public void handle(IPayloadContext context) {
		Entity seen = context.player().level().getEntity(entity);
		if (seen != null) ClientAnimations.sent(seen, values);
	}

	@Override
	public Type<QueryValuesPayload> type() {
		return TYPE;
	}
}

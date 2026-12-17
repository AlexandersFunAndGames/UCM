package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.ai.AiMob;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.Mob;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record TargetPayload(int entity, boolean has) implements CustomPacketPayload {
	public static final Type<TargetPayload> TYPE = new Type<>(Constants.id("target"));
	public static final StreamCodec<ByteBuf, TargetPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, TargetPayload::entity,
		ByteBufCodecs.BOOL, TargetPayload::has,
		TargetPayload::new);

	public void handle(IPayloadContext context) {
		if (context.player().level().getEntity(entity) instanceof Mob mob) ((AiMob) mob).ucm$setHasTarget(has);
	}

	@Override
	public Type<TargetPayload> type() {
		return TYPE;
	}
}

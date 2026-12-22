package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.NativeMoves;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record NativeStatePayload(int entity, String state, int age) implements CustomPacketPayload {
	public static final Type<NativeStatePayload> TYPE = new Type<>(Constants.id("native_state"));
	public static final StreamCodec<ByteBuf, NativeStatePayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, NativeStatePayload::entity,
		ByteBufCodecs.stringUtf8(256), NativeStatePayload::state,
		ByteBufCodecs.VAR_INT, NativeStatePayload::age,
		NativeStatePayload::new);

	public void handle(IPayloadContext context) {
		Entity target = context.player().level().getEntity(entity);
		if (target != null) NativeMoves.start(target, state, age);
	}

	@Override
	public Type<NativeStatePayload> type() {
		return TYPE;
	}
}

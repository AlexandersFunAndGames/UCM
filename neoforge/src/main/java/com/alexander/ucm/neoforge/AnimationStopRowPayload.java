package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.attack.PlayerAttacks;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record AnimationStopRowPayload(ResourceLocation animation, int number, int row) implements CustomPacketPayload {
	public static final Type<AnimationStopRowPayload> TYPE = new Type<>(Constants.id("animation_stop_row"));
	public static final StreamCodec<ByteBuf, AnimationStopRowPayload> CODEC = StreamCodec.composite(
		ResourceLocation.STREAM_CODEC, AnimationStopRowPayload::animation,
		ByteBufCodecs.VAR_INT, AnimationStopRowPayload::number,
		ByteBufCodecs.VAR_INT, AnimationStopRowPayload::row,
		AnimationStopRowPayload::new);

	public void handle(IPayloadContext context) {
		PlayerAttacks.stopRow(context.player(), animation, number, row);
	}

	@Override
	public Type<AnimationStopRowPayload> type() {
		return TYPE;
	}
}

package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record AnimationEditorPayload() implements CustomPacketPayload {
	public static final Type<AnimationEditorPayload> TYPE = new Type<>(Constants.id("animation_editor"));
	public static final StreamCodec<ByteBuf, AnimationEditorPayload> CODEC = StreamCodec.unit(new AnimationEditorPayload());

	public void handle(IPayloadContext context) {
		EditorClient.openAnimations();
	}

	@Override
	public Type<AnimationEditorPayload> type() {
		return TYPE;
	}
}

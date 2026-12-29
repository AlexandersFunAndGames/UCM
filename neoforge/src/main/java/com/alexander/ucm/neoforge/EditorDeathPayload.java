package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.DeathMessages;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record EditorDeathPayload(DeathMessages.Info info) implements CustomPacketPayload {
	public static final Type<EditorDeathPayload> TYPE = new Type<>(Constants.id("editor_death"));
	public static final StreamCodec<ByteBuf, EditorDeathPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.STRING_UTF8, DeathMessages.Info::id,
		ByteBufCodecs.STRING_UTF8, DeathMessages.Info::message,
		ByteBufCodecs.STRING_UTF8, DeathMessages.Info::text,
		DeathMessages.Info::new).map(EditorDeathPayload::new, EditorDeathPayload::info);

	public void handle(IPayloadContext context) {
		EditorClient.death = info;
	}

	@Override
	public Type<EditorDeathPayload> type() {
		return TYPE;
	}
}

package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.ai.AiNames;
import com.alexander.ucm.editor.EditorFiles;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

public record EditorAskAiNamesPayload(List<String> entities) implements CustomPacketPayload {
	public static final int MAX_ENTITIES = 64;
	public static final Type<EditorAskAiNamesPayload> TYPE = new Type<>(Constants.id("editor_ask_ai_names"));
	public static final StreamCodec<ByteBuf, EditorAskAiNamesPayload> CODEC = ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID).apply(ByteBufCodecs.list(MAX_ENTITIES))
		.map(EditorAskAiNamesPayload::new, EditorAskAiNamesPayload::entities);

	public void handle(IPayloadContext context) {
		ServerPlayer player = (ServerPlayer) context.player();
		if (EditorFiles.allowed(player)) context.reply(new EditorAiNamesPayload(entities, AiNames.of(player.serverLevel(), entities)));
	}

	@Override
	public Type<EditorAskAiNamesPayload> type() {
		return TYPE;
	}
}

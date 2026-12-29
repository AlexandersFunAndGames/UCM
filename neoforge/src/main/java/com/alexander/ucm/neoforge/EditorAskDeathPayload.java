package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.DeathMessages;
import com.alexander.ucm.editor.EditorFiles;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record EditorAskDeathPayload(String pack, String id) implements CustomPacketPayload {
	public static final Type<EditorAskDeathPayload> TYPE = new Type<>(Constants.id("editor_ask_death"));
	public static final StreamCodec<ByteBuf, EditorAskDeathPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID), EditorAskDeathPayload::pack,
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID), EditorAskDeathPayload::id,
		EditorAskDeathPayload::new);

	public void handle(IPayloadContext context) {
		ServerPlayer player = (ServerPlayer) context.player();
		context.reply(new EditorDeathPayload(EditorFiles.allowed(player) ? DeathMessages.info(player.server, pack, id)
			: DeathMessages.Info.failed(id, "ucm.editor.no_permission")));
	}

	@Override
	public Type<EditorAskDeathPayload> type() {
		return TYPE;
	}
}

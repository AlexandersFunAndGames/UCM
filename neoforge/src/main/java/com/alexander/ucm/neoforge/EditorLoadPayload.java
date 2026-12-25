package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorFiles;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record EditorLoadPayload(String pack, String id) implements CustomPacketPayload {
	public static final Type<EditorLoadPayload> TYPE = new Type<>(Constants.id("editor_load"));
	public static final StreamCodec<ByteBuf, EditorLoadPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID), EditorLoadPayload::pack,
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID), EditorLoadPayload::id,
		EditorLoadPayload::new);

	public void handle(IPayloadContext context) {
		ServerPlayer player = (ServerPlayer) context.player();
		if (!EditorFiles.allowed(player)) return;
		EditorFiles.Source source = EditorFiles.load(player.server, pack, id);
		if (source == null) context.reply(new EditorResultPayload(0, EditorFiles.fail(player.server, id, "ucm.editor.not_found")));
		else if (Math.max(source.json().length(), source.others().length()) > EditorFiles.MAX_JSON)
			context.reply(new EditorResultPayload(0, EditorFiles.fail(player.server, id, "ucm.editor.too_large")));
		else context.reply(new EditorSourcePayload(source));
	}

	@Override
	public Type<EditorLoadPayload> type() {
		return TYPE;
	}
}

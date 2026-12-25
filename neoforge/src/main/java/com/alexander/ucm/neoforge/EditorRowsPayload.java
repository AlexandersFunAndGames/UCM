package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorFiles;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

public record EditorRowsPayload(String id) implements CustomPacketPayload {
	public static final Type<EditorRowsPayload> TYPE = new Type<>(Constants.id("editor_rows"));
	public static final StreamCodec<ByteBuf, EditorRowsPayload> CODEC = ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID).map(EditorRowsPayload::new, EditorRowsPayload::id);

	public void handle(IPayloadContext context) {
		ServerPlayer player = (ServerPlayer) context.player();
		if (EditorFiles.allowed(player)) context.reply(answer(player.server));
	}

	private EditorSectionPayload answer(MinecraftServer server) {
		EditorFiles.Source source = EditorFiles.load(server, EditorFiles.PACK, id);
		if (source == null) return new EditorSectionPayload(id, "{}", "", List.of());
		try {
			String json = JsonParser.parseString(source.json()) instanceof JsonObject file && file.get("ucm") instanceof JsonObject section ? section.toString() : "{}";
			if (json.length() > EditorFiles.MAX_JSON) return new EditorSectionPayload(id, "{}", "ucm.editor.rows_too_large", List.of());
			return new EditorSectionPayload(id, json, "", source.errors().stream()
				.filter(error -> error.path().equals("ucm") || error.path().startsWith("ucm.")).toList());
		} catch (JsonParseException e) {
			return new EditorSectionPayload(id, "{}", "ucm.editor.bad_json", List.of());
		}
	}

	@Override
	public Type<EditorRowsPayload> type() {
		return TYPE;
	}
}

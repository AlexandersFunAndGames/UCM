package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.script.ValueType;
import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

public record EditorRowCheckPayload(int edit, String id, String json, Optional<ValueType> takes, Map<String, ValueType> variables) implements CustomPacketPayload {
	public static final Type<EditorRowCheckPayload> TYPE = new Type<>(Constants.id("editor_row_check"));
	public static final int MAX_VARIABLES = 1024;
	private static final StreamCodec<ByteBuf, ValueType> VALUE_TYPE = ByteBufCodecs.stringUtf8(64).map(EditorRowCheckPayload::valueType, ValueType::toString);
	public static final StreamCodec<ByteBuf, EditorRowCheckPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, EditorRowCheckPayload::edit,
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID), EditorRowCheckPayload::id,
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_JSON), EditorRowCheckPayload::json,
		ByteBufCodecs.optional(VALUE_TYPE), EditorRowCheckPayload::takes,
		ByteBufCodecs.map(HashMap::new, ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID), VALUE_TYPE, MAX_VARIABLES), EditorRowCheckPayload::variables,
		EditorRowCheckPayload::new);

	private static ValueType valueType(String name) {
		ValueType type = ValueType.parse(name);
		if (type == null) throw new DecoderException("No value type " + name);
		return type;
	}

	public void handle(IPayloadContext context) {
		ServerPlayer player = (ServerPlayer) context.player();
		if (EditorFiles.allowed(player)) context.reply(new EditorErrorsPayload(edit, id, EditorFiles.checkRow(player.server, id, json, takes, variables)));
	}

	@Override
	public Type<EditorRowCheckPayload> type() {
		return TYPE;
	}
}

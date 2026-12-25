package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.ai.AiNames;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

public record EditorAiNamesPayload(List<String> entities, AiNames names) implements CustomPacketPayload {
	public static final Type<EditorAiNamesPayload> TYPE = new Type<>(Constants.id("editor_ai_names"));
	private static final StreamCodec<ByteBuf, List<String>> STRINGS = ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list());
	public static final StreamCodec<ByteBuf, EditorAiNamesPayload> CODEC = StreamCodec.composite(
		STRINGS, EditorAiNamesPayload::entities,
		StreamCodec.composite(STRINGS, AiNames::goals, STRINGS, AiNames::behaviors, AiNames::new), EditorAiNamesPayload::names,
		EditorAiNamesPayload::new);

	public void handle(IPayloadContext context) {
		if (entities.equals(EditorClient.aiNames.entities)) EditorClient.aiNames = this;
	}

	@Override
	public Type<EditorAiNamesPayload> type() {
		return TYPE;
	}
}

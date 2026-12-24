package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorPacks;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record EditorPackMadePayload(EditorPacks.Made made) implements CustomPacketPayload {
	public static final Type<EditorPackMadePayload> TYPE = new Type<>(Constants.id("editor_pack_made"));
	static final StreamCodec<ByteBuf, EditorPacks.Made> MADE = StreamCodec.composite(
		ByteBufCodecs.STRING_UTF8, EditorPacks.Made::id,
		ByteBufCodecs.BOOL, EditorPacks.Made::ok,
		ByteBufCodecs.STRING_UTF8, EditorPacks.Made::message,
		EditorPacks.Made::new);
	public static final StreamCodec<ByteBuf, EditorPackMadePayload> CODEC = MADE.map(EditorPackMadePayload::new, EditorPackMadePayload::made);

	public void handle(IPayloadContext context) {
		EditorClient.made(made);
	}

	@Override
	public Type<EditorPackMadePayload> type() {
		return TYPE;
	}
}

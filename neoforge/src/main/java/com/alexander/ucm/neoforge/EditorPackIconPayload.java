package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorPacks;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record EditorPackIconPayload(String pack, long changed, byte[] png) implements CustomPacketPayload {
	public static final Type<EditorPackIconPayload> TYPE = new Type<>(Constants.id("editor_pack_icon"));
	public static final StreamCodec<ByteBuf, EditorPackIconPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.STRING_UTF8, EditorPackIconPayload::pack,
		ByteBufCodecs.VAR_LONG, EditorPackIconPayload::changed,
		ByteBufCodecs.byteArray(EditorPacks.MAX_ICON), EditorPackIconPayload::png,
		EditorPackIconPayload::new);

	public void handle(IPayloadContext context) {
		EditorClient.icon(pack, changed, png);
	}

	@Override
	public Type<EditorPackIconPayload> type() {
		return TYPE;
	}
}

package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorPacks;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// the pack list is sent before this
public record EditorPackDeletedPayload(EditorPacks.Deleted deleted) implements CustomPacketPayload {
	public static final Type<EditorPackDeletedPayload> TYPE = new Type<>(Constants.id("editor_pack_deleted"));
	public static final StreamCodec<ByteBuf, EditorPackDeletedPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.STRING_UTF8, EditorPacks.Deleted::id,
		ByteBufCodecs.stringUtf8(EditorPacks.MAX_NAME), EditorPacks.Deleted::name,
		ByteBufCodecs.BOOL, EditorPacks.Deleted::ok,
		ByteBufCodecs.STRING_UTF8, EditorPacks.Deleted::message,
		EditorOpenPayload.FILE.apply(ByteBufCodecs.list()), EditorPacks.Deleted::files,
		EditorPacks.Deleted::new).map(EditorPackDeletedPayload::new, EditorPackDeletedPayload::deleted);

	public void handle(IPayloadContext context) {
		EditorClient.deleted(deleted);
	}

	@Override
	public Type<EditorPackDeletedPayload> type() {
		return TYPE;
	}
}

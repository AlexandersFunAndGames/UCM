package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorFiles;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record EditorRenamePayload(String from, String to) implements CustomPacketPayload {
	public static final Type<EditorRenamePayload> TYPE = new Type<>(Constants.id("editor_rename"));
	public static final StreamCodec<ByteBuf, EditorRenamePayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID), EditorRenamePayload::from,
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID), EditorRenamePayload::to,
		EditorRenamePayload::new);

	public void handle(IPayloadContext context) {
		ServerPlayer player = (ServerPlayer) context.player();
		EditorFiles.rename(player, from, to, result -> PacketDistributor.sendToPlayer(player, new EditorResultPayload(0, result)));
	}

	@Override
	public Type<EditorRenamePayload> type() {
		return TYPE;
	}
}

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

import java.util.List;

public record EditorCopyPayload(String pack, String from, String to) implements CustomPacketPayload {
	public static final Type<EditorCopyPayload> TYPE = new Type<>(Constants.id("editor_copy"));
	public static final StreamCodec<ByteBuf, EditorCopyPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.STRING_UTF8, EditorCopyPayload::pack,
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID), EditorCopyPayload::from,
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID), EditorCopyPayload::to,
		EditorCopyPayload::new);

	public void handle(IPayloadContext context) {
		ServerPlayer player = (ServerPlayer) context.player();
		EditorFiles.copy(player, pack, from, to, result -> {
			EditorPacksPayload.send(player, true, List.of(result));
			PacketDistributor.sendToPlayer(player, new EditorResultPayload(0, result));
		});
	}

	@Override
	public Type<EditorCopyPayload> type() {
		return TYPE;
	}
}

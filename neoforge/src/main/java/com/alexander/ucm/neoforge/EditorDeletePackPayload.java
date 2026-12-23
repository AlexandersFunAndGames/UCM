package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.EditorPacks;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record EditorDeletePackPayload(String pack) implements CustomPacketPayload {
	public static final Type<EditorDeletePackPayload> TYPE = new Type<>(Constants.id("editor_delete_pack"));
	public static final StreamCodec<ByteBuf, EditorDeletePackPayload> CODEC = ByteBufCodecs.STRING_UTF8.map(EditorDeletePackPayload::new, EditorDeletePackPayload::pack);

	public void handle(IPayloadContext context) {
		ServerPlayer player = (ServerPlayer) context.player();
		EditorPacks.delete(player, pack, deleted -> {
			if (EditorFiles.allowed(player)) EditorPacksPayload.send(player);
			PacketDistributor.sendToPlayer(player, new EditorPackDeletedPayload(deleted));
		});
	}

	@Override
	public Type<EditorDeletePackPayload> type() {
		return TYPE;
	}
}

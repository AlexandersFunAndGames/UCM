package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.PackMirrors;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record EditorMirrorPayload(String pack, String folder, boolean overwrite) implements CustomPacketPayload {
	public static final Type<EditorMirrorPayload> TYPE = new Type<>(Constants.id("editor_mirror"));
	public static final StreamCodec<ByteBuf, EditorMirrorPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.STRING_UTF8, EditorMirrorPayload::pack,
		ByteBufCodecs.STRING_UTF8, EditorMirrorPayload::folder,
		ByteBufCodecs.BOOL, EditorMirrorPayload::overwrite,
		EditorMirrorPayload::new);

	public void handle(IPayloadContext context) {
		ServerPlayer player = (ServerPlayer) context.player();
		if (!PackMirrors.allowed(player)) return;
		PackMirrors.set(player.server, pack, folder, overwrite, state -> PacketDistributor.sendToPlayer(player, new EditorMirrorStatePayload(state)));
	}

	@Override
	public Type<EditorMirrorPayload> type() {
		return TYPE;
	}
}

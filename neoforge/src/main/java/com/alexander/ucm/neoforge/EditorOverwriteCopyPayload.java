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

import java.util.List;

public record EditorOverwriteCopyPayload(String pack, List<String> files) implements CustomPacketPayload {
	public static final Type<EditorOverwriteCopyPayload> TYPE = new Type<>(Constants.id("editor_overwrite_copy"));
	public static final StreamCodec<ByteBuf, EditorOverwriteCopyPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.STRING_UTF8, EditorOverwriteCopyPayload::pack,
		ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), EditorOverwriteCopyPayload::files,
		EditorOverwriteCopyPayload::new);

	public void handle(IPayloadContext context) {
		ServerPlayer player = (ServerPlayer) context.player();
		if (!PackMirrors.allowed(player)) return;
		PackMirrors.overwrite(player.server, pack, files).forEach(state -> PacketDistributor.sendToPlayer(player, new EditorMirrorStatePayload(state)));
	}

	@Override
	public Type<EditorOverwriteCopyPayload> type() {
		return TYPE;
	}
}

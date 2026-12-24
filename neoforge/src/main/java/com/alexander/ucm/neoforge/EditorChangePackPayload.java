package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorPacks;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record EditorChangePackPayload(String pack, String name, String description, boolean newIcon) implements CustomPacketPayload {
	public static final Type<EditorChangePackPayload> TYPE = new Type<>(Constants.id("editor_change_pack"));
	public static final StreamCodec<ByteBuf, EditorChangePackPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.STRING_UTF8, EditorChangePackPayload::pack,
		ByteBufCodecs.stringUtf8(EditorPacks.MAX_NAME), EditorChangePackPayload::name,
		ByteBufCodecs.stringUtf8(EditorPacks.MAX_DESCRIPTION), EditorChangePackPayload::description,
		ByteBufCodecs.BOOL, EditorChangePackPayload::newIcon,
		EditorChangePackPayload::new);

	public void handle(IPayloadContext context) {
		ServerPlayer player = (ServerPlayer) context.player();
		byte[] icon = EditorIconPiecePayload.take(player);
		EditorPacks.change(player, pack, name, description, newIcon ? icon : null, changed -> {
			if (changed.ok()) EditorPacksPayload.send(player);
			PacketDistributor.sendToPlayer(player, new EditorPackChangedPayload(changed));
		});
	}

	@Override
	public Type<EditorChangePackPayload> type() {
		return TYPE;
	}
}

package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.store.DataKey;
import com.alexander.ucm.store.DataStore;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.util.FriendlyByteBufUtil;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// level attachments only sync within their own level
public record WorldDataPayload(byte[] data) implements CustomPacketPayload {
	public static final Type<WorldDataPayload> TYPE = new Type<>(Constants.id("world_data"));
	public static final StreamCodec<ByteBuf, WorldDataPayload> CODEC = ByteBufCodecs.BYTE_ARRAY.map(WorldDataPayload::new, WorldDataPayload::data);

	public static WorldDataPayload of(DataStore store, RegistryAccess registries) {
		return new WorldDataPayload(FriendlyByteBufUtil.writeCustomData(buf -> store.write(buf, DataKey.Sync.ALL), registries));
	}

	public void handle(IPayloadContext context) {
		Level level = context.player().level();
		level.getData(UCMAttachments.SYNCED).read(new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(data), level.registryAccess()));
	}

	@Override
	public Type<WorldDataPayload> type() {
		return TYPE;
	}
}

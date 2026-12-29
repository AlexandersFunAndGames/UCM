package com.alexander.ucm.neoforge;

import com.alexander.ucm.effect.HeldEffects;
import com.alexander.ucm.neoforge.client.ClientEffects;
import com.alexander.ucm.store.Behaviors;
import com.alexander.ucm.store.DataKey;
import com.alexander.ucm.store.DataStore;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.attachment.AttachmentSyncHandler;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.attachment.IAttachmentSerializer;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

public final class UCMAttachments {
	public static final AttachmentType<DataStore> DATA = AttachmentType.builder(DataStore::new)
		.serialize(new IAttachmentSerializer<CompoundTag, DataStore>() {
			@Override
			public DataStore read(IAttachmentHolder holder, CompoundTag tag, HolderLookup.Provider registries) {
				return DataStore.load(holder, tag);
			}

			@Override
			public CompoundTag write(DataStore store, HolderLookup.Provider registries) {
				return store.save(registries);
			}
		})
		// death copies go through the Clone listener for keep_on_death
		.copyHandler((store, holder, registries) -> store.copy(holder))
		.build();

	// the whole world's own data, sits on the overworld
	public static final AttachmentType<DataStore> WORLD = AttachmentType.builder(level -> new DataStore(((ServerLevel) level).getServer()))
		.serialize(new IAttachmentSerializer<CompoundTag, DataStore>() {
			@Override
			public DataStore read(IAttachmentHolder level, CompoundTag tag, HolderLookup.Provider registries) {
				return DataStore.load(((ServerLevel) level).getServer(), tag);
			}

			@Override
			public CompoundTag write(DataStore store, HolderLookup.Provider registries) {
				return store.save(registries);
			}
		})
		.build();

	public static final AttachmentType<DataStore> SYNCED = AttachmentType.builder(holder -> holder.getData(DATA))
		.sync(new AttachmentSyncHandler<>() {
			@Override
			public void write(RegistryFriendlyByteBuf buf, DataStore store, boolean initialSync) {
				if (!initialSync) {
					store.write(buf, DataKey.Sync.ALL);
					return;
				}
				// Entity.load replaces DATA after this attachment is made
				DataStore current = ((IAttachmentHolder) store.holder()).getData(DATA);
				if (current.syncs(DataKey.Sync.ALL)) current.write(buf, DataKey.Sync.ALL);
			}

			@Override
			public DataStore read(IAttachmentHolder holder, RegistryFriendlyByteBuf buf, DataStore previous) {
				return UCMAttachments.read(holder, buf, previous);
			}
		})
		.build();

	public static final AttachmentType<DataStore> SELF = AttachmentType.builder(holder -> holder.getData(DATA))
		.sync(new AttachmentSyncHandler<>() {
			@Override
			public boolean sendToPlayer(IAttachmentHolder holder, ServerPlayer to) {
				return holder == to;
			}

			// the initial sync skips sendToPlayer, resendSelf covers it
			@Override
			public void write(RegistryFriendlyByteBuf buf, DataStore store, boolean initialSync) {
				if (!initialSync) store.write(buf, DataKey.Sync.SELF);
			}

			@Override
			public DataStore read(IAttachmentHolder holder, RegistryFriendlyByteBuf buf, DataStore previous) {
				return UCMAttachments.read(holder, buf, previous);
			}
		})
		.build();

	public static final AttachmentType<Behaviors> BEHAVIORS = AttachmentType.builder(() -> Behaviors.NONE)
		.serialize(Behaviors.CODEC, behaviors -> !behaviors.isEmpty())
		// empty ones stay attached so a reset reaches clients, new trackers skip them
		.sync(new AttachmentSyncHandler<>() {
			@Override
			public void write(RegistryFriendlyByteBuf buf, Behaviors behaviors, boolean initialSync) {
				if (!initialSync || !behaviors.isEmpty()) Behaviors.STREAM_CODEC.encode(buf, behaviors);
			}

			@Override
			public Behaviors read(IAttachmentHolder holder, RegistryFriendlyByteBuf buf, Behaviors previous) {
				Behaviors behaviors = Behaviors.STREAM_CODEC.decode(buf);
				if (holder instanceof Entity entity) {
					// set early so the size event sees it
					entity.setData(UCMAttachments.BEHAVIORS, behaviors);
					entity.refreshDimensions();
				}
				return behaviors;
			}
		})
		.build();

	public static final AttachmentType<HeldEffects> EFFECTS = AttachmentType.builder(() -> HeldEffects.NONE)
		.serialize(HeldEffects.CODEC, effects -> !effects.running().isEmpty())
		// stays attached when empty like the behaviors, clients never hear of a removed one
		.sync(new AttachmentSyncHandler<>() {
			@Override
			public void write(RegistryFriendlyByteBuf buf, HeldEffects effects, boolean initialSync) {
				if (initialSync && effects.running().isEmpty()) return;
				effects.write(buf, ServerLifecycleHooks.getCurrentServer().overworld().getGameTime());
			}

			@Override
			public HeldEffects read(IAttachmentHolder holder, RegistryFriendlyByteBuf buf, HeldEffects previous) {
				Entity entity = (Entity) holder;
				HeldEffects effects = HeldEffects.read(buf, entity.level().getGameTime());
				ClientEffects.hold(entity, effects);
				return effects;
			}
		})
		.build();

	public static void attachSynced(IAttachmentHolder holder, DataStore store) {
		if (store.syncs(DataKey.Sync.ALL) && holder.getExistingDataOrNull(SYNCED) != store) holder.setData(SYNCED, store);
	}

	public static void resendSelf(ServerPlayer player) {
		DataStore store = player.getExistingDataOrNull(DATA);
		if (store != null && store.syncs(DataKey.Sync.SELF)) player.setData(SELF, store);
	}

	private static DataStore read(IAttachmentHolder holder, RegistryFriendlyByteBuf buf, DataStore previous) {
		DataStore store = previous == null ? new DataStore(holder) : previous;
		store.read(buf);
		return store;
	}

	private UCMAttachments() {
	}
}

package com.alexander.ucm.state;

import com.alexander.ucm.attack.PlayerAttacks;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.event.ScriptEvent;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.platform.PlatformHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

// the states an entity is in, by state id. the map is never changed, only replaced
public record States(Map<ResourceLocation, On> on) {
	public static final States NONE = new States(Map.of());

	public static final class On {
		private int ticks;
		private final long start;
		private boolean starting;
		// copied from the file, clients don't have that one
		private EnumSet<StateFile.Prevents> prevents = EnumSet.noneOf(StateFile.Prevents.class);

		// ticks left or -1, start is in game time
		public On(int ticks, long start) {
			this.ticks = ticks;
			this.start = start;
		}

		public int ticks() {
			return ticks;
		}

		public long start() {
			return start;
		}
	}

	private static States of(Entity entity) {
		return PlatformHelper.getInstance().states(entity);
	}

	private static void set(Entity entity, Map<ResourceLocation, On> on) {
		PlatformHelper.getInstance().setStates(entity, new States(on));
	}

	public static boolean prevents(Entity entity, StateFile.Prevents what) {
		for (On state : of(entity).on.values()) {
			if (state.prevents.contains(what)) return true;
		}
		return false;
	}

	public static void start(LivingEntity entity, StateFile file, int ticks) {
		// a dead player would take it through the respawn
		if (entity.isDeadOrDying()) return;
		if (!of(entity).on.containsKey(file.id()) && !PlatformHelper.getInstance().canStartState(entity, file.id(), ticks)) return;
		// a listener can kill it
		if (entity.isDeadOrDying()) return;
		On old = of(entity).on.get(file.id());
		// an endless one has nothing to refresh, setting it again would only send it again
		if (old != null && old.ticks < 0 && ticks < 0) return;
		On now = new On(ticks, old == null ? entity.level().getGameTime() : old.start);
		// on_start can start it again, that's still the first start
		now.starting = old == null || old.starting;
		now.prevents = file.prevents();
		Map<ResourceLocation, On> on = new HashMap<>(of(entity).on);
		on.put(file.id(), now);
		set(entity, on);
		if (old != null) return;
		file.addModifiers(entity);
		if (entity instanceof Player player && file.prevents().contains(StateFile.Prevents.ATTACK)) PlayerAttacks.stop(player);
		run(file.onStart(), entity, false);
		// on_start can stop it again
		On current = of(entity).on.get(file.id());
		if (current == null || !current.starting) return;
		current.starting = false;
		Triggers.STATE_START.fire(entity, file.id(), PlatformHelper.getInstance().stepBudget());
	}

	public static int ticks(double seconds) {
		return (int) Math.ceil(seconds * 20);
	}

	public static void stop(LivingEntity entity, ResourceLocation id) {
		end(entity, id, false);
	}

	public static void stopAll(LivingEntity entity) {
		of(entity).on.keySet().forEach(id -> end(entity, id, false));
	}

	public static void died(LivingEntity entity) {
		for (ResourceLocation id : of(entity).on.keySet()) {
			StateFile file = Scripts.current().states().get(id);
			if (!(entity instanceof Player) || file == null || !file.keepOnDeath()) end(entity, id, false);
		}
	}

	private static void end(LivingEntity entity, ResourceLocation id, boolean expired) {
		Map<ResourceLocation, On> on = new HashMap<>(of(entity).on);
		On ended = on.remove(id);
		if (ended == null) return;
		set(entity, on);
		StateFile file = Scripts.current().states().get(id);
		// null when its file has an error since the last reload
		if (file != null) {
			file.removeModifiers(entity);
			run(file.onEnd(), entity, expired);
			if (!ended.starting) Triggers.STATE_END.fire(entity, id, expired, PlatformHelper.getInstance().stepBudget());
		}
		// last, a listener can start it again
		PlatformHelper.getInstance().stateEnded(entity, id, expired);
	}

	private static void run(@Nullable ScriptEvent actions, LivingEntity entity, boolean expired) {
		if (actions != null) actions.run(entity, expired, PlatformHelper.getInstance().stepBudget());
	}

	public static void tick(LivingEntity entity) {
		long now = entity.level().getGameTime();
		of(entity).on.forEach((id, on) -> {
			// started earlier in this tick, or already replaced by another state's actions
			if (on.start == now || of(entity).on.get(id) != on) return;
			StateFile file = Scripts.current().states().get(id);
			if (file != null) run(file.onTick(), entity, false);
			if (of(entity).on.get(id) == on && on.ticks > 0 && --on.ticks == 0) end(entity, id, true);
		});
	}

	// clients count on their own between syncs
	public void countDown() {
		for (On state : on.values()) {
			if (state.ticks > 0) state.ticks--;
		}
	}

	public void addModifiers(LivingEntity entity) {
		eachFile(StateFile::addModifiers, entity);
	}

	public void removeModifiers(LivingEntity entity) {
		eachFile(StateFile::removeModifiers, entity);
	}

	private void eachFile(BiConsumer<StateFile, LivingEntity> action, LivingEntity entity) {
		for (ResourceLocation id : on.keySet()) {
			StateFile file = Scripts.current().states().get(id);
			if (file != null) action.accept(file, entity);
		}
	}

	// before new files are in, the old ones still know their modifiers
	public static List<LivingEntity> beforeReload(MinecraftServer server) {
		List<LivingEntity> entities = new ArrayList<>();
		for (ServerLevel level : server.getAllLevels()) {
			for (Entity entity : level.getAllEntities()) {
				if (!(entity instanceof LivingEntity living) || of(living).on.isEmpty()) continue;
				of(living).removeModifiers(living);
				entities.add(living);
			}
		}
		return entities;
	}

	public static void afterReload(LivingEntity entity) {
		Map<ResourceLocation, On> on = new HashMap<>(of(entity).on);
		on.keySet().removeIf(States::gone);
		on.forEach((id, state) -> state.prevents = prevents(id));
		// always sends, clients hold the old prevents
		set(entity, on);
		of(entity).addModifiers(entity);
	}

	private static EnumSet<StateFile.Prevents> prevents(ResourceLocation id) {
		StateFile file = Scripts.current().states().get(id);
		return file == null ? EnumSet.noneOf(StateFile.Prevents.class) : file.prevents();
	}

	// one with an error stays until that's fixed
	private static boolean gone(ResourceLocation id) {
		return !Scripts.current().stateFiles().contains(id.withPrefix(StateFile.STATES));
	}

	@Nullable
	public CompoundTag save() {
		if (on.isEmpty()) return null;
		CompoundTag tag = new CompoundTag();
		on.forEach((id, state) -> {
			CompoundTag saved = new CompoundTag();
			saved.putInt("ticks", state.ticks);
			saved.putLong("start", state.start);
			tag.put(id.toString(), saved);
		});
		return tag;
	}

	// commands and spawn eggs can write anything in here
	public static States load(CompoundTag tag) {
		Map<ResourceLocation, On> on = new HashMap<>();
		for (String name : tag.getAllKeys()) {
			ResourceLocation id = ResourceLocation.tryParse(name);
			if (id == null || gone(id) || !(tag.get(name) instanceof CompoundTag saved)) continue;
			int ticks = saved.getInt("ticks");
			On state = new On(ticks > 0 ? ticks : -1, saved.getLong("start"));
			state.prevents = prevents(id);
			on.put(id, state);
		}
		return new States(on);
	}

	// sends ages, the client's clock can be a few ticks off
	public void write(FriendlyByteBuf buf, long now) {
		buf.writeMap(on, FriendlyByteBuf::writeResourceLocation, (b, state) -> {
			b.writeVarInt(state.ticks + 1);
			b.writeVarLong(Math.max(0, now - state.start));
			b.writeEnumSet(state.prevents, StateFile.Prevents.class);
		});
	}

	public static States read(FriendlyByteBuf buf, long now) {
		return new States(buf.readMap(FriendlyByteBuf::readResourceLocation, b -> {
			On state = new On(b.readVarInt() - 1, now - b.readVarLong());
			state.prevents = b.readEnumSet(StateFile.Prevents.class);
			return state;
		}));
	}
}

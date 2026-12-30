package com.alexander.ucm.neoforge.api;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.Map;

/** Server side effect events on the NeoForge bus. */
public abstract class EffectEvent extends Event {
	private final ResourceLocation effect;
	@Nullable
	private final Entity entity;

	protected EffectEvent(ResourceLocation effect, @Nullable Entity entity) {
		this.effect = effect;
		this.entity = entity;
	}

	public ResourceLocation getEffect() {
		return effect;
	}

	/** Null for a one shot at a place, or when the entity isn't in the level anymore or yet. */
	@Nullable
	public Entity getEntity() {
		return entity;
	}

	/** A one shot is about to be sent, hits included. Cancel it and nobody gets it. */
	public static class Play extends EffectEvent implements ICancellableEvent {
		private final ServerLevel level;
		private final Vec3 position;
		private final Map<String, Float> values;
		@Nullable
		private final Entity source;

		public Play(ServerLevel level, ResourceLocation effect, @Nullable Entity entity, Vec3 position, Map<String, Float> values,
				@Nullable Entity source) {
			super(effect, entity);
			this.level = level;
			this.position = position;
			this.values = Collections.unmodifiableMap(values);
			this.source = source;
		}

		public ServerLevel getLevel() {
			return level;
		}

		public Vec3 getPosition() {
			return position;
		}

		public Map<String, Float> getValues() {
			return values;
		}

		/** Who caused it, the attacker for a hit. */
		@Nullable
		public Entity getSource() {
			return source;
		}
	}

	/** A held effect is about to start on an entity. New values for a running one don't fire it. */
	public static class Start extends EffectEvent implements ICancellableEvent {
		private final Map<String, Float> values;

		public Start(ResourceLocation effect, Entity entity, Map<String, Float> values) {
			super(effect, entity);
			this.values = Collections.unmodifiableMap(values);
		}

		public Map<String, Float> getValues() {
			return values;
		}
	}

	/** A held effect was stopped. Not fired when its entity is removed. */
	public static class Stop extends EffectEvent {
		public Stop(ResourceLocation effect, Entity entity) {
			super(effect, entity);
		}
	}
}

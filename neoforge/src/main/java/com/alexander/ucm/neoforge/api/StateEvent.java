package com.alexander.ucm.neoforge.api;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

/** Server side state events on the NeoForge bus. */
public abstract class StateEvent extends LivingEvent {
	private final ResourceLocation state;

	protected StateEvent(LivingEntity entity, ResourceLocation state) {
		super(entity);
		this.state = state;
	}

	public ResourceLocation getState() {
		return state;
	}

	/**
	 * An entity is about to get into a state it isn't in. Starting a running one again doesn't fire it. You can't change the length here.
	 * Don't cancel it and start the state again from the listener, that fires this event again and never ends.
	 */
	public static class Start extends StateEvent implements ICancellableEvent {
		private final int ticks;

		public Start(LivingEntity entity, ResourceLocation state, int ticks) {
			super(entity, state);
			this.ticks = ticks;
		}

		/** How long it lasts, -1 runs until stopped. */
		public int getTicks() {
			return ticks;
		}
	}

	/**
	 * A state ended, after its on_end actions, which can have started it again already (see UcmApi.hasState). Not fired when a reload
	 * drops a state whose file is gone, when the entity is removed or unloaded, or when the server stops.
	 */
	public static class End extends StateEvent {
		private final boolean expired;

		public End(LivingEntity entity, ResourceLocation state, boolean expired) {
			super(entity, state);
			this.expired = expired;
		}

		/** True when its time ran out, false when something stopped it. */
		public boolean isExpired() {
			return expired;
		}
	}
}

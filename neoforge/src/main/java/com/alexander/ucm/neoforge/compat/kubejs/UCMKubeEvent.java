package com.alexander.ucm.neoforge.compat.kubejs;

import com.alexander.ucm.neoforge.api.AttackStartEvent;
import com.alexander.ucm.neoforge.api.EffectEvent;
import com.alexander.ucm.neoforge.api.StateEvent;
import dev.latvian.mods.kubejs.entity.KubeLivingEntityEvent;
import dev.latvian.mods.kubejs.event.KubeEvent;
import dev.latvian.mods.kubejs.player.KubePlayerEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.Map;

// ids are strings so scripts can compare them with ==
public class UCMKubeEvent {
	public abstract static class Effect<T extends EffectEvent> implements KubeEvent {
		protected final T event;

		protected Effect(T event) {
			this.event = event;
		}

		public String getEffect() {
			return event.getEffect().toString();
		}

		@Nullable
		public Entity getEntity() {
			return event.getEntity();
		}
	}

	public static class EffectPlay extends Effect<EffectEvent.Play> {
		public EffectPlay(EffectEvent.Play event) {
			super(event);
		}

		public ServerLevel getLevel() {
			return event.getLevel();
		}

		public Vec3 getPosition() {
			return event.getPosition();
		}

		public Map<String, Float> getValues() {
			return event.getValues();
		}

		@Nullable
		public Entity getSource() {
			return event.getSource();
		}
	}

	public static class EffectStart extends Effect<EffectEvent.Start> {
		public EffectStart(EffectEvent.Start event) {
			super(event);
		}

		public Map<String, Float> getValues() {
			return event.getValues();
		}
	}

	public static class EffectStop extends Effect<EffectEvent.Stop> {
		public EffectStop(EffectEvent.Stop event) {
			super(event);
		}
	}

	public abstract static class State<T extends StateEvent> implements KubeLivingEntityEvent {
		protected final T event;

		protected State(T event) {
			this.event = event;
		}

		@Override
		public LivingEntity getEntity() {
			return event.getEntity();
		}

		public String getState() {
			return event.getState().toString();
		}
	}

	public static class StateStart extends State<StateEvent.Start> {
		public StateStart(StateEvent.Start event) {
			super(event);
		}

		public int getTicks() {
			return event.getTicks();
		}
	}

	public static class StateEnd extends State<StateEvent.End> {
		public StateEnd(StateEvent.End event) {
			super(event);
		}

		public boolean isExpired() {
			return event.isExpired();
		}
	}

	public static class AttackStart implements KubePlayerEvent {
		private final AttackStartEvent event;

		public AttackStart(AttackStartEvent event) {
			this.event = event;
		}

		@Override
		public Player getEntity() {
			return event.getEntity();
		}

		public String getAttack() {
			return event.getAttack().id().toString();
		}
	}
}

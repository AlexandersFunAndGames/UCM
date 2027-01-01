package com.alexander.ucm.move;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.Locale;
import java.util.Map;

// what a gun of Iron's Arms 'n Artifice plays instead of its own animations
public record GunLooks(Map<Moment, Look> looks) {
	public enum Moment {
		DRAW(true), IDLE(false), IDLE_EMPTY(false), WALK(false), SPRINT(false), FIRE(true), LAST_SHOT(true), DRY_FIRE(false), RELOAD(true), RELOAD_EMPTY(true);

		public final boolean body;

		Moment(boolean body) {
			this.body = body;
		}

		public boolean reload() {
			return this == RELOAD || this == RELOAD_EMPTY;
		}

		public String key() {
			return name().toLowerCase(Locale.ROOT);
		}
	}

	// animation moves the gun and the first person arms, body the player everyone sees, speed is 0 when the file has none
	public record Look(@Nullable ResourceLocation animation, @Nullable ResourceLocation body, float speed) {
	}

	@Nullable
	public Look look(Moment moment) {
		Look look = looks.get(moment);
		Look fallback = switch (moment) {
			case LAST_SHOT -> looks.get(Moment.FIRE);
			case RELOAD_EMPTY -> looks.get(Moment.RELOAD);
			default -> null;
		};
		if (look == null) look = fallback;
		else if (fallback != null) {
			look = new Look(look.animation == null ? fallback.animation : look.animation, look.body == null ? fallback.body : look.body,
				look.speed == 0 ? fallback.speed : look.speed);
		}
		return look == null || look.speed != 0 ? look : new Look(look.animation, look.body, 1);
	}
}

package com.alexander.ucm.fake.geo;

import java.util.Map;

public class AnimatableInstanceCache {
	public AnimatableManager getManagerForId(long id) {
		AnimationController attack = new AnimationController("attack");
		attack.triggerableAnim("bite");
		attack.triggerableAnim("slam");
		return new AnimatableManager(Map.of("attack", attack, "idle", new AnimationController("idle")));
	}
}

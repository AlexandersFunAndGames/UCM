package com.alexander.ucm.fake.geo;

import java.util.ArrayList;
import java.util.List;

// geckolib's GeoEntity shape, where triggerAnim is a default method
public class FakeGeoMob {
	public final List<String> triggered = new ArrayList<>();
	private final AnimatableInstanceCache cache = new AnimatableInstanceCache();

	public int getId() {
		return 7;
	}

	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return cache;
	}

	public void triggerAnim(String controller, String anim) {
		triggered.add(controller + "/" + anim);
	}
}

package com.alexander.ucm.fake.geo;

import net.minecraft.world.entity.AnimationState;

// like a mob whose registerControllers loads client classes on a dedicated server
public class FakeBrokenGeoMob {
	public static final Object ATTACK_STATE = new Object();
	public AnimationState roarAnimationState = new AnimationState();

	public int getId() {
		return 9;
	}

	public AnimatableInstanceCache getAnimatableInstanceCache() {
		throw new NoClassDefFoundError("net/minecraft/client/Minecraft");
	}

	public void triggerAnim(String controller, String anim) {
	}

	public int getAttackState() {
		return 0;
	}

	public void setAttackState(int state) {
		throw new IllegalStateException("no attack " + state);
	}
}

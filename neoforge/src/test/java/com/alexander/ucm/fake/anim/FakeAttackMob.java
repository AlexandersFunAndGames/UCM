package com.alexander.ucm.fake.anim;

import net.minecraft.world.entity.AnimationState;

// shaped like cataclysm's Internal_Animation_Monster
public class FakeAttackMob {
	public static final Object ATTACK_STATE = new Object();
	public AnimationState idleAnimationState = new AnimationState();
	public AnimationState sonicBoomAnimationState = new AnimationState();
	public AnimationState chargeState = new AnimationState();
	private int attackState;

	public int getAttackState() {
		return attackState;
	}

	public void setAttackState(int state) {
		attackState = state;
	}
}

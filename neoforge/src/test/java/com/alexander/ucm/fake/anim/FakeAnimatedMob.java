package com.alexander.ucm.fake.anim;

public class FakeAnimatedMob implements IAnimatedEntity {
	public static final Animation SMASH = Animation.create(40);
	public static final Animation SWING_ATTACK = Animation.create(25);
	// not in getAnimations, the client can't resolve it
	public static final Animation UNLISTED = Animation.create(10);
	private Animation animation = NO_ANIMATION;
	private int tick;

	@Override
	public int getAnimationTick() {
		return tick;
	}

	@Override
	public void setAnimationTick(int tick) {
		this.tick = tick;
	}

	@Override
	public Animation getAnimation() {
		return animation;
	}

	@Override
	public void setAnimation(Animation animation) {
		this.animation = animation;
		tick = 0;
	}

	@Override
	public Animation[] getAnimations() {
		return new Animation[] {SMASH, SWING_ATTACK};
	}
}

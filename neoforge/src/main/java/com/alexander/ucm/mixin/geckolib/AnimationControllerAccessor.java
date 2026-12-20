package com.alexander.ucm.mixin.geckolib;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationProcessor.QueuedAnimation;

import java.util.Queue;

@Mixin(value = AnimationController.class, remap = false)
public interface AnimationControllerAccessor {
	@Accessor("currentAnimation")
	void ucm$setCurrentAnimation(QueuedAnimation animation);

	@Accessor("animationQueue")
	Queue<QueuedAnimation> ucm$getAnimationQueue();

	@Accessor("animationQueue")
	void ucm$setAnimationQueue(Queue<QueuedAnimation> queue);
}

package com.alexander.ucm.neoforge.client.anim;

import traben.entity_model_features.EMFAnimationApi;
import traben.entity_model_features.models.IEMFModel;
import traben.entity_model_features.models.parts.EMFModelPartRoot;

import javax.annotation.Nullable;

public final class EmfCompat {
	public static void register() {
		try {
			EMFAnimationApi.registerAnimationHook(new EMFAnimationApi.EMFAnimationHook() {
				// eyes and other layers draw the mob again, emf would animate over our pose there
				@Override
				public boolean onAnimationStart(AnimationContext context, boolean cancelled) {
					return context.animatingModelRoot() != root(ModelAnimator.followed);
				}
			});
		} catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}

	// animateModelForEntity looks right but makes emf animate again on the first draw
	// false when the pack has no model for it
	static boolean animate(Object model) {
		EMFModelPartRoot root = root(model);
		// a pack animation that fails outside a mob's render is off until the next reload
		if (root == null || EMFAnimationApi.getCurrentEntity() == null) return false;
		root.animate();
		return true;
	}

	@Nullable
	private static EMFModelPartRoot root(@Nullable Object model) {
		return model instanceof IEMFModel emf ? emf.emf$getEMFRootModel() : null;
	}

	private EmfCompat() {
	}
}

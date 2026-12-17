package com.alexander.ucm.mixin;

import com.alexander.ucm.ai.BuiltBehavior;
import net.minecraft.world.entity.ai.behavior.OneShot;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import net.minecraft.world.entity.ai.behavior.declarative.Trigger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Function;

@Mixin(BehaviorBuilder.class)
public abstract class BehaviorBuilderMixin {
	@Inject(method = "create(Ljava/util/function/Function;)Lnet/minecraft/world/entity/ai/behavior/OneShot;", at = @At("RETURN"))
	private static void ucm$rememberBuilder(Function<?, ?> builder, CallbackInfoReturnable<OneShot<?>> cir) {
		Class<?> host = builder.getClass().getNestHost();
		if (host != BehaviorBuilder.class) ((BuiltBehavior) cir.getReturnValue()).ucm$setBuilder(host);
	}

	@Inject(method = "sequence", at = @At("RETURN"))
	private static void ucm$nameAfterSecond(Trigger<?> first, Trigger<?> second, CallbackInfoReturnable<OneShot<?>> cir) {
		if (second instanceof BuiltBehavior built && built.ucm$builder() != null) ((BuiltBehavior) cir.getReturnValue()).ucm$setBuilder(built.ucm$builder());
	}
}

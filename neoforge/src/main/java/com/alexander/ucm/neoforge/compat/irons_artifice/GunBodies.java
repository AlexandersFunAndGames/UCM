package com.alexander.ucm.neoforge.compat.irons_artifice;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Animator;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.move.GunLooks;
import com.alexander.ucm.move.Weapon;
import io.redspace.irons_artifice.item.GunItem;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import software.bernie.geckolib.animatable.GeoItem;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.function.Predicate;

final class GunBodies {
	private static final int FADE = 3;

	@Nullable
	private static GunLooks looks(LivingEntity entity, ItemStack gun) {
		Weapon weapon = Scripts.current().moves().weapon(gun, entity.getOffhandItem());
		return weapon == null ? null : weapon.gun();
	}

	static void play(LivingEntity entity, ItemStack gun, GunLooks.Moment moment) {
		play(entity, gun, moment, 0);
	}

	// 0 seconds is the animation's own length
	static void play(LivingEntity entity, ItemStack gun, GunLooks.Moment moment, double seconds) {
		GunLooks looks = looks(entity, gun);
		GunLooks.Look look = looks == null ? null : looks.look(moment);
		Animation body = look == null || look.body() == null ? null : Scripts.current().animation(look.body());
		if (body == null) return;
		float speed = seconds > 0 && body.length() > 0 ? (float) Math.min(body.length() / seconds, Playing.MAX_SPEED) : look.speed();
		Animator.play(entity, body.with(Animation.Loop.ONCE), speed, FADE, FADE, Double.POSITIVE_INFINITY, null, false, Map.of());
	}

	static void stop(LivingEntity entity, ItemStack gun, Predicate<GunLooks.Moment> moments) {
		GunLooks looks = looks(entity, gun);
		if (looks == null) return;
		looks.looks().forEach((moment, look) -> {
			if (look.body() != null && moments.test(moment)) Animator.stop(entity, look.body(), FADE);
		});
	}

	static void changed(LivingEquipmentChangeEvent event) {
		ItemStack from = event.getFrom(), to = event.getTo();
		if (event.getSlot() != EquipmentSlot.MAINHAND || from.getItem() == to.getItem() && GeoItem.getId(from) == GeoItem.getId(to)) return;
		if (from.getItem() instanceof GunItem) stop(event.getEntity(), from, moment -> true);
		if (to.getItem() instanceof GunItem && !GunItem.isReloading(to)) play(event.getEntity(), to, GunLooks.Moment.DRAW);
	}

	private GunBodies() {
	}
}

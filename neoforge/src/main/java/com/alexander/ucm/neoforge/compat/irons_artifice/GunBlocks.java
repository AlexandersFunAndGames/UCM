package com.alexander.ucm.neoforge.compat.irons_artifice;

import com.alexander.ucm.script.ActionNode;
import com.alexander.ucm.script.BoolNode;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.NumberNode;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.ValueNode;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.Args;
import io.redspace.irons_artifice.item.GunItem;
import io.redspace.irons_artifice.item.GunplayManager;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.function.BiConsumer;
import java.util.function.Function;

import static com.alexander.ucm.script.ValueType.BOOLEAN;
import static com.alexander.ucm.script.ValueType.LIVING;
import static com.alexander.ucm.script.ValueType.NUMBER;

public final class GunBlocks {
	public static void register(BiConsumer<String, NodeType> r) {
		r.accept("shoot_gun", NodeType.action().in("of", LIVING).side(Side.SERVER).build(GunBlocks::shoot));
		r.accept("reload_gun", NodeType.action().in("of", LIVING).side(Side.SERVER).build(GunBlocks::reload));
		r.accept("is_reloading", NodeType.value(BOOLEAN).in("of", LIVING).side(Side.SERVER).build(a -> {
			Function<Ctx, LivingEntity> of = living(a);
			return (BoolNode) c -> {
				ItemStack held = of.apply(c).getMainHandItem();
				return held.getItem() instanceof GunItem && GunItem.isReloading(held);
			};
		}));
		r.accept("gun_ammo", NodeType.value(NUMBER).in("of", LIVING).side(Side.SERVER).build(a -> {
			Function<Ctx, LivingEntity> of = living(a);
			return (NumberNode) c -> {
				ItemStack held = of.apply(c).getMainHandItem();
				return held.getItem() instanceof GunItem ? GunItem.getMagazine(held).count() : 0;
			};
		}));
	}

	private static ActionNode shoot(Args a) {
		Function<Ctx, LivingEntity> of = living(a);
		return c -> {
			LivingEntity shooter = of.apply(c);
			// does nothing without a gun
			GunplayManager.tryFire(shooter, shooter.getViewVector(1));
		};
	}

	private static ActionNode reload(Args a) {
		Function<Ctx, LivingEntity> of = living(a);
		return c -> {
			LivingEntity entity = of.apply(c);
			ItemStack held = entity.getMainHandItem();
			// starting again would throw away the progress
			if (held.getItem() instanceof GunItem && !GunItem.isReloading(held)) GunplayManager.attemptStartReload(entity, held);
		};
	}

	private static Function<Ctx, LivingEntity> living(Args a) {
		ValueNode<?> of = a.value("of");
		Where where = a.where("of");
		return c -> {
			LivingEntity entity = (LivingEntity) of.eval(c);
			if (entity == null) throw new ScriptException("there's no entity here", where);
			return entity;
		};
	}

	private GunBlocks() {
	}
}

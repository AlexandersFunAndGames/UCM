package com.alexander.ucm.neoforge;

import com.alexander.ucm.move.ThrownWeapon;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public final class UCMEntities {
	public static final EntityType<ThrownWeapon> THROWN_WEAPON = EntityType.Builder.<ThrownWeapon>of(ThrownWeapon::new, MobCategory.MISC)
		.sized(0.8F, 0.8F).clientTrackingRange(8).updateInterval(1).setShouldReceiveVelocityUpdates(false).noSave().noSummon().fireImmune().build("thrown_weapon");

	private UCMEntities() {
	}
}

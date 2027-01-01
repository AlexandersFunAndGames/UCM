package com.alexander.ucm.neoforge.compat.irons_spellbooks;

import com.alexander.ucm.neoforge.compat.spells.ManaSystem;
import io.redspace.ironsspellbooks.data.MagicData;
import io.redspace.ironsspellbooks.network.SyncManaPacket;
import io.redspace.skillcasting.cast.CasterRef;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;

public final class SpellbooksMana implements ManaSystem {
	@Override
	public float get(Player player) {
		return MagicData.get(player).getMana();
	}

	@Override
	public void set(ServerPlayer player, float mana) {
		MagicData magic = MagicData.get(player);
		magic.setMana(mana);
		SyncManaPacket sync = new SyncManaPacket(CasterRef.entity(player).id(), (int) magic.getMana());
		// gametest mock players never negotiate channels
		if (player.connection.hasChannel(sync)) PacketDistributor.sendToPlayer(player, sync);
	}
}

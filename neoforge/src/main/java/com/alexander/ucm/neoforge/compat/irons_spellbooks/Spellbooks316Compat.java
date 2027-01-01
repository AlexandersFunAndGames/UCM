package com.alexander.ucm.neoforge.compat.irons_spellbooks;

import com.alexander.ucm.neoforge.compat.spells.ManaSystem;
import com.alexander.ucm.neoforge.compat.spells.SpellSystem;
import com.alexander.ucm.neoforge.compat.spells.SpellTriggers;
import io.redspace.ironsspellbooks.api.entity.IMagicEntity;
import io.redspace.ironsspellbooks.api.events.SpellOnCastEvent;
import io.redspace.ironsspellbooks.api.events.SpellPreCastEvent;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import io.redspace.ironsspellbooks.api.spells.CastType;
import io.redspace.ironsspellbooks.api.util.Utils;
import io.redspace.ironsspellbooks.network.SyncManaPacket;
import io.redspace.ironsspellbooks.player.ClientMagicData;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;

// 3.16 casts on its own, only players get events and there's none for the end
public final class Spellbooks316Compat implements SpellSystem, ManaSystem {
	private final Map<ServerPlayer, Cast> casts = new HashMap<>();

	private record Cast(ResourceLocation spell, int remaining) {
	}

	public Spellbooks316Compat() {
		NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, SpellPreCastEvent.class, this::start);
		NeoForge.EVENT_BUS.addListener(SpellOnCastEvent.class, this::cast);
		NeoForge.EVENT_BUS.addListener(EntityTickEvent.Post.class, this::tick);
		NeoForge.EVENT_BUS.addListener(EntityLeaveLevelEvent.class, event -> {
			// the same player goes on in the other dimension
			if (event.getEntity() instanceof ServerPlayer player && player.getRemovalReason() != Entity.RemovalReason.CHANGED_DIMENSION) casts.remove(player);
		});
		NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, event -> casts.clear());
	}

	private void start(SpellPreCastEvent event) {
		if (!(event.getEntity() instanceof ServerPlayer player)) return;
		AbstractSpell spell = SpellRegistry.getSpell(event.getSpellId());
		int castTicks = spell.getCastType() == CastType.INSTANT ? 0 : spell.getEffectiveCastTime(event.getSpellLevel(), player);
		if (SpellTriggers.start(player, spell.getSpellResource(), event.getSpellLevel(), castTicks)) event.setCanceled(true);
	}

	private void cast(SpellOnCastEvent event) {
		if (!(event.getEntity() instanceof ServerPlayer player)) return;
		AbstractSpell spell = SpellRegistry.getSpell(event.getSpellId());
		SpellTriggers.cast(player, spell.getSpellResource(), event.getSpellLevel());
		// instant ones are never casting, the next tick ends them. fake players never tick
		if (!(player instanceof FakePlayer) && spell.getCastType() == CastType.INSTANT) casts.put(player, new Cast(spell.getSpellResource(), 0));
	}

	private void tick(EntityTickEvent.Post event) {
		if (!(event.getEntity() instanceof ServerPlayer player)) return;
		MagicData magic = MagicData.getPlayerMagicData(player);
		ResourceLocation spell = magic.isCasting() ? ResourceLocation.parse(magic.getCastingSpellId()) : null;
		Cast last = spell == null ? casts.remove(player) : casts.put(player, new Cast(spell, magic.getCastDurationRemaining()));
		// it completes after our last look at it
		if (last != null && !last.spell.equals(spell)) SpellTriggers.end(player, last.spell, last.remaining <= 1);
	}

	@Override
	public Stream<ResourceLocation> spells() {
		return SpellRegistry.REGISTRY.keySet().stream();
	}

	@Override
	public boolean knows(ResourceLocation spell) {
		return SpellRegistry.REGISTRY.containsKey(spell);
	}

	@Override
	public boolean canCast(LivingEntity caster) {
		return caster instanceof ServerPlayer || caster instanceof IMagicEntity;
	}

	@Override
	public void cast(LivingEntity caster, ResourceLocation id, int level) {
		ResourceLocation running = casting(caster);
		if (id.equals(running)) return;
		// starting over a running one would only cancel it
		if (running != null) stop(caster);
		AbstractSpell spell = SpellRegistry.getSpell(id);
		if (caster instanceof ServerPlayer player) {
			spell.attemptInitiateCast(ItemStack.EMPTY, level, player.level(), player, CastSource.COMMAND, false, "command");
		} else if (caster instanceof IMagicEntity mob) {
			mob.initiateCastSpell(spell, level);
		}
	}

	@Override
	public void stop(LivingEntity caster) {
		if (caster instanceof ServerPlayer player) Utils.serverSideCancelCast(player);
		else if (caster instanceof IMagicEntity mob) mob.cancelCast();
	}

	@Override
	@Nullable
	public ResourceLocation casting(LivingEntity caster) {
		MagicData magic = caster instanceof ServerPlayer player ? MagicData.getPlayerMagicData(player)
			: caster instanceof IMagicEntity mob ? mob.getMagicData() : null;
		return magic != null && magic.isCasting() ? ResourceLocation.parse(magic.getCastingSpellId()) : null;
	}

	@Override
	public boolean localCasting(Player player) {
		return ClientMagicData.isCasting();
	}

	@Override
	public float get(Player player) {
		return MagicData.getPlayerMagicData(player).getMana();
	}

	@Override
	public void set(ServerPlayer player, float mana) {
		MagicData magic = MagicData.getPlayerMagicData(player);
		magic.setMana(mana);
		CustomPacketPayload sync;
		try {
			// 4.x has a packet of the same name, so this one can't be compiled against
			sync = SyncManaPacket.class.getConstructor(MagicData.class).newInstance(magic);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
		if (player.connection.hasChannel(sync)) PacketDistributor.sendToPlayer(player, sync);
	}
}

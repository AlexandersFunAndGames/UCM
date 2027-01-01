package com.alexander.ucm.neoforge.client;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nullable;

// the real world
final class GameStage extends EffectStage {
	@Override
	protected ClientLevel level() {
		return Minecraft.getInstance().level;
	}

	@Override
	protected Camera camera() {
		return Minecraft.getInstance().gameRenderer.getMainCamera();
	}

	@Override
	protected RandomSource random() {
		return level().random;
	}

	@Override
	protected float partialTick() {
		return Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
	}

	@Override
	protected double now() {
		return level().getGameTime() + (double) partialTick();
	}

	@Override
	protected Player viewer() {
		return Minecraft.getInstance().player;
	}

	@Override
	@Nullable
	protected Entity entity(int id) {
		return level().getEntity(id);
	}

	@Override
	protected void add(Particle particle) {
		Minecraft.getInstance().particleEngine.add(particle);
	}

	@Override
	protected void crack(int breaker, BlockPos pos, int progress) {
		Minecraft.getInstance().levelRenderer.destroyBlockProgress(breaker, pos, progress);
	}
}

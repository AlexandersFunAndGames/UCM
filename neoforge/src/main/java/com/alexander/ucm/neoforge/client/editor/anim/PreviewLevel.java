package com.alexander.ucm.neoforge.client.editor.anim;

import com.lowdragmc.lowdraglib2.utils.virtuallevel.DummyWorld;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

import javax.annotation.Nullable;

// in place of ldlib's wrapped client world, particles fall through that one and it moves the real world spawn
final class PreviewLevel extends ClientLevel {
	private final DummyWorld floor;

	PreviewLevel(DummyWorld floor) {
		super(Minecraft.getInstance().getConnection(), new ClientLevel.ClientLevelData(Difficulty.PEACEFUL, false, false), floor.dimension(), floor.dimensionTypeRegistration(),
			12, Minecraft.getInstance().level.getServerSimulationDistance(), floor.getProfilerSupplier(),
			Minecraft.getInstance().levelRenderer, floor.isDebug(), -1);
		this.floor = floor;
	}

	@Override
	public BlockGetter getChunkForCollisions(int x, int z) {
		return floor;
	}

	@Override
	public BlockState getBlockState(BlockPos pos) {
		return floor.getBlockState(pos);
	}

	@Override
	public FluidState getFluidState(BlockPos pos) {
		return floor.getFluidState(pos);
	}

	@Nullable
	@Override
	public BlockEntity getBlockEntity(BlockPos pos) {
		return floor.getBlockEntity(pos);
	}

	@Override
	public boolean hasChunkAt(BlockPos pos) {
		return floor.isLoaded(pos);
	}

	@Override
	public boolean isLoaded(BlockPos pos) {
		return floor.isLoaded(pos);
	}

	@Override
	public int getBrightness(LightLayer type, BlockPos pos) {
		return floor.getBrightness(type, pos);
	}

	@Override
	public int getBlockTint(BlockPos pos, ColorResolver color) {
		return floor.getBlockTint(pos, color);
	}

	@Override
	public void addParticle(ParticleOptions particle, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed) {
		floor.addParticle(particle, x, y, z, xSpeed, ySpeed, zSpeed);
	}

	@Override
	public void addParticle(ParticleOptions particle, boolean force, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed) {
		floor.addParticle(particle, force, x, y, z, xSpeed, ySpeed, zSpeed);
	}

	@Override
	public void addAlwaysVisibleParticle(ParticleOptions particle, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed) {
		floor.addAlwaysVisibleParticle(particle, x, y, z, xSpeed, ySpeed, zSpeed);
	}

	@Override
	public void addAlwaysVisibleParticle(ParticleOptions particle, boolean force, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed) {
		floor.addAlwaysVisibleParticle(particle, force, x, y, z, xSpeed, ySpeed, zSpeed);
	}

	@Override
	public void playLocalSound(double x, double y, double z, SoundEvent sound, SoundSource source, float volume, float pitch, boolean delayed) {
		floor.playLocalSound(x, y, z, sound, source, volume, pitch, delayed);
	}

	@Override
	public void playSound(@Nullable Player player, double x, double y, double z, SoundEvent sound, SoundSource source, float volume, float pitch) {
		floor.playSound(player, x, y, z, sound, source, volume, pitch);
	}
}

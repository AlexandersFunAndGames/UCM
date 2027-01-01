package com.alexander.ucm.neoforge.client.editor.anim;

import com.google.common.base.Suppliers;
import com.lowdragmc.lowdraglib2.utils.virtuallevel.DummyWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

// endless flat ground with its top at 0
final class TestLevel extends DummyWorld {
	TestLevel(RegistryAccess registries) {
		super(registries);
		asClientWorld = Suppliers.memoize(() -> new PreviewLevel(this));
	}

	@Override
	public BlockState getBlockState(BlockPos pos) {
		return (pos.getY() < 0 ? Blocks.STONE : Blocks.AIR).defaultBlockState();
	}

	// the chunks in here are empty
	@Override
	public BlockGetter getChunkForCollisions(int x, int z) {
		return this;
	}
}

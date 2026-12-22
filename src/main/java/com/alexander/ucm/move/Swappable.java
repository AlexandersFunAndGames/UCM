package com.alexander.ucm.move;

import net.minecraft.world.item.ItemStack;

import java.util.Collection;
import java.util.List;

public interface Swappable {
	boolean ucm$swapped();

	void ucm$setSwapped(boolean swapped);

	List<Runnable> ucm$waiting();

	Collection<ItemStack> ucm$before();
}

package com.alexander.ucm.mixin;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import javax.annotation.Nullable;

@Mixin(RecipeBookComponent.class)
public interface RecipeBookAccessor {
	@Nullable
	@Accessor("searchBox")
	EditBox ucm$getSearchBox();
}

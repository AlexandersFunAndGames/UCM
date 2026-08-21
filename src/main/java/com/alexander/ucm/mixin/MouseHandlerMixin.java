package com.alexander.ucm.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import com.alexander.ucm.data.ucm_events.UCMEventRegistry;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.keyed_data.KeyedData;
import com.alexander.ucm.variable_data.list.ListNewVariableData;
import com.alexander.ucm.variable_data.misc.CodeLinkVariableData;
import com.alexander.ucm.variable_data.number.NumNewVariableData;

import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;

@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
	
	@Shadow
	@Final
	private Minecraft minecraft;
	
	@ModifyVariable(method = "turnPlayer", at = @At("STORE"), ordinal = 2)
	protected double ucm_calculatePlayerTurnSensitivity(double o) {
		UCMEventRegistry.triggerEvent("calculate_player_turn_sensitivity", new ListNewVariableData(List.of(
				KeyedData.variable(new KeyedData("level", new CodeLinkVariableData(minecraft.level))),
				KeyedData.variable(new KeyedData("this", new CodeLinkVariableData(minecraft.player))),
				KeyedData.variable(new KeyedData("original_result", new NumNewVariableData(o)))
		)));
		VariableData d = KeyedData.getLast("turn_sensitivity");
		if (d != null) {
			Number flex = d.getFlex();
			if (flex != null) {
				return flex.doubleValue();
			}
		}
		return o;
	}
}
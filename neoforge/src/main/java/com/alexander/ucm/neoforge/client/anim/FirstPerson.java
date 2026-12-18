package com.alexander.ucm.neoforge.client.anim;

import com.alexander.ucm.anim.Playing;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.neoforged.fml.ModList;

import javax.annotation.Nullable;

import java.util.List;

public final class FirstPerson {
	private static final List<String> ARMS = List.of("right_arm", "left_arm", "right_sleeve", "left_sleeve");
	private static final boolean TR7ZW = ModList.get().isLoaded("firstperson");
	@Nullable
	public static Entity drawing;

	public static boolean on() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || TR7ZW) return false;
		List<Playing> playing = ClientAnimations.playing(player.getId(), player.level().getGameTime() + mc.getTimer().getGameTimeDeltaPartialTick(true));
		if (playing == null || mc.getCameraEntity() != player || mc.gameRenderer.getMainCamera().isDetached() || player.isSpectator() || player.isPassenger() || player.isScoping()
			|| player.getPose() != Pose.STANDING && player.getPose() != Pose.CROUCHING) return false;
		for (Playing p : playing) {
			for (String arm : ARMS) {
				if (p.animation().bones().containsKey(arm)) return true;
			}
		}
		return false;
	}

	private FirstPerson() {
	}
}

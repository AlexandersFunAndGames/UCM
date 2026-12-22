package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animation;
import net.minecraft.world.phys.Vec3;

record Pose(Animation animation, float seconds, int phase, Vec3 spot) {
}

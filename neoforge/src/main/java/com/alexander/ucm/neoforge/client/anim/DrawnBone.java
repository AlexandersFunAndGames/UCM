package com.alexander.ucm.neoforge.client.anim;

import java.util.List;

// values are in ModelPart units and axes, also for geckolib bones
public interface DrawnBone extends Bone {
	Object part();

	MobPose.Values now();

	List<DrawnBone> children();

	MobPose.Values initial();
}

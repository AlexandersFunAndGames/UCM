package com.alexander.ucm.neoforge.client.anim;

import java.util.List;

interface DrawnBone extends Bone {
	Object part();

	MobPose.Values now();

	List<DrawnBone> children();

	MobPose.Values initial();
}

package com.alexander.ucm.neoforge.client.anim;

interface DrawnBone extends Bone {
	Object part();

	MobPose.Values now();

	MobPose.Values initial();
}

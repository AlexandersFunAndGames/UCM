package com.alexander.ucm.neoforge.client.anim;

public interface Bone {
	int ROTATION = 0, POSITION = 1, SCALE = 2;

	void save();

	void restore();

	void add(int channel, float x, float y, float z);

	void blend(int channel, float x, float y, float z, float weight);
}

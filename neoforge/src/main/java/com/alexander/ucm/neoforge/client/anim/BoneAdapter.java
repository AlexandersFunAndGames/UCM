package com.alexander.ucm.neoforge.client.anim;

import javax.annotation.Nullable;
import java.util.Map;

public interface BoneAdapter {
	@Nullable
	Map<String, Bone> bones(Object model);
}

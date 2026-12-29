package com.alexander.ucm;

import com.alexander.ucm.neoforge.client.anim.AnchorPoints;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AnchorPointTests {
	private static final Matrix4f HAND = lens(70);

	@Test
	void staysOnTheItemAtAnyFov() {
		for (int fov = 30; fov <= 110; fov += 20) {
			Matrix4f level = lens(fov).translate(0.03F, -0.05F, 0).rotateZ(0.04F).rotateXYZ(0.5F, 2.1F, 0);
			// the last one is behind the camera, a big swing gets there
			for (Vector3f item : new Vector3f[] {new Vector3f(0.4F, -0.3F, -0.8F), new Vector3f(-0.9F, 0.6F, -0.2F), new Vector3f(0.5F, 0.2F, 0.3F)}) {
				Vector4f screen = HAND.transform(new Vector4f(item, 1));
				Vector4f drawn = level.transform(new Vector4f(AnchorPoints.behind(screen, level), 1));
				assertEquals(screen.x / screen.w, drawn.x / drawn.w, 0.001F);
				assertEquals(screen.y / screen.w, drawn.y / drawn.w, 0.001F);
				assertEquals(screen.w, drawn.w, 0.001F);
				assertTrue(AnchorPoints.behind(screen, HAND).equals(item, 0.001F));
			}
		}
	}

	private static Matrix4f lens(float fov) {
		return new Matrix4f().perspective((float) Math.toRadians(fov), 16 / 9F, 0.05F, 768);
	}
}

#version 150

uniform sampler2D DiffuseSampler;

uniform float Amount;
uniform float CenterX;
uniform float CenterY;

in vec2 texCoord;

out vec4 fragColor;

const int SAMPLES = 24;

void main() {
	// a point half the view away from the center smears Amount of the view
	vec2 smear = (texCoord - vec2(CenterX, CenterY)) * Amount * 2.0;
	vec3 color = vec3(0.0);
	for (int i = 0; i < SAMPLES; i++) {
		color += texture(DiffuseSampler, texCoord - smear * (float(i) / float(SAMPLES - 1))).rgb;
	}
	fragColor = vec4(color / float(SAMPLES), 1.0);
}

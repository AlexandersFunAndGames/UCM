#version 150

uniform sampler2D DiffuseSampler;

uniform float Amount;

in vec2 texCoord;

out vec4 fragColor;

void main() {
	vec3 color = texture(DiffuseSampler, texCoord).rgb;
	float gray = dot(color, vec3(0.299, 0.587, 0.114));
	fragColor = vec4(mix(color, vec3(gray), Amount), 1.0);
}

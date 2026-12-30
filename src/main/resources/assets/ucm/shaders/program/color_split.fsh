#version 150

uniform sampler2D DiffuseSampler;

uniform float Amount;

in vec2 texCoord;

out vec4 fragColor;

void main() {
	vec2 shift = vec2(Amount * 0.5, 0.0);
	float red = texture(DiffuseSampler, texCoord - shift).r;
	float green = texture(DiffuseSampler, texCoord).g;
	float blue = texture(DiffuseSampler, texCoord + shift).b;
	fragColor = vec4(red, green, blue, 1.0);
}

#version 150

uniform sampler2D DiffuseSampler;

uniform float Amount;
uniform float Phase;

in vec2 texCoord;

out vec4 fragColor;

const float TAU = 6.2831853;

void main() {
	vec2 wave = vec2(sin((texCoord.y * 3.0 + Phase) * TAU), sin((texCoord.x * 2.0 + Phase) * TAU));
	// less bend near an edge, nothing gets pulled from outside the view
	vec2 reach = min(vec2(Amount), min(texCoord, 1.0 - texCoord));
	fragColor = vec4(texture(DiffuseSampler, texCoord + wave * reach).rgb, 1.0);
}

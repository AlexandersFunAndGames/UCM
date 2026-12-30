#version 150

#moj_import <fog.glsl>

uniform sampler2D Sampler0;

uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform float Strength;
uniform float UcmTime;
uniform float speed;

in float vertexDistance;
in vec4 vertexColor;
in vec2 texCoord0;

out vec4 fragColor;

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

float noise(vec2 p) {
    vec2 cell = floor(p);
    vec2 f = smoothstep(0.0, 1.0, fract(p));
    return mix(mix(hash(cell), hash(cell + vec2(1.0, 0.0)), f.x),
        mix(hash(cell + vec2(0.0, 1.0)), hash(cell + vec2(1.0, 1.0)), f.x), f.y);
}

void main() {
    vec4 color = texture(Sampler0, texCoord0) * vec4(vertexColor.rgb, 1.0) * ColorModulator;
    // whole texels, so it stays as blocky as the skin
    vec2 texel = floor(texCoord0 * vec2(textureSize(Sampler0, 0)));
    float time = UcmTime * speed;
    float wave = noise(texel / 6.0 + vec2(time, -time * 0.6)) * noise(texel / 3.0 - vec2(time * 0.4, time));
    color.a *= Strength * smoothstep(0.05, 0.5, wave) * linear_fog_fade(vertexDistance, FogStart, FogEnd);
    fragColor = color;
}

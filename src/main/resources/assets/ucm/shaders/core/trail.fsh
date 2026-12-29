#version 150

uniform sampler2D Sampler0;

uniform vec4 ColorModulator;
uniform vec4 RampLow;
uniform vec4 RampHigh;
uniform float RampSize;
uniform vec3 RimColor;
uniform float Rim;
uniform float Ragged;
uniform float Grain;
uniform float Laid;
uniform float Span;
uniform float Gone;

in vec4 vertexColor;
in vec4 lightColor;
in vec2 texCoord0;
in vec2 ribbon;

out vec4 fragColor;

vec3 stopColor(int i) {
    int rgb = int(i < 4 ? RampLow[i] : RampHigh[i - 4]);
    return vec3(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255) / 255.0;
}

// no sin, it falls apart far along a long ribbon
float hash(vec2 p) {
    vec3 q = fract(p.xyx * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

float valueNoise(vec2 p) {
    vec2 cell = floor(p);
    vec2 f = smoothstep(0.0, 1.0, fract(p));
    return mix(mix(hash(cell), hash(cell + vec2(1.0, 0.0)), f.x),
        mix(hash(cell + vec2(0.0, 1.0)), hash(cell + vec2(1.0, 1.0)), f.x), f.y);
}

void main() {
    float along = ribbon.x;
    float across = ribbon.y;
    vec4 color = vertexColor;
    if (RampSize > 0.0) {
        float at = across * (RampSize - 1.0);
        int i = int(min(at, RampSize - 2.0));
        color.rgb *= mix(stopColor(i), stopColor(i + 1), at - float(i));
    }
    float band = 0.0;
    if (Rim > 0.0) {
        band = smoothstep(1.0 - Rim, 1.0 - Rim * 0.8, across);
        color.rgb = mix(color.rgb, RimColor, band);
    }
    if (Ragged > 0.0) {
        // about 12 cells a second along and 3 across, stuck to when the point was laid
        // skewed so the tongues trail behind the blade
        vec2 p = vec2((Laid - along * Span) * 12.0 - across * 2.5, across * 3.0) / Grain;
        float n = 0.0;
        float weight = 0.5;
        for (int i = 0; i < 4; i++) {
            n += valueNoise(p) * weight;
            p = p * vec2(2.0, 2.2) + 17.0;
            weight *= 0.65;
        }
        n /= 1.3184;
        // folded at the middle so the tips come out pointed
        float torn = clamp(abs(n - 0.5) * 3.8, 0.0, 1.0);
        float keep = across - Ragged * (0.08 + 0.47 * smoothstep(0.0, 0.7, along)) * torn;
        if (Gone > 0.0) {
            float hole = max((clamp((n - 0.5) * 2.2 + 0.5, 0.0, 1.0) + across) * 0.5, band * (0.9 + 0.1 * n));
            keep = min(keep, hole - Gone);
        }
        color.a *= clamp(keep / max(fwidth(keep), 0.0001) + 0.5, 0.0, 1.0);
    }
    fragColor = texture(Sampler0, texCoord0) * color * lightColor * ColorModulator;
}

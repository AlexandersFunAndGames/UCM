#version 150

uniform sampler2D Color;
uniform sampler2D Depth;
uniform float Alpha;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec4 color = texture(Color, texCoord);
    if (color.a == 0.0) discard;
    fragColor = color * Alpha;
    gl_FragDepth = texture(Depth, texCoord).r;
}

#version 150

uniform sampler2D Color;
uniform sampler2D Depth;
uniform sampler2D Opaque;
uniform sampler2D Layer0;
uniform sampler2D Layer1;
uniform sampler2D Layer2;
uniform sampler2D Layer3;
uniform sampler2D Layer4;
uniform float Alpha;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec4 color = texture(Color, texCoord);
    float body = texture(Depth, texCoord).r;
    float nearest = min(min(min(texture(Layer0, texCoord).r, texture(Layer1, texCoord).r), min(texture(Layer2, texCoord).r, texture(Layer3, texCoord).r)), texture(Layer4, texCoord).r);
    if (color.a == 0.0 || body >= nearest) discard;
    // nothing translucent drew here, only the depth goes in
    fragColor = nearest < texture(Opaque, texCoord).r ? color * Alpha : vec4(0.0);
    gl_FragDepth = body;
}

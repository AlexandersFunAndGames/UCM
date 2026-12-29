#version 150

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV2;

uniform sampler2D Sampler2;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec4 Sprite;

out vec4 vertexColor;
out vec4 lightColor;
out vec2 texCoord0;
out vec2 ribbon;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    vertexColor = Color;
    lightColor = texelFetch(Sampler2, UV2 / 16, 0);
    texCoord0 = mix(Sprite.xy, Sprite.zw, UV0);
    ribbon = UV0;
}

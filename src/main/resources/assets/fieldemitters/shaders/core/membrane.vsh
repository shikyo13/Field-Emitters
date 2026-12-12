#version 150
in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
out vec4 tint;
out vec3 accent;
out vec3 point;
out vec3 eye;
out vec2 pulse;
out vec2 response;
out float facing;
flat out int flags;
flat out float phase;

void main() {
    vec4 pos = ModelViewMat * vec4(Position, 1.0);
    gl_Position = ProjMat * pos;
    eye = pos.xyz;
    tint = Color;
    flags = UV2.x;
    phase = float(UV2.y) * (6.28318530718 / 32768.);
    accent = Normal;
    float z = sqrt(max(0., 1. - dot(UV0, UV0)));
    point = vec3(UV0, UV1.x < 0 ? -z : z);
    facing = float((abs(UV1.x) & 1023) - 1) / 511. - 1.;
    pulse = vec2(UV1.y & 127, (UV1.y >> 7) & 15) / vec2(127., 15.);
    response = vec2(UV1.y >> 11, abs(UV1.x) >> 10) / vec2(15., 31.);
}

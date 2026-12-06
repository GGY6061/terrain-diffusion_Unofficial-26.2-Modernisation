#version 330 compatibility

#include "/include/td/td_weather.glsl"
#include "/lib/sway.glsl"

uniform mat4 shadowModelView;
uniform mat4 shadowModelViewInverse;
uniform mat4 shadowProjection;
uniform vec3 cameraPosition;

in vec4 mc_Entity;
in vec2 mc_midTexCoord;

out vec2 texcoord;
out vec4 glcolor;

void main() {
    texcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
    vec2 lmcoord = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy;
    glcolor = gl_Color;

    // the same displacement as gbuffers_terrain, so the shadows sway with the plants
    vec4 viewPos = gl_ModelViewMatrix * gl_Vertex;
    vec3 playerPos = (shadowModelViewInverse * viewPos).xyz;
    bool top = gl_MultiTexCoord0.y < mc_midTexCoord.y;
    playerPos += pack_sway(playerPos + cameraPosition, mc_Entity.x, top, pack_skylight(lmcoord));

    vec4 clip = shadowProjection * shadowModelView * vec4(playerPos, 1.0);
    gl_Position = vec4(pack_distort(clip.xyz), clip.w);
}

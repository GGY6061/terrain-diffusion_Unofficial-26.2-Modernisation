#version 330 compatibility

#include "/include/td/td_weather.glsl"
#include "/lib/sway.glsl"

uniform mat4 gbufferModelView;
uniform mat4 gbufferModelViewInverse;
uniform mat4 shadowModelView;
uniform mat4 shadowProjection;
uniform vec3 cameraPosition;
uniform vec3 shadowLightPosition;

in vec4 mc_Entity;
in vec2 mc_midTexCoord;

out vec2 texcoord;
out vec2 lmcoord;
out vec4 glcolor;
out vec3 shadowClip;
out float sunFacing;
out float cloudLight;
out float ambientDim;
out float viewDistance;

void main() {
    texcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
    lmcoord = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy;
    glcolor = gl_Color;

    vec4 viewPos = gl_ModelViewMatrix * gl_Vertex;
    vec3 playerPos = (gbufferModelViewInverse * viewPos).xyz;
    bool top = gl_MultiTexCoord0.y < mc_midTexCoord.y;
    playerPos += pack_sway(playerPos + cameraPosition, mc_Entity.x, top, pack_skylight(lmcoord));
    gl_Position = gl_ProjectionMatrix * gbufferModelView * vec4(playerPos, 1.0);

    vec3 worldPos = playerPos + cameraPosition;
    vec3 normal = normalize(mat3(gbufferModelViewInverse) * (gl_NormalMatrix * gl_Normal));
    vec3 lightDir = normalize(mat3(gbufferModelViewInverse) * shadowLightPosition);
    bool plant = mc_Entity.x > 10000.5;
    sunFacing = plant ? 0.75 : clamp(dot(normal, lightDir) * 1.5, 0.0, 1.0);
    vec3 biased = playerPos + (plant ? lightDir * 0.1 : normal * 0.08);
    shadowClip = (shadowProjection * shadowModelView * vec4(biased, 1.0)).xyz;
    // cloud shadows and the darker sky under storms change slowly: once per vertex is enough
    // (with detailed cloud shadows on, composite works them out for every pixel instead)
    cloudLight = td_cloud_shadows() ? 1.0 : td_sun_transmittance_fast(worldPos, lightDir);
    ambientDim = td_ambient_dim(worldPos.xz);
    viewDistance = length(playerPos);
}

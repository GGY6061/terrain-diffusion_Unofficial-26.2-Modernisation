#version 330 compatibility

#include "/include/td/td_weather.glsl"

uniform mat4 gbufferModelViewInverse;
uniform mat4 dhProjection;
uniform vec3 cameraPosition;
uniform vec3 shadowLightPosition;

out vec4 glcolor;
out vec2 lmcoord;
out float sunFacing;
out float cloudLight;
out float ambientDim;
out float viewDistance;

void main() {
    glcolor = gl_Color;
    lmcoord = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy;

    vec4 viewPos = gl_ModelViewMatrix * gl_Vertex;
    gl_Position = dhProjection * viewPos;

    vec3 playerPos = (gbufferModelViewInverse * viewPos).xyz;
    vec3 worldPos = playerPos + cameraPosition;
    vec3 normal = normalize(mat3(gbufferModelViewInverse) * (gl_NormalMatrix * gl_Normal));
    vec3 lightDir = normalize(mat3(gbufferModelViewInverse) * shadowLightPosition);
    sunFacing = clamp(dot(normal, lightDir) * 1.5, 0.0, 1.0);
    // (with detailed cloud shadows on, composite works them out for every pixel instead)
    cloudLight = td_cloud_shadows() ? 1.0 : td_sun_transmittance_fast(worldPos, lightDir);
    ambientDim = td_ambient_dim(worldPos.xz);
    viewDistance = length(playerPos);
}

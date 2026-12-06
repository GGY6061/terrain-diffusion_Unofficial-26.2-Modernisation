/*
    What is drawn along a pixel: its view-space position and its distance from the eye (blocks),
    vanilla terrain first, then Distant Horizons; -1 for open sky.
*/
uniform sampler2D depthtex0;
uniform mat4 gbufferProjectionInverse;

#ifdef DISTANT_HORIZONS
uniform sampler2D dhDepthTex0;
uniform mat4 dhProjectionInverse;
#endif

vec3 td_unproject(mat4 projectionInverse, vec2 uv, float depth) {
    vec4 v = projectionInverse * vec4(vec3(uv, depth) * 2.0 - 1.0, 1.0);
    return v.xyz / v.w;
}

float td_scene_distance(vec2 uv, out vec3 viewPos) {
    float depth = texture(depthtex0, uv).r;
    viewPos = td_unproject(gbufferProjectionInverse, uv, depth);
    if (depth < 1.0) return length(viewPos);
#ifdef DISTANT_HORIZONS
    float dhDepth = texture(dhDepthTex0, uv).r;
    if (dhDepth < 1.0) {
        viewPos = td_unproject(dhProjectionInverse, uv, dhDepth);
        return length(viewPos);
    }
#endif
    return -1.0;
}

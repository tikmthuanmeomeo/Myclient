#version 150

uniform sampler2D DepthSampler;

layout(std140) uniform Data {
    vec4 Params; // search radius in half-resolution texels
};

out vec4 fragColor;

void main() {
    ivec2 size = textureSize(DepthSampler, 0);
    ivec2 p = ivec2(gl_FragCoord.xy) * 2;
    int radius = int(Params.x);
    float found = 1.0;
    for (int x = 0; x <= radius; x++) {
        float a = texelFetch(DepthSampler, clamp(p + ivec2(x * 2, 0), ivec2(0), size - 1), 0).r;
        float b = texelFetch(DepthSampler, clamp(p - ivec2(x * 2, 0), ivec2(0), size - 1), 0).r;
        if (min(a, b) < 1.0) {
            found = float(x) / 64.0;
            break;
        }
    }
    fragColor = vec4(found, 0.0, 0.0, 1.0);
}

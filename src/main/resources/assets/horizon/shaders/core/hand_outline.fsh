#version 150

uniform sampler2D DepthSampler;

layout(std140) uniform HandOutline {
    vec4 Color;
    vec4 Params; // line width in pixels, fill strength
};

out vec4 fragColor;

bool isHand(ivec2 p, ivec2 size) {
    return texelFetch(DepthSampler, clamp(p, ivec2(0), size - 1), 0).r < 1.0;
}

void main() {
    ivec2 size = textureSize(DepthSampler, 0);
    ivec2 p = ivec2(gl_FragCoord.xy);
    if (isHand(p, size)) {
        if (Params.y <= 0.0) discard;
        fragColor = vec4(Color.rgb, Params.y);
        return;
    }
    int radius = int(Params.x);
    float best = 1000.0;
    for (int x = -radius; x <= radius; x++) {
        for (int y = -radius; y <= radius; y++) {
            float d = length(vec2(x, y));
            if (d <= float(radius) + 0.5 && d < best && isHand(p + ivec2(x, y), size)) best = d;
        }
    }
    if (best > 999.0) discard;
    // solid next to the hand, softer towards the outside
    fragColor = vec4(Color.rgb, 1.0 - 0.5 * clamp((best - 1.0) / float(radius), 0.0, 1.0));
}

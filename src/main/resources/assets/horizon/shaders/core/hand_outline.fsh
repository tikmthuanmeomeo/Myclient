#version 150

uniform sampler2D DepthSampler;

layout(std140) uniform Data {
    vec4 Color;
    vec4 Params; // glow width, fill, time, style
};

out vec4 fragColor;

bool isHand(ivec2 p, ivec2 size) {
    return texelFetch(DepthSampler, clamp(p, ivec2(0), size - 1), 0).r < 1.0;
}

vec3 hue(float h) {
    return clamp(abs(fract(h + vec3(0.0, 2.0, 1.0) / 3.0) * 6.0 - 3.0) - 1.0, 0.0, 1.0);
}

vec3 tone(float time, int style, float d) {
    vec2 at = gl_FragCoord.xy;
    if (style == 0) {
        float w = 0.5 + 0.5 * sin((at.x + at.y) * 0.025 - time * 4.0);
        return mix(Color.rgb, mix(Color.rgb, vec3(1.0), 0.75), w * w);
    }
    if (style == 1) return hue((at.x + at.y) * 0.0016 - time * 0.25);
    if (style == 3) return mix(vec3(1.0, 0.92, 0.45), vec3(1.0, 0.18, 0.02), clamp(d * 1.3, 0.0, 1.0));
    return Color.rgb;
}

void main() {
    ivec2 size = textureSize(DepthSampler, 0);
    ivec2 p = ivec2(gl_FragCoord.xy);
    float time = Params.z;
    int style = int(Params.w);
    if (isHand(p, size)) {
        if (Params.y <= 0.0) discard;
        fragColor = vec4(tone(time, style, 0.0), Params.y);
        return;
    }
    float width = Params.x;
    if (style == 2) width *= 0.65 + 0.35 * sin(time * 4.0);
    if (style == 3) width *= 0.75 + 0.45 * abs(sin(gl_FragCoord.x * 0.09 + time * 7.0) * sin(gl_FragCoord.y * 0.05 - time * 9.0));
    // 16 directions, 10 distances: find the closest hand pixel
    float best = 1000.0;
    for (int i = 0; i < 16; i++) {
        float a = 6.2831853 * float(i) / 16.0;
        vec2 dir = vec2(cos(a), sin(a));
        for (int s = 1; s <= 10; s++) {
            float d = max(1.0, width * float(s) / 10.0);
            if (d >= best) break;
            if (isHand(p + ivec2(floor(dir * d + 0.5)), size)) { best = d; break; }
        }
    }
    if (best > 999.0) discard;
    float far = best / width;
    // a solid core line with a soft halo outside it
    float alpha = best <= 2.5 ? 1.0 : pow(1.0 - clamp(far, 0.0, 1.0), 1.4) * 0.85;
    fragColor = vec4(tone(time, style, far), alpha);
}

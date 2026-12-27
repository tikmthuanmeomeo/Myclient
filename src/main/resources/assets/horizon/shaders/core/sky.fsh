#version 150

uniform sampler2D DepthSampler;

layout(std140) uniform Data {
    vec4 Forward; // xyz, tan(fov / 2)
    vec4 Right;   // xyz, aspect
    vec4 Up;      // xyz, time
    vec4 Look;    // mode, brightness
};

out vec4 fragColor;

float hash(vec3 p) {
    p = fract(p * 0.3183099 + vec3(0.1, 0.2, 0.3));
    p *= 17.0;
    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}

float noise(vec3 x) {
    vec3 i = floor(x), f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash(i), hash(i + vec3(1, 0, 0)), f.x), mix(hash(i + vec3(0, 1, 0)), hash(i + vec3(1, 1, 0)), f.x), f.y),
               mix(mix(hash(i + vec3(0, 0, 1)), hash(i + vec3(1, 0, 1)), f.x), mix(hash(i + vec3(0, 1, 1)), hash(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}

float fbm(vec3 p) {
    float v = 0.0, a = 0.5;
    for (int i = 0; i < 5; i++) {
        v += a * noise(p);
        p = p * 2.03 + vec3(1.7, 9.2, 3.1);
        a *= 0.5;
    }
    return v;
}

float stars(vec3 d, float scale, float amount, float time) {
    vec3 cell = floor(d * scale);
    float h = hash(cell);
    if (h < 1.0 - amount) return 0.0;
    vec3 local = fract(d * scale) - 0.5;
    float twinkle = 0.7 + 0.3 * sin(time * 3.0 + h * 900.0);
    return smoothstep(0.32, 0.0, length(local)) * twinkle;
}

void main() {
    ivec2 p = ivec2(gl_FragCoord.xy);
    if (texelFetch(DepthSampler, p, 0).r < 1.0) discard;
    vec2 ndc = gl_FragCoord.xy / vec2(textureSize(DepthSampler, 0)) * 2.0 - 1.0;
    vec3 d = normalize(Forward.xyz + Right.xyz * ndc.x * Forward.w * Right.w + Up.xyz * ndc.y * Forward.w);
    float t = Up.w;
    int mode = int(Look.x);
    float h = clamp(d.y, 0.0, 1.0);
    vec3 col;
    if (mode == 0) { // aurora
        col = mix(vec3(0.04, 0.11, 0.19), vec3(0.01, 0.01, 0.05), h);
        col += vec3(stars(d, 130.0, 0.025, t));
        if (d.y > 0.02) {
            vec2 q = d.xz / (d.y + 0.35);
            for (int i = 0; i < 3; i++) {
                float fi = float(i);
                float wave = fbm(vec3(q * 0.9 + vec2(fi * 3.1, t * 0.05), t * 0.04));
                float band = exp(-pow((q.y + 0.9 * sin(q.x * 1.3 + t * 0.18 + fi * 2.0) + wave * 2.2 - 1.2 - fi * 0.9) * 2.4, 2.0));
                float rays = 0.45 + 0.75 * noise(vec3(q.x * 14.0, t * 0.7, fi * 7.0));
                vec3 tint = mix(vec3(0.15, 1.0, 0.55), vec3(0.55, 0.25, 0.95), clamp(fi * 0.4 + h * 0.8, 0.0, 1.0));
                col += tint * band * rays * smoothstep(0.02, 0.25, d.y) * 0.75;
            }
        }
    } else if (mode == 1) { // galaxy
        col = vec3(0.008, 0.008, 0.025);
        float a = t * 0.01;
        vec3 r = vec3(d.x * cos(a) - d.z * sin(a), d.y, d.x * sin(a) + d.z * cos(a));
        vec3 n = normalize(vec3(0.35, 0.75, 0.55));
        float plane = exp(-pow(dot(r, n) * 3.4, 2.0));
        float cloud = fbm(r * 4.0);
        float dust = fbm(r * 9.0 + 3.0);
        col += mix(vec3(0.25, 0.18, 0.55), vec3(1.0, 0.78, 0.62), pow(cloud, 2.0)) * plane * cloud * 1.35;
        col *= 1.0 - plane * smoothstep(0.48, 0.68, dust) * 0.7;
        col += vec3(stars(r, 90.0, 0.02, t)) + vec3(0.8, 0.85, 1.0) * stars(r, 220.0, 0.03 + plane * 0.12, t) * 0.8;
    } else if (mode == 2) { // nebula
        vec3 q = d * 2.2 + vec3(t * 0.012, 0.0, t * 0.008);
        float a = fbm(q), b = fbm(q * 1.7 + a * 2.0);
        col = vec3(0.015, 0.01, 0.04);
        col += vec3(0.85, 0.12, 0.55) * pow(a, 3.0) * 1.9;
        col += vec3(0.08, 0.55, 0.95) * pow(b, 3.0) * 1.8;
        col += vec3(stars(d, 150.0, 0.03, t));
    } else if (mode == 3) { // sunset
        col = mix(vec3(1.0, 0.48, 0.22), vec3(0.78, 0.25, 0.48), smoothstep(0.0, 0.18, h));
        col = mix(col, vec3(0.13, 0.11, 0.34), smoothstep(0.15, 0.7, h));
        vec3 sun = normalize(vec3(-1.0, 0.09, 0.0));
        float s = max(dot(d, sun), 0.0);
        col += vec3(1.0, 0.75, 0.35) * pow(s, 8.0) * 0.45 + vec3(1.0, 0.92, 0.7) * smoothstep(0.9975, 0.9985, s);
        float streak = fbm(vec3(d.x * 2.5 + t * 0.02, d.y * 16.0, d.z * 2.5));
        col = mix(col, vec3(1.0, 0.62, 0.55), smoothstep(0.52, 0.75, streak) * (1.0 - smoothstep(0.05, 0.45, h)) * 0.75);
    } else { // starry night with shooting stars
        col = mix(vec3(0.05, 0.09, 0.2), vec3(0.005, 0.01, 0.04), h);
        col += vec3(stars(d, 70.0, 0.02, t)) + vec3(0.75, 0.82, 1.0) * stars(d, 160.0, 0.035, t * 1.7);
        float slot = floor(t * 0.5), age = fract(t * 0.5);
        vec3 from = normalize(vec3(hash(vec3(slot, 1.0, 2.0)) - 0.5, 0.45 + 0.4 * hash(vec3(slot, 3.0, 4.0)), hash(vec3(slot, 5.0, 6.0)) - 0.5));
        vec3 move = normalize(cross(from, vec3(0.2, 1.0, 0.3)));
        vec3 head = from + move * age * 0.6;
        float along = clamp(dot(d - head, -move), 0.0, 0.14);
        float dist = length(d - (head - move * along));
        col += vec3(0.9, 0.95, 1.0) * smoothstep(0.004, 0.0, dist) * (1.0 - along / 0.14) * sin(age * 3.14159);
    }
    fragColor = vec4(col * Look.y, 1.0);
}

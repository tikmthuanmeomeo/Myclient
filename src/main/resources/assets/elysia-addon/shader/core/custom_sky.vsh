#version 330
#extension GL_ARB_separate_shader_objects : require

layout (location = 0) in vec3 Position;
layout (location = 1) in vec2 UV0;
layout (location = 2) in vec4 Color;

layout (std140) uniform MeshData {
    mat4 u_Proj;
    mat4 u_ModelView;
};

layout (location = 0) out vec3 v_Dir;
layout (location = 1) out vec4 v_Color;

void main() {
    v_Dir = Position;
    v_Color = Color;
    vec3 viewDir = mat3(u_ModelView) * Position;
    vec4 clip = u_Proj * vec4(viewDir, 1.0);
    // Depth clamped right at the far sky plane (0.99995 <= 1.0) so it passes LEQUAL behind all world terrain
    gl_Position = vec4(clip.xy, clip.w * 0.99995, clip.w);
}

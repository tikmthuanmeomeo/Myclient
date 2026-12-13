package com.elysiaaddon.addon.render.shader;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.HashMap;
import java.util.Map;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL20;

public class Shader {
    private final int programId;
    private final String vertexPath;
    private final String fragmentPath;
    private final Map<String, Integer> uniformLocations = new HashMap<String, Integer>();

    public Shader(String category, String name) {
        this.vertexPath = "/assets/elysia-addon/shaders/" + category + "/" + name + ".vsh";
        this.fragmentPath = "/assets/elysia-addon/shaders/" + category + "/" + name + ".fsh";
        int vertShader = this.createShader(this.vertexPath, 35633);
        int fragShader = this.createShader(this.fragmentPath, 35632);
        this.programId = GL20.glCreateProgram();
        GL20.glAttachShader((int)this.programId, (int)vertShader);
        GL20.glAttachShader((int)this.programId, (int)fragShader);
        GL20.glLinkProgram((int)this.programId);
        if (GL20.glGetProgrami((int)this.programId, (int)35714) == 0) {
            throw new RuntimeException("Failed to link shader program: " + GL20.glGetProgramInfoLog((int)this.programId));
        }
        GL20.glDeleteShader((int)vertShader);
        GL20.glDeleteShader((int)fragShader);
    }

    private int createShader(String path, int type) {
        try {
            String source = this.readShaderFile(path);
            int shader = GL20.glCreateShader((int)type);
            GL20.glShaderSource((int)shader, (CharSequence)source);
            GL20.glCompileShader((int)shader);
            if (GL20.glGetShaderi((int)shader, (int)35713) == 0) {
                throw new RuntimeException("Failed to compile shader: " + path + "\n" + GL20.glGetShaderInfoLog((int)shader));
            }
            return shader;
        }
        catch (IOException e) {
            throw new RuntimeException("Failed to load shader: " + path, e);
        }
    }

    private String readShaderFile(String path) throws IOException {
        InputStream stream = Shader.class.getResourceAsStream(path);
        if (stream == null) {
            throw new IOException("Shader file not found: " + path);
        }
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream));){
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append("\n");
            }
        }
        return sb.toString();
    }

    public void bind() {
        GL20.glUseProgram((int)this.programId);
    }

    public void unbind() {
        GL20.glUseProgram((int)0);
    }

    public int getProgramId() {
        return this.programId;
    }

    private int location(String name) {
        Integer loc = this.uniformLocations.get(name);
        if (loc != null) {
            return loc;
        }
        int found = GL20.glGetUniformLocation((int)this.programId, (CharSequence)name);
        this.uniformLocations.put(name, found);
        return found;
    }

    public void setUniform1i(String name, int v) {
        int loc = this.location(name);
        if (loc != -1) {
            GL20.glUniform1i((int)loc, (int)v);
        }
    }

    public void setUniformBool(String name, boolean v) {
        this.setUniform1i(name, v ? 1 : 0);
    }

    public void setUniform1f(String name, float v) {
        int loc = this.location(name);
        if (loc != -1) {
            GL20.glUniform1f((int)loc, (float)v);
        }
    }

    public void setUniform2f(String name, float x, float y) {
        int loc = this.location(name);
        if (loc != -1) {
            GL20.glUniform2f((int)loc, (float)x, (float)y);
        }
    }

    public void setUniform2f(String name, Vector2f vec) {
        this.setUniform2f(name, vec.x, vec.y);
    }

    public void setUniform3f(String name, float x, float y, float z) {
        int loc = this.location(name);
        if (loc != -1) {
            GL20.glUniform3f((int)loc, (float)x, (float)y, (float)z);
        }
    }

    public void setUniform3f(String name, Vector3f vec) {
        this.setUniform3f(name, vec.x, vec.y, vec.z);
    }

    public void setUniform4f(String name, float x, float y, float z, float w) {
        int loc = this.location(name);
        if (loc != -1) {
            GL20.glUniform4f((int)loc, (float)x, (float)y, (float)z, (float)w);
        }
    }

    public void setUniform4fv(String name, float[] values) {
        int loc = this.location(name);
        if (loc == -1) {
            loc = this.location(name + "[0]");
        }
        if (loc != -1) {
            GL20.glUniform4fv((int)loc, (float[])values);
        }
    }

    public void setUniformMatrix4f(String name, float[] mat) {
        int loc = this.location(name);
        if (loc != -1) {
            GL20.glUniformMatrix4fv((int)loc, (boolean)false, (float[])mat);
        }
    }
}


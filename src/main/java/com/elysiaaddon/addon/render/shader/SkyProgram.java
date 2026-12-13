package com.elysiaaddon.addon.render.shader;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import org.lwjgl.opengl.GL20;

public final class SkyProgram {
    private static final String DIR = "/assets/elysia-addon/shaders/sky/";
    final int value;
    private final Map<String, Integer> locations = new HashMap<String, Integer>();

    private SkyProgram(int value) {
        this.value = value;
    }

    public static SkyProgram preset(String text) throws IOException {
        String frag = "#version 330 core\n" + SkyProgram.read("common.glsl") + "\n" + SkyProgram.read(text + ".fsh");
        return SkyProgram.link(SkyProgram.read("sky.vsh"), frag, text);
    }

    public static SkyProgram upscale() throws IOException {
        return SkyProgram.link(SkyProgram.read("upscale.vsh"), SkyProgram.read("upscale.fsh"), "upscale");
    }

    private static SkyProgram link(String vertSrc, String fragSrc, String name) {
        int frag;
        int vert = SkyProgram.compile(35633, vertSrc, name + ".vsh");
        try {
            frag = SkyProgram.compile(35632, fragSrc, name + ".fsh");
        }
        catch (RuntimeException e) {
            GL20.glDeleteShader((int)vert);
            throw e;
        }
        int prog = GL20.glCreateProgram();
        GL20.glAttachShader((int)prog, (int)vert);
        GL20.glAttachShader((int)prog, (int)frag);
        GL20.glBindAttribLocation((int)prog, (int)0, (CharSequence)"Position");
        GL20.glLinkProgram((int)prog);
        GL20.glDetachShader((int)prog, (int)vert);
        GL20.glDetachShader((int)prog, (int)frag);
        GL20.glDeleteShader((int)vert);
        GL20.glDeleteShader((int)frag);
        if (GL20.glGetProgrami((int)prog, (int)35714) == 0) {
            String log = GL20.glGetProgramInfoLog((int)prog);
            GL20.glDeleteProgram((int)prog);
            throw new RuntimeException("link failed (" + name + "): " + log);
        }
        return new SkyProgram(prog);
    }

    private static int compile(int type, String src, String name) {
        int shader = GL20.glCreateShader((int)type);
        GL20.glShaderSource((int)shader, (CharSequence)src);
        GL20.glCompileShader((int)shader);
        if (GL20.glGetShaderi((int)shader, (int)35713) == 0) {
            String log = GL20.glGetShaderInfoLog((int)shader);
            GL20.glDeleteShader((int)shader);
            throw new RuntimeException("compile failed (" + name + "): " + log);
        }
        return shader;
    }

    private static String read(String fileName) throws IOException {
        try (InputStream stream = SkyProgram.class.getResourceAsStream(DIR + fileName);){
            if (stream == null) {
                throw new IOException("missing shader /assets/elysia-addon/shaders/sky/" + fileName);
            }
            String string = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            return string;
        }
    }

    int loc(String name) {
        Integer loc = this.locations.get(name);
        if (loc == null) {
            loc = GL20.glGetUniformLocation((int)this.value, (CharSequence)name);
            this.locations.put(name, loc);
        }
        return loc;
    }

    public void set1i(String name, int v) {
        int loc = this.loc(name);
        if (loc >= 0) {
            GL20.glUniform1i((int)loc, (int)v);
        }
    }

    public void set1f(String name, float v) {
        int loc = this.loc(name);
        if (loc >= 0) {
            GL20.glUniform1f((int)loc, (float)v);
        }
    }

    public void set3f(String name, float x, float y, float z) {
        int loc = this.loc(name);
        if (loc >= 0) {
            GL20.glUniform3f((int)loc, (float)x, (float)y, (float)z);
        }
    }

    public void setMat3(String name, float[] mat) {
        int loc = this.loc(name);
        if (loc >= 0) {
            GL20.glUniformMatrix3fv((int)loc, (boolean)false, (float[])mat);
        }
    }

    public void setMat4(String name, float[] mat) {
        int loc = this.loc(name);
        if (loc >= 0) {
            GL20.glUniformMatrix4fv((int)loc, (boolean)false, (float[])mat);
        }
    }

    public void delete() {
        GL20.glDeleteProgram((int)this.value);
    }
}


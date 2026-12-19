package dev.zenoware;

import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

public final class KeybindNames {
    public static final int INT_VALUE = -1;
    private static final int INT_VALUE2 = 1;
    private static final int INT_VALUE3 = 8;

    public static boolean isMouseBinding(int i) {
        return i >= 1 && i < 9;
    }

    public static boolean isKeyboardBinding(int i2) {
        return i2 >= 32 && i2 <= 348;
    }

    public static boolean isBound(int i3) {
        return KeybindNames.isMouseBinding(i3) || KeybindNames.isKeyboardBinding(i3);
    }

    public static int fromMouseButton(int i4) {
        return i4 >= 0 && i4 < 8 ? 1 + i4 : -1;
    }

    public static int toMouseButton(int i5) {
        return KeybindNames.isMouseBinding(i5) ? i5 - 1 : -1;
    }

    public static boolean isExtraMouseButton(int i6) {
        return i6 >= 0 && i6 < 8;
    }

    public static boolean isPressed(long l, int i7) {
        if (l == 0L) {
            return false;
        }
        try {
            return KeybindNames.isMouseBinding(i7) ? GLFW.glfwGetMouseButton((long)l, (int)KeybindNames.toMouseButton(i7)) == 1 : KeybindNames.isKeyboardBinding(i7) && GLFW.glfwGetKey((long)l, (int)i7) == 1;
        }
        catch (Throwable ignored) {
            return false;
        }
    }

    public static String mouseName(int i8) {
        int btn = KeybindNames.toMouseButton(i8);
        return switch (btn) {
            case 0 -> "M1";
            case 1 -> "M2";
            case 2 -> "M3";
            case 3 -> "M4";
            case 4 -> "M5";
            default -> "M" + (btn + 1);
        };
    }

    public static String nameOf(int i9) {
        if (KeybindNames.isMouseBinding(i9)) {
            return KeybindNames.mouseName(i9);
        }
        if (!KeybindNames.isKeyboardBinding(i9)) {
            return "Unbound";
        }
        try {
            return InputUtil.Type.KEYSYM.createFromCode(i9).getLocalizedText().getString();
        }
        catch (Throwable ignored) {
            return "Key " + i9;
        }
    }

    private KeybindNames() {
    }
}


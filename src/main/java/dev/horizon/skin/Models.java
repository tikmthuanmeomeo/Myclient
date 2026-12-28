package dev.horizon.skin;

/** The cosmetic shapes. Wings are built for the player's left side (+x) and mirrored for the right. */
final class Models {
    private static final int GOLD = 0xFFF2C14E, DARK = 0xFF17141A, RED = 0xFFD8222B, WHITE = 0xFFF7F7F5;

    static final Shape ANGEL_WING = angelWing(), DEMON_WING = demonWing(), SANTA = santa(), CROWN = crown(), KATANA = katana(),
        ANGEL_BODY = angelBody(), ANGEL_SMALL_WING = smallWing(), HALO = halo();

    private static Shape angelWing() {
        Shape s = new Shape();
        // long flight feathers hang from the outer bone, shorter ones from the inner
        for (int i = 0; i < 9; i++) {
            float t = i / 8f, x = 8 + 12 * t, y = -6.5f - 3.5f * t;
            s.blade(0.02f * i, i % 2 == 0 ? 0xFFF4F6FA : 0xFFE4E9F2, x, y, x + 1.5f + 5 * t, y + 15.5f - 6 * t, 3.6f);
        }
        for (int i = 0; i < 7; i++) {
            float t = i / 6f, x = 0.5f + 8.5f * t, y = -0.5f - 6 * t;
            s.blade(0.3f + 0.02f * i, i % 2 == 0 ? 0xFFEDF0F6 : 0xFFDCE2EE, x, y, x + 1 + 2 * t, y + 9 + 4 * t, 3.4f);
        }
        // small covering feathers over the bone
        for (int i = 0; i < 12; i++) {
            float t = i / 11f, x = 0.5f + 19 * t, y = -0.8f - 9 * t - (float) Math.sin(t * Math.PI) * 1.6f;
            s.blade(0.75f, WHITE, x, y - 0.6f, x + 1.6f, y + 4.6f, 3.2f);
        }
        s.blade(1.0f, WHITE, 0, 0, 9, -8, 2.6f).blade(1.0f, WHITE, 8, -7.6f, 21, -11, 2.2f);
        return s;
    }

    private static Shape demonWing() {
        Shape s = new Shape();
        int skin = 0xFF2A1116, deep = 0xFF1C0C10, bone = 0xFF0D0B0E;
        // membrane between the finger bones, scalloped along the lower edge
        float[][] tips = {{23, -6}, {19, 5}, {12, 9}, {5, 8}, {0.5f, 6}};
        for (int i = 0; i + 1 < tips.length; i++) {
            float ax = tips[i][0], ay = tips[i][1], bx = tips[i + 1][0], by = tips[i + 1][1];
            float mx = (ax + bx) / 2 * 0.86f + 9 * 0.14f, my = (ay + by) / 2 * 0.72f - 9 * 0.28f;
            s.plate(0.1f * i, 0.25f, i % 2 == 0 ? skin : deep, 9, -9, ax, ay, mx, my, bx, by);
        }
        s.plate(0.5f, 0.25f, deep, 0, 0, 9, -9, 0.5f, 6);
        for (int i = 0; i < 4; i++) s.blade(0.7f, bone, 9, -9, tips[i][0], tips[i][1], 1.7f);
        s.blade(0.9f, bone, -0.5f, 0.5f, 10, -9.8f, 2.8f);
        // claw on the elbow and red knuckle
        s.blade(1.0f, 0xFFCFC7BD, 9, -9.5f, 8, -14, 1.4f);
        s.box(8.2f, -9.8f, 0.6f, 10, -8, 1.6f, 0xFF7A1018);
        return s;
    }

    private static Shape santa() {
        Shape s = new Shape();
        // head top is y = -8
        s.ring(12, 0, -7.4f, 0, 5.1f, 0, -9.2f, 0, 5.0f, WHITE, false).ring(12, 0, -9.2f, 0, 5.0f, 0, -9.2f, 0, 4.2f, WHITE, false);
        s.ring(12, 0, -9.0f, 0, 4.5f, 0.6f, -11.8f, 0.3f, 3.4f, RED, false);
        s.ring(12, 0.6f, -11.8f, 0.3f, 3.4f, 2.2f, -13.8f, 0.8f, 2.2f, 0xFFC41D27, false);
        s.ring(12, 2.2f, -13.8f, 0.8f, 2.2f, 4.8f, -13.9f, 1.3f, 1.3f, RED, false);
        s.ring(12, 4.8f, -13.9f, 1.3f, 1.3f, 6.4f, -12.0f, 1.6f, 0.7f, 0xFFC41D27, false);
        s.ring(10, 6.6f, -13.1f, 1.6f, 0.2f, 6.6f, -12.2f, 1.6f, 1.5f, WHITE, false)
            .ring(10, 6.6f, -12.2f, 1.6f, 1.5f, 6.6f, -10.9f, 1.6f, 1.4f, WHITE, false)
            .ring(10, 6.6f, -10.9f, 1.6f, 1.4f, 6.6f, -10.2f, 1.6f, 0.2f, 0xFFE4E4E0, false);
        return s;
    }

    private static Shape crown() {
        Shape s = new Shape();
        int sides = 8;
        s.ring(sides, 0, -8.2f, 0, 4.9f, 0, -10.2f, 0, 5.1f, GOLD, false).ring(sides, 0, -8.2f, 0, 5.2f, 0, -8.8f, 0, 5.25f, 0xFFB9861F, false);
        for (int i = 0; i < sides; i++) {
            double a = Math.PI * 2 * (i + 0.5) / sides;
            float x = (float) Math.cos(a) * 4.7f, z = (float) Math.sin(a) * 4.7f;
            float tip = i % 2 == 0 ? -14.0f : -12.6f;
            s.ring(4, x, -10.1f, z, 1.5f, x * 1.06f, tip, z * 1.06f, 0.15f, GOLD, false);
            s.box(x * 1.06f - 0.5f, tip - 0.9f, z * 1.06f - 0.5f, x * 1.06f + 0.5f, tip + 0.1f, z * 1.06f + 0.5f, 0xFFFFF3C4, true);
            int gem = i % 2 == 0 ? 0xFFE0243A : 0xFF2E7BFF;
            s.box(x * 1.08f - 0.6f, -9.8f, z * 1.08f - 0.6f, x * 1.08f + 0.6f, -8.8f, z * 1.08f + 0.6f, gem, true);
        }
        return s;
    }

    /** Built upright: scabbard downwards, handle above the guard at y = 0. */
    private static Shape katana() {
        Shape s = new Shape();
        for (int i = 0; i < 9; i++) {
            // a gentle curve towards the tip
            float bow = i * i * 0.022f, y = i * 2.1f;
            s.box(-0.8f + bow, y, -0.45f, 0.8f + bow, y + 2.15f, 0.45f, DARK);
        }
        s.box(0.9f, 18.6f, -0.55f, 2.6f, 19.6f, 0.55f, GOLD);
        s.box(-1.0f, 3.0f, -0.6f, 1.0f, 3.9f, 0.6f, RED).box(-0.95f, 4.5f, -0.6f, 1.15f, 5.2f, 0.6f, RED);
        s.box(-1.7f, -0.7f, -1.1f, 1.7f, 0.1f, 1.1f, GOLD);
        s.box(-0.7f, -7.4f, -0.55f, 0.7f, -0.7f, 0.55f, 0xFF26202A);
        for (int i = 0; i < 4; i++) s.box(-0.75f, -6.6f + i * 1.6f, -0.62f, 0.75f, -5.9f + i * 1.6f, 0.62f, RED);
        s.box(-0.85f, -8.3f, -0.65f, 0.85f, -7.4f, 0.65f, GOLD);
        return s;
    }

    private static Shape angelBody() {
        Shape s = new Shape();
        int skin = 0xFFF6C9A4, hair = 0xFFF4C542, robe = 0xFFFDFDFB, shade = 0xFFE6E8F0;
        // head, hair and face
        s.box(-2.5f, -5, -2.5f, 2.5f, 0, 2.5f, skin);
        s.box(-2.8f, -5.6f, -2.8f, 2.8f, -4.0f, 2.8f, hair).box(-2.8f, -4.0f, -1.0f, -2.5f, -0.6f, 2.8f, hair)
            .box(2.5f, -4.0f, -1.0f, 2.8f, -0.6f, 2.8f, hair).box(-2.8f, -4.0f, 2.5f, 2.8f, 0.2f, 2.9f, hair);
        s.box(-1.6f, -2.8f, -2.62f, -0.7f, -1.7f, -2.5f, 0xFF2B3A67).box(0.7f, -2.8f, -2.62f, 1.6f, -1.7f, -2.5f, 0xFF2B3A67);
        s.box(-2.1f, -1.4f, -2.58f, -1.3f, -0.9f, -2.5f, 0xFFF29C9C).box(1.3f, -1.4f, -2.58f, 2.1f, -0.9f, -2.5f, 0xFFF29C9C);
        // robe widening downwards, sash, arms and feet
        s.ring(8, 0, 0, 0, 1.6f, 0, 5.6f, 0, 3.1f, robe, false).ring(8, 0, 5.6f, 0, 3.1f, 0, 6.2f, 0, 3.0f, GOLD, false);
        s.ring(8, 0, 2.2f, 0, 2.3f, 0, 2.9f, 0, 2.45f, GOLD, false);
        s.box(-2.9f, 0.7f, -0.7f, -1.7f, 3.6f, 0.7f, shade).box(1.7f, 0.7f, -0.7f, 2.9f, 3.6f, 0.7f, shade);
        s.box(-2.7f, 3.6f, -0.55f, -1.9f, 4.4f, 0.55f, skin).box(1.9f, 3.6f, -0.55f, 2.7f, 4.4f, 0.55f, skin);
        s.box(-1.4f, 6.0f, -0.6f, -0.4f, 7.2f, 0.6f, skin).box(0.4f, 6.0f, -0.6f, 1.4f, 7.2f, 0.6f, skin);
        return s;
    }

    private static Shape smallWing() {
        Shape s = new Shape();
        for (int i = 0; i < 5; i++) {
            float t = i / 4f;
            s.blade(0.02f * i, i % 2 == 0 ? WHITE : 0xFFE4E9F2, 0.5f + 4.5f * t, -0.5f - 2.5f * t, 2 + 6.5f * t, 5 - 5 * t, 2.2f);
        }
        s.blade(0.3f, WHITE, 0, 0, 6, -3.6f, 1.6f);
        return s;
    }

    private static Shape halo() {
        return new Shape().ring(14, 0, -7.6f, 0, 2.8f, 0, -8.2f, 0, 2.8f, 0xFFFFE27A, true)
            .ring(14, 0, -7.6f, 0, 2.0f, 0, -8.2f, 0, 2.0f, 0xFFFFD43B, true)
            .ring(14, 0, -8.2f, 0, 2.8f, 0, -8.2f, 0, 2.0f, 0xFFFFF0A8, true);
    }

    private Models() { }
}

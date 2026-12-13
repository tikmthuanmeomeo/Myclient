package com.elysiaaddon.addon.core;

import com.elysiaaddon.addon.core.color.SettingColor;
import com.elysiaaddon.addon.core.settings.BoolSetting;
import com.elysiaaddon.addon.core.settings.ColorSetting;
import com.elysiaaddon.addon.core.settings.DoubleSetting;
import com.elysiaaddon.addon.core.settings.EnumSetting;
import com.elysiaaddon.addon.core.settings.IntSetting;
import com.elysiaaddon.addon.core.settings.Setting;
import com.elysiaaddon.addon.core.settings.SettingGroup;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;

/** Lưu/đọc trạng thái module + setting vào config/elysia-client.json. */
public final class ConfigManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final List<Module> PENDING_ENABLE = new ArrayList<>();

    private ConfigManager() {}

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("elysia-client.json");
    }

    public static void save() {
        JsonObject root = new JsonObject();
        for (Module m : ModuleManager.get().all()) {
            JsonObject mo = new JsonObject();
            mo.addProperty("enabled", m.isActive() || PENDING_ENABLE.contains(m));
            JsonObject so = new JsonObject();
            for (SettingGroup g : m.settings.groups()) {
                for (Setting<?> s : g.all()) {
                    so.add(s.name, write(s));
                }
            }
            mo.add("settings", so);
            root.add(m.name, mo);
        }
        try {
            Files.writeString(file(), GSON.toJson(root));
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    /** Đọc config: setting áp dụng ngay, module bật sẽ được kích hoạt khi vào world (xem applyPending). */
    public static void load() {
        Path f = file();
        if (!Files.exists(f)) return;
        try {
            JsonObject root = JsonParser.parseString(Files.readString(f)).getAsJsonObject();
            for (Module m : ModuleManager.get().all()) {
                if (!root.has(m.name)) continue;
                JsonObject mo = root.getAsJsonObject(m.name);
                if (mo.has("settings")) {
                    JsonObject so = mo.getAsJsonObject("settings");
                    for (SettingGroup g : m.settings.groups()) {
                        for (Setting<?> s : g.all()) {
                            if (so.has(s.name)) {
                                try {
                                    read(s, so.get(s.name));
                                } catch (RuntimeException ignored) {
                                    // giá trị hỏng -> giữ mặc định
                                }
                            }
                        }
                    }
                }
                if (mo.has("enabled") && mo.get("enabled").getAsBoolean()) {
                    PENDING_ENABLE.add(m);
                }
            }
        } catch (IOException | RuntimeException e) {
            e.printStackTrace();
        }
    }

    /** Gọi mỗi tick: bật các module đã lưu khi đã vào world (tránh đụng GL lúc đang khởi động). */
    public static void applyPending() {
        if (PENDING_ENABLE.isEmpty() || !Utils.canUpdate()) return;
        for (Module m : new ArrayList<>(PENDING_ENABLE)) {
            m.setActive(true);
        }
        PENDING_ENABLE.clear();
    }

    private static JsonElement write(Setting<?> s) {
        if (s instanceof BoolSetting b) return GSON.toJsonTree(b.get());
        if (s instanceof IntSetting i) return GSON.toJsonTree(i.get());
        if (s instanceof DoubleSetting d) return GSON.toJsonTree(d.get());
        if (s instanceof EnumSetting<?> e) return GSON.toJsonTree(e.get().name());
        if (s instanceof ColorSetting c) {
            SettingColor v = c.get();
            JsonArray a = new JsonArray();
            a.add(v.r);
            a.add(v.g);
            a.add(v.b);
            a.add(v.a);
            return a;
        }
        return GSON.toJsonTree(String.valueOf(s.get()));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void read(Setting<?> s, JsonElement e) {
        if (s instanceof BoolSetting b) {
            b.set(e.getAsBoolean());
        } else if (s instanceof IntSetting i) {
            i.set(e.getAsInt());
        } else if (s instanceof DoubleSetting d) {
            d.set(e.getAsDouble());
        } else if (s instanceof EnumSetting en) {
            String name = e.getAsString();
            for (Object c : en.values) {
                if (((Enum) c).name().equals(name)) {
                    en.set((Enum) c);
                    return;
                }
            }
        } else if (s instanceof ColorSetting c) {
            JsonArray a = e.getAsJsonArray();
            c.set(new SettingColor(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt(), a.get(3).getAsInt()));
        }
    }
}

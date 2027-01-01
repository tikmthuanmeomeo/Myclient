package dev.horizon;

import dev.zenoware.Zenoware;
import dev.zenoware.module.BooleanSetting;
import dev.zenoware.module.ModeSetting;
import dev.zenoware.module.Module;
import dev.zenoware.module.NumberSetting;
import dev.zenoware.module.Setting;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;

public final class Config {
    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("horizon.properties");
    }

    private static boolean loaded;

    public static void save() {
        // never overwrite the file with defaults before it has been read
        if (!loaded) return;
        Properties p = new Properties();
        p.setProperty("theme.accentR", String.valueOf(Theme.accentR));
        p.setProperty("theme.accentG", String.valueOf(Theme.accentG));
        p.setProperty("theme.accentB", String.valueOf(Theme.accentB));
        p.setProperty("theme.bgR", String.valueOf(Theme.bgR));
        p.setProperty("theme.bgG", String.valueOf(Theme.bgG));
        p.setProperty("theme.bgB", String.valueOf(Theme.bgB));
        p.setProperty("theme.bgAlpha", String.valueOf(Theme.bgAlpha));
        p.setProperty("theme.rainbow", String.valueOf(Theme.rainbow));
        p.setProperty("theme.notifications", String.valueOf(Theme.notifications));
        for (Module m : Zenoware.getInstance().getModuleManager().all()) {
            p.setProperty(m.getName() + ".key", String.valueOf(m.getKeyBind()));
            p.setProperty(m.getName() + ".enabled", String.valueOf(m.isEnabled()));
            for (Setting<?> s : m.getSettings()) {
                p.setProperty(m.getName() + "." + s.getName(),
                    s instanceof dev.zenoware.module.ColorSetting colour ? colour.getValueAsString() : String.valueOf(s.getValue()));
            }
        }
        try (OutputStream out = Files.newOutputStream(path())) {
            p.store(out, "Horizon client");
        } catch (IOException ignored) {
        }
    }

    public static void load() {
        Properties p = new Properties();
        // the settings shipped with the client; the player's own file, once there is one, wins
        try (InputStream in = Config.class.getResourceAsStream("/horizon-defaults.properties")) {
            if (in != null) p.load(in);
        } catch (IOException ignored) {
        }
        Path file = path();
        if (Files.exists(file)) {
            try (InputStream in = Files.newInputStream(file)) {
                p.load(in);
            } catch (IOException e) {
                return;
            }
        }
        Theme.accentR = i(p, "theme.accentR", Theme.accentR);
        Theme.accentG = i(p, "theme.accentG", Theme.accentG);
        Theme.accentB = i(p, "theme.accentB", Theme.accentB);
        Theme.bgR = i(p, "theme.bgR", Theme.bgR);
        Theme.bgG = i(p, "theme.bgG", Theme.bgG);
        Theme.bgB = i(p, "theme.bgB", Theme.bgB);
        Theme.bgAlpha = i(p, "theme.bgAlpha", Theme.bgAlpha);
        Theme.rainbow = Boolean.parseBoolean(p.getProperty("theme.rainbow", "false"));
        Theme.notifications = Boolean.parseBoolean(p.getProperty("theme.notifications", "true"));
        for (Module m : Zenoware.getInstance().getModuleManager().all()) {
            m.setKeyBind(i(p, m.getName() + ".key", m.getKeyBind()));
            for (Setting<?> s : m.getSettings()) {
                String v = p.getProperty(m.getName() + "." + s.getName());
                if (v == null) continue;
                try {
                    if (s instanceof dev.zenoware.module.ColorSetting colour) colour.parse(v);
                    else if (s instanceof BooleanSetting b) b.setValue(Boolean.parseBoolean(v));
                    else if (s instanceof NumberSetting n) n.setClampedValue(Double.parseDouble(v));
                    else if (s instanceof ModeSetting mo && mo.acceptsValue(v)) mo.setValue(v);
                } catch (RuntimeException ignored) {
                }
            }
            if (Boolean.parseBoolean(p.getProperty(m.getName() + ".enabled", "false"))) {
                m.enable();
            }
        }
        loaded = true;
    }

    private static int i(Properties p, String key, int def) {
        try {
            return Integer.parseInt(p.getProperty(key, String.valueOf(def)));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private Config() { }
}

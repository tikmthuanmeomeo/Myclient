package com.elysiaaddon.addon.core.settings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class Settings {
    private final List<SettingGroup> groups = new ArrayList<>();
    private final SettingGroup defaultGroup = new SettingGroup("General");

    public Settings() {
        groups.add(defaultGroup);
    }

    public SettingGroup getDefaultGroup() {
        return defaultGroup;
    }

    public SettingGroup createGroup(String name) {
        SettingGroup g = new SettingGroup(name);
        groups.add(g);
        return g;
    }

    public List<SettingGroup> groups() {
        return Collections.unmodifiableList(groups);
    }
}

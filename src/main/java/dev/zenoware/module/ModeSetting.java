package dev.zenoware.module;

import dev.zenoware.module.Setting;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.item.ItemStack;
import net.minecraft.client.gui.DrawContext;
public class ModeSetting
extends Setting<String> {
    private List<String> strings;

    public ModeSetting(String text, String text2, String text3, String ... var4) {
        super(text, text2, text3);
        this.strings = List.of(var4);
    }

    public boolean acceptsValue(String text4) {
        return this.strings.contains(text4);
    }

    @Override
    public void setValue(String text5) {
        if (!this.strings.contains(text5)) {
            throw new IllegalArgumentException("Unknown mode: " + text5);
        }
        super.setValue(text5);
    }

    public void setVisibleModes(List<String> list) {
        ArrayList<String> list2 = new ArrayList<String>(list);
        if (!list2.contains(this.getValue())) {
            list2.add((String)this.getValue());
        }
        this.strings = List.copyOf(list2);
    }

    public List<String> getModes() {
        return this.strings;
    }

    public List<String> getVisibleModes() {
        return this.getModes();
    }

    public ItemStack getModeIcon(String text6) {
        return ItemStack.EMPTY;
    }

    public int drawModeIcon(DrawContext context, String text7, int i, int i2) {
        return 0;
    }

    public boolean isSearchable() {
        return false;
    }

    public String getModeLabel(String text8) {
        return text8;
    }

    public List<String> searchTerms(String text9) {
        String text10 = text9.strip().toLowerCase(Locale.ROOT).replace('_', ' ');
        if (text10.isEmpty()) {
            return this.getVisibleModes();
        }
        String[] texts = text10.split("\\s+");
        return this.getVisibleModes().stream().filter(arg -> {
            String text11 = (this.getModeLabel((String)arg) + " " + arg).toLowerCase(Locale.ROOT).replace('_', ' ');
            return Arrays.stream(texts).allMatch(text11::contains);
        }).sorted(Comparator.comparingInt(arg2 -> this.getModeLabel((String)arg2).toLowerCase(Locale.ROOT).replace('_', ' ').equals(text10) ? 0 : 1)).toList();
    }

    public void next() {
        List<String> list3 = this.getVisibleModes();
        int i3 = list3.indexOf(this.getValue());
        int i4 = (i3 + 1) % list3.size();
        this.setValue(list3.get(i4));
    }

    public void previous() {
        List<String> list4 = this.getVisibleModes();
        int i5 = list4.indexOf(this.getValue());
        int i6 = (i5 - 1 + list4.size()) % list4.size();
        this.setValue(list4.get(i6));
    }

    public boolean is(String text12) {
        return ((String)this.getValue()).equalsIgnoreCase(text12);
    }

    @Override
    public String getValueAsString() {
        return (String)this.getValue();
    }
}


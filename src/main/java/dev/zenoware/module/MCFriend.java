package dev.zenoware.module;

import dev.zenoware.ClientLog;
import dev.zenoware.module.Category;
import dev.zenoware.module.Module;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileAttribute;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.hit.HitResult;
import net.minecraft.text.Text;
import net.minecraft.util.hit.EntityHitResult;
import org.lwjgl.glfw.GLFW;

public class MCFriend
extends Module {
    private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("horizon/friends.txt");
    private final Set<String> stringSet = new HashSet<String>();
    private boolean x = false;

    public MCFriend() {
        super("MCFriend", "Add friends with middle click or in the ClickGUI", Category.PLAYER, -1);
        this.load();
    }

    @Override
    public void onTick() {
        if (this.isInGame()) {
            EntityHitResult entityHitResult;
            HitResult ItemStackParticleEffect;
            boolean i;
            long l = mc.getWindow().getHandle();
            boolean bl = i = GLFW.glfwGetMouseButton((long)l, (int)2) == 1;
            if (i && !this.x && MCFriend.mc.currentScreen == null && (ItemStackParticleEffect = MCFriend.mc.crosshairTarget) instanceof EntityHitResult && (ItemStackParticleEffect = (entityHitResult = (EntityHitResult)ItemStackParticleEffect).getEntity()) instanceof PlayerEntity) {
                PlayerEntity player2 = (PlayerEntity)ItemStackParticleEffect;
                String text2 = player2.getName().getString();
                if (this.stringSet.contains(text2)) {
                    this.remove(text2);
                    MCFriend.mc.player.sendMessage((Text)Text.literal((String)("\u00a78[\u00a7d\u00a7lHorizon\u00a78] \u00a7cRemoved friend: \u00a7f" + text2)), true);
                } else {
                    this.add(text2);
                    MCFriend.mc.player.sendMessage((Text)Text.literal((String)("\u00a78[\u00a7d\u00a7lHorizon\u00a78] \u00a7aAdded friend: \u00a7f" + text2)), true);
                }
            }
            this.x = i;
        }
    }

    public boolean contains(String text3) {
        String text4 = MCFriend.normalize(text3);
        return !text4.isEmpty() && this.stringSet.contains(text4);
    }

    public Set<String> getStringSet() {
        return this.stringSet;
    }

    public void add(String text5) {
        String text6 = MCFriend.normalize(text5);
        if (!text6.isEmpty() && this.stringSet.add(text6)) {
            this.save();
        }
    }

    public void remove(String text7) {
        String text8 = MCFriend.normalize(text7);
        if (!text8.isEmpty() && this.stringSet.remove(text8)) {
            this.save();
        }
    }

    public List<String> list() {
        ArrayList<String> list = new ArrayList<String>(this.stringSet);
        list.sort(Comparator.comparing(String::toLowerCase));
        return list;
    }

    private static String normalize(String text9) {
        return text9 == null ? "" : text9.trim();
    }

    private void load() {
        if (!Files.exists(PATH, new LinkOption[0])) {
            return;
        }
        try {
            for (String text10 : Files.readAllLines(PATH, StandardCharsets.UTF_8)) {
                String text11 = MCFriend.normalize(text10);
                if (text11.isEmpty() || text11.startsWith("#")) continue;
                this.stringSet.add(text11);
            }
        }
        catch (IOException e) {
            ClientLog.warn("Friends", "Could not read friends.txt: {}", e.toString());
        }
    }

    private void save() {
        try {
            Path path = PATH.getParent();
            if (path != null) {
                Files.createDirectories(path, new FileAttribute[0]);
            }
            Files.write(PATH, this.list(), StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        }
        catch (IOException e) {
            ClientLog.warn("Friends", "Could not save friends.txt: {}", e.toString());
        }
    }
}


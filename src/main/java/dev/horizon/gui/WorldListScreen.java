package dev.horizon.gui;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.world.CreateWorldScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.text.Text;
import net.minecraft.world.level.storage.LevelSummary;

/** Singleplayer worlds in a panel over the aurora. */
public class WorldListScreen extends AuroraListScreen {
    private List<LevelSummary> worlds = new ArrayList<>();
    private boolean loading = true;

    public WorldListScreen(Screen parent) {
        super(parent, "Singleplayer");
    }

    @Override
    protected void init() {
        loading = true;
        try {
            client.getLevelStorage().loadSummaries(client.getLevelStorage().getLevelList()).whenComplete((list, error) -> client.execute(() -> {
                loading = false;
                worlds = list == null ? new ArrayList<>() : new ArrayList<>(list);
                worlds.sort(Comparator.comparingLong(LevelSummary::getLastPlayed).reversed());
            }));
        } catch (Exception e) {
            loading = false;
        }
    }

    @Override protected int count() { return worlds.size(); }
    @Override protected String name(int i) { return worlds.get(i).getDisplayName(); }
    @Override protected Text detail(int i) { return worlds.get(i).getDetails(); }
    @Override protected String side(int i) {
        long t = worlds.get(i).getLastPlayed();
        return t <= 0 ? "" : new SimpleDateFormat("dd/MM/yyyy HH:mm").format(new Date(t));
    }
    @Override protected String emptyText() { return loading ? "Loading worlds..." : "No worlds yet. Press Create."; }
    @Override protected List<String> buttons() { return List.of("Play", "Create", "Manage"); }

    @Override
    protected void open(int i) {
        LevelSummary world = worlds.get(i);
        if (world.isUnavailable() || world.isLocked()) return;
        client.createIntegratedServerLoader().start(world.getName(), () -> client.setScreen(this));
    }

    @Override
    protected void press(int button) {
        if (button == 0) open(selected);
        else if (button == 1) CreateWorldScreen.show(client, () -> client.setScreen(this));
        // edit, delete and backups stay in the vanilla screen
        else client.setScreen(new SelectWorldScreen(this));
    }
}

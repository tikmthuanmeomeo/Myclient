package dev.horizon.gui;

import java.util.List;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.network.MultiplayerServerListPinger;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.option.ServerList;
import net.minecraft.network.NetworkingBackend;
import net.minecraft.text.Text;

/** Saved servers, with their message and player count, in a panel over the aurora. */
public class ServerListScreen extends AuroraListScreen {
    private final MultiplayerServerListPinger pinger = new MultiplayerServerListPinger();
    private ServerList servers;

    public ServerListScreen(Screen parent) {
        super(parent, "Multiplayer");
    }

    @Override
    protected void init() {
        servers = new ServerList(client);
        servers.loadFile();
        ping();
    }

    private void ping() {
        for (int i = 0; i < servers.size(); i++) {
            ServerInfo info = servers.get(i);
            info.label = Text.literal("Pinging...");
            info.playerCountLabel = Text.empty();
            Thread thread = new Thread(() -> {
                try {
                    pinger.add(info, () -> { }, () -> { }, NetworkingBackend.remote(client.options.shouldUseNativeTransport()));
                } catch (Exception e) {
                    client.execute(() -> info.label = Text.literal("Can't reach server"));
                }
            }, "Horizon server ping");
            thread.setDaemon(true);
            thread.start();
        }
    }

    @Override
    public void tick() {
        pinger.tick();
    }

    @Override
    public void removed() {
        pinger.cancel();
        super.removed();
    }

    @Override protected int count() { return servers == null ? 0 : servers.size(); }
    @Override protected String name(int i) { return servers.get(i).name; }
    @Override protected Text detail(int i) {
        Text label = servers.get(i).label;
        return label == null || label.getString().isEmpty() ? Text.literal(servers.get(i).address) : label;
    }
    @Override protected String side(int i) {
        Text players = servers.get(i).playerCountLabel;
        return players == null ? "" : players.getString();
    }
    @Override protected String emptyText() { return "No saved servers. Press Add / Edit."; }
    @Override protected List<String> buttons() { return List.of("Join", "Add / Edit", "Refresh"); }

    @Override
    protected void open(int i) {
        ServerInfo info = servers.get(i);
        ConnectScreen.connect(this, client, ServerAddress.parse(info.address), info, false, null);
    }

    @Override
    protected void press(int button) {
        if (button == 0) open(selected);
        // adding, editing and direct connect stay in the vanilla screen
        else if (button == 1) client.setScreen(new MultiplayerScreen(this));
        else {
            pinger.cancel();
            init();
        }
    }
}

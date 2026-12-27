package dev.horizon.gui;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.realms.gui.screen.RealmsMainScreen;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Style;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/** Horizon's main menu: an aurora sky, the buttons down the left side and a greeting under them. */
public class MainMenuScreen extends Screen {
    private static final Identifier AURORA = Identifier.of("horizon", "textures/aurora.png");
    private static final int IMAGE_W = 1280, IMAGE_H = 720;
    private static final Style TITLE = Style.EMPTY.withFont(new StyleSpriteSource.Font(Identifier.of("horizon", "logo")));
    private static final Style LABEL = Style.EMPTY.withFont(new StyleSpriteSource.Font(Identifier.of("horizon", "module")));
    private static final String[] BUTTONS = {"Singleplayer", "Multiplayer", "Minecraft Realms", "Options", "Quit Game"};
    private static final int BUTTON_W = 150, BUTTON_H = 22, GAP = 5, LEFT = 28;

    private final float[] hover = new float[BUTTONS.length];

    public MainMenuScreen() {
        super(Text.literal("Horizon"));
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    private int top() {
        int block = 30 + BUTTONS.length * (BUTTON_H + GAP) + 18;
        return Math.max(4, (height - block) / 2);
    }

    private int buttonY(int i) {
        return top() + 30 + i * (BUTTON_H + GAP);
    }

    private int buttonAt(double mx, double my) {
        for (int i = 0; i < BUTTONS.length; i++) {
            if (mx >= LEFT && mx < LEFT + BUTTON_W && my >= buttonY(i) && my < buttonY(i) + BUTTON_H) return i;
        }
        return -1;
    }

    @Override
    public void renderBackground(DrawContext ctx, int mx, int my, float delta) {
        drawAurora(ctx, width, height);
    }

    /** Fills the whole window with the aurora and crops what does not fit, keeping the picture's shape. */
    public static void drawAurora(DrawContext ctx, int width, int height) {
        float scale = Math.max(width / (float) IMAGE_W, height / (float) IMAGE_H);
        int regionW = Math.round(width / scale), regionH = Math.round(height / scale);
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, AURORA, 0, 0, (IMAGE_W - regionW) / 2f, (IMAGE_H - regionH) / 2f,
            width, height, regionW, regionH, IMAGE_W, IMAGE_H);
    }

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        // darken the side with the buttons so they stay readable
        for (int x = 0; x < 240; x += 4) {
            int a = (int) (150 * (1f - x / 240f));
            ctx.fill(x, 0, x + 4, height, a << 24);
        }
        ctx.drawText(textRenderer, Text.literal("Horizon").setStyle(TITLE), LEFT, top() + 2, 0xFFFFFFFF, false);
        int over = buttonAt(mx, my);
        for (int i = 0; i < BUTTONS.length; i++) {
            hover[i] += ((over == i ? 1f : 0f) - hover[i]) * 0.25f;
            int y = buttonY(i);
            Draw.rounded(ctx, LEFT, y, LEFT + BUTTON_W, y + BUTTON_H, 7, Draw.lerp(0xB0121E2A, 0xE0355A6C, hover[i]));
            ctx.drawText(textRenderer, Text.literal(BUTTONS[i]).setStyle(LABEL), LEFT + 10 + Math.round(hover[i] * 3), y + 7, 0xFFF4F4F0, false);
        }
        String hello = "Xin chào, " + client.getSession().getUsername();
        ctx.drawText(textRenderer, Text.literal(hello).setStyle(LABEL), LEFT + 2, buttonY(BUTTONS.length) + 6, 0xFFD8F5E8, true);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        int i = click.button() == 0 ? buttonAt(click.x(), click.y()) : -1;
        if (i < 0) return super.mouseClicked(click, doubled);
        client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK, 1.0f));
        switch (i) {
            case 0 -> client.setScreen(new WorldListScreen(this));
            case 1 -> client.setScreen(new ServerListScreen(this));
            case 2 -> client.setScreen(new RealmsMainScreen(this));
            case 3 -> client.setScreen(new OptionsScreen(this, client.options));
            default -> client.scheduleStop();
        }
        return true;
    }
}

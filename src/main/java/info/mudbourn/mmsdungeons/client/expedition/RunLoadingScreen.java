package info.mudbourn.mmsdungeons.client.expedition;

import info.mudbourn.mmsdungeons.expedition.Difficulties;
import info.mudbourn.mmsdungeons.net.RunLeavePayload;
import info.mudbourn.mmsdungeons.net.RunLoadingPayload;
import java.util.Locale;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.multiplayer.LevelLoadTracker;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

public final class RunLoadingScreen extends LevelLoadingScreen {

    private static final int BAR_WIDTH = 200;
    private static final int BAR_HEIGHT = 4;
    private static final int LINE_GAP = 8;
    private static final int BUTTON_WIDTH = 100;
    private static final int BUTTON_HEIGHT = 20;
    private static final int BUTTON_GAP = 40;
    private static final int TITLE_COLOR = 0xFFFFFFFF;
    private static final int STAGE_COLOR = 0xFFB0B0B0;
    private static final int TRACK_COLOR = 0xFF303030;
    private static final int BAR_COLOR = 0xFFD8A848;
    private static final float SMOOTHING = 0.2F;

    private Button leave;
    private float shown;

    RunLoadingScreen(LevelLoadTracker tracker) {
        super(
            tracker,
            Reason.OTHER
        );
    }

    private static Component text(
        String key,
        Object... values
    ) {
        return Component.translatable(
            "gui.mms_dungeons.expedition.loading." + key,
            values
        );
    }

    private static Component heading(RunLoadingPayload state) {
        return text(
            "title",
            Component.translatable("dungeon." + state.dungeon()),
            Difficulties.name(state.difficulty())
        );
    }

    private static Component stage(RunLoadingPayload state) {
        return text(state.stage().name().toLowerCase(Locale.ROOT));
    }

    @Override
    protected void init() {
        leave = addRenderableWidget(Button.builder(
            text("leave"),
            button -> ClientPlayNetworking.send(new RunLeavePayload())
        ).bounds(
            (width - BUTTON_WIDTH) / 2,
            height / 2 + BUTTON_GAP,
            BUTTON_WIDTH,
            BUTTON_HEIGHT
        ).build());
        leave.visible = !RunLoadingView.hasArrived();
    }

    @Override
    public void update(
        LevelLoadTracker tracker,
        Reason reason
    ) {
        super.update(
            tracker,
            Reason.OTHER
        );

        RunLoadingView.arrive();

        leave.visible = false;
    }

    @Override
    public void tick() {
        shown = Math.max(
            shown,
            Mth.lerp(
                SMOOTHING,
                shown,
                RunLoadingView.progress()
            )
        );

        super.tick();
    }

    @Override
    protected void updateNarratedWidget(NarrationElementOutput output) {
        RunLoadingPayload state = RunLoadingView.state();

        if (state != null) {
            output.add(
                NarratedElementType.TITLE,
                stage(state)
            );
        }
    }

    @Override
    public void extractRenderState(
        GuiGraphicsExtractor graphics,
        int mouseX,
        int mouseY,
        float delta
    ) {
        leave.extractRenderState(
            graphics,
            mouseX,
            mouseY,
            delta
        );

        RunLoadingPayload state = RunLoadingView.state();
        int center = width / 2;
        int left = center - BAR_WIDTH / 2;
        int top = height / 2;

        if (state != null) {
            graphics.centeredText(
                font,
                heading(state),
                center,
                top - 2 * (font.lineHeight + LINE_GAP),
                TITLE_COLOR
            );

            graphics.centeredText(
                font,
                stage(state),
                center,
                top - font.lineHeight - LINE_GAP,
                STAGE_COLOR
            );
        }

        graphics.fill(
            left,
            top,
            left + BAR_WIDTH,
            top + BAR_HEIGHT,
            TRACK_COLOR
        );

        graphics.fill(
            left,
            top,
            left + Math.round(BAR_WIDTH * shown),
            top + BAR_HEIGHT,
            BAR_COLOR
        );
    }
}

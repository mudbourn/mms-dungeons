package info.mudbourn.mmsdungeons.client.guild;

import info.mudbourn.mmsdungeons.guild.BountyType;
import info.mudbourn.mmsdungeons.guild.ExpeditionNames;
import info.mudbourn.mmsdungeons.net.OpenBoardPayload;
import info.mudbourn.mmsdungeons.net.PostBountyPayload;
import info.mudbourn.mmseconomy.economy.Currency;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

final class PostBountyScreen extends Screen {

    private static final int LABEL_COLOR = 0xFFAAAAAA;
    private static final int TITLE_Y = 44;
    private static final int DESCRIPTION_Y = 78;
    private static final int PROOF_Y = 112;
    private static final int NUMBERS_Y = 146;
    private static final int TYPE_Y = 174;
    private static final int SLOT_SIZE = 20;
    private static final int CHOOSE_WIDTH = 100;
    private static final int HALF_WIDTH = 118;

    private final Screen parent;
    private final boolean quest;
    private final List<OpenBoardPayload.Choice> dungeons;
    private EditBox titleBox;
    private EditBox descriptionBox;
    private EditBox countBox;
    private EditBox rewardBox;
    private ItemStack proof = ItemStack.EMPTY;
    private BountyType type = BountyType.SUBJUGATION;
    private int dungeonIndex;
    private int difficultyIndex;
    private String titleText = "";
    private String descriptionText = "";
    private String countText = "1";
    private String rewardText = "";

    PostBountyScreen(
        Screen parent,
        boolean quest,
        List<OpenBoardPayload.Choice> dungeons
    ) {
        super(Component.translatable(quest ? "gui.mms_dungeons.post_quest" : "gui.mms_dungeons.post_contract"));
        this.parent = parent;
        this.quest = quest;
        this.dungeons = dungeons;
    }

    @Override
    protected void init() {
        int left = width / 2 - 120;

        titleBox = field(
            left,
            TITLE_Y,
            240,
            40,
            titleText,
            "gui.mms_dungeons.field_title"
        );

        descriptionBox = field(
            left,
            DESCRIPTION_Y,
            240,
            200,
            descriptionText,
            "gui.mms_dungeons.field_description"
        );

        countBox = field(
            left,
            NUMBERS_Y,
            60,
            6,
            countText,
            "gui.mms_dungeons.field_count"
        );

        rewardBox = field(
            left + 80,
            NUMBERS_Y,
            100,
            12,
            rewardText,
            "gui.mms_dungeons.field_reward"
        );

        countBox.visible = !expedition();

        if (expedition()) {
            addGoalButtons(left);
        } else {
            addRenderableWidget(Button.builder(
                    Component.translatable("gui.mms_dungeons.choose_item"),
                    button -> chooseItem()
                )
                .bounds(
                    left + 240 - CHOOSE_WIDTH,
                    PROOF_Y,
                    CHOOSE_WIDTH,
                    20
                )
                .build());
        }

        addRenderableWidget(Button.builder(
                Component.translatable(
                    "gui.mms_dungeons.type",
                    type.label()
                ),
                button -> cycleType()
            )
            .bounds(
                left,
                TYPE_Y,
                240,
                20
            )
            .build());

        addRenderableWidget(Button.builder(
                Component.translatable("gui.mms_dungeons.post"),
                button -> submit()
            )
            .bounds(
                left,
                height - 52,
                HALF_WIDTH,
                20
            )
            .build());

        addRenderableWidget(Button.builder(
                Component.translatable("gui.mms_dungeons.cancel"),
                button -> onClose()
            )
            .bounds(
                left + 122,
                height - 52,
                HALF_WIDTH,
                20
            )
            .build());
    }

    private void addGoalButtons(int left) {
        Button dungeonButton = addRenderableWidget(Button.builder(
                Component.translatable(
                    "gui.mms_dungeons.dungeon",
                    ExpeditionNames.dungeon(dungeon())
                ),
                button -> cycleDungeon()
            )
            .bounds(
                left,
                PROOF_Y,
                HALF_WIDTH,
                20
            )
            .build());

        Button difficultyButton = addRenderableWidget(Button.builder(
                Component.translatable(
                    "gui.mms_dungeons.difficulty",
                    ExpeditionNames.difficulty(difficulty())
                ),
                button -> cycleDifficulty()
            )
            .bounds(
                left + 122,
                PROOF_Y,
                HALF_WIDTH,
                20
            )
            .build());

        dungeonButton.active = !dungeons.isEmpty();
        difficultyButton.active = !difficulty().isEmpty();
    }

    private EditBox field(
        int x,
        int y,
        int w,
        int max,
        String text,
        String label
    ) {
        EditBox box = new EditBox(
            font,
            x,
            y,
            w,
            20,
            Component.translatable(label)
        );
        box.setMaxLength(max);
        box.setValue(text);

        return addRenderableWidget(box);
    }

    private boolean expedition() {
        return type == BountyType.EXPEDITION;
    }

    private String dungeon() {
        return dungeons.isEmpty() ? "" : dungeons.get(dungeonIndex).dungeon();
    }

    private String difficulty() {
        if (dungeons.isEmpty() || dungeons.get(dungeonIndex).difficulties().isEmpty()) {
            return "";
        }

        return dungeons.get(dungeonIndex).difficulties().get(difficultyIndex);
    }

    private void cycleType() {
        do {
            type = BountyType.values()[(type.ordinal() + 1) % BountyType.values().length];
        } while (!quest && expedition());

        refresh();
    }

    private void cycleDungeon() {
        dungeonIndex = (dungeonIndex + 1) % dungeons.size();
        difficultyIndex = 0;

        refresh();
    }

    private void cycleDifficulty() {
        difficultyIndex = (difficultyIndex + 1) % dungeons.get(dungeonIndex).difficulties().size();

        refresh();
    }

    private void refresh() {
        remember();
        rebuildWidgets();
    }

    private void chooseItem() {
        remember();

        minecraft.setScreenAndShow(new ItemSelectionScreen(
            this,
            stack -> proof = stack
        ));
    }

    private void remember() {
        titleText = titleBox.getValue();
        descriptionText = descriptionBox.getValue();
        countText = countBox.getValue();
        rewardText = rewardBox.getValue();
    }

    private void submit() {
        remember();

        long pice = Currency.parse(rewardText);
        int amount;

        try {
            amount = Integer.parseInt(countText.trim());
        } catch (NumberFormatException e) {
            amount = 0;
        }

        boolean incomplete = expedition()
            ? difficulty().isEmpty()
            : proof.isEmpty() || amount < 1;

        if (incomplete || pice < 1) {
            minecraft.player.sendOverlayMessage(Component.translatable(expedition()
                ? "gui.mms_dungeons.form_incomplete_expedition"
                : "gui.mms_dungeons.form_incomplete"));

            return;
        }

        ClientPlayNetworking.send(new PostBountyPayload(
            titleText,
            descriptionText,
            expedition() ? ItemStack.EMPTY : proof,
            expedition() ? 0 : amount,
            pice,
            type,
            expedition() ? dungeon() : "",
            expedition() ? difficulty() : ""
        ));

        onClose();
    }

    @Override
    public void onClose() {
        minecraft.setScreenAndShow(parent);
    }

    @Override
    public void extractRenderState(
        GuiGraphicsExtractor graphics,
        int mouseX,
        int mouseY,
        float partialTick
    ) {
        super.extractRenderState(
            graphics,
            mouseX,
            mouseY,
            partialTick
        );

        int left = width / 2 - 120;

        graphics.centeredText(
            font,
            title,
            width / 2,
            12,
            0xFFFFFFFF
        );

        graphics.centeredText(
            font,
            Component.translatable(quest ? "gui.mms_dungeons.quest_note" : "gui.mms_dungeons.contract_note"),
            width / 2,
            24,
            0xFFAAAAAA
        );

        label(
            graphics,
            "gui.mms_dungeons.field_title",
            left,
            TITLE_Y
        );

        label(
            graphics,
            "gui.mms_dungeons.field_description",
            left,
            DESCRIPTION_Y
        );

        label(
            graphics,
            "gui.mms_dungeons.field_reward",
            left + 80,
            NUMBERS_Y
        );

        if (expedition()) {
            label(
                graphics,
                "gui.mms_dungeons.goal",
                left,
                PROOF_Y
            );

            return;
        }

        label(
            graphics,
            "gui.mms_dungeons.proof_item",
            left,
            PROOF_Y
        );

        label(
            graphics,
            "gui.mms_dungeons.field_count",
            left,
            NUMBERS_Y
        );

        slot(
            graphics,
            left,
            PROOF_Y
        );

        if (!proof.isEmpty()) {
            graphics.item(
                proof,
                left + 2,
                PROOF_Y + 2
            );

            graphics.text(
                font,
                Language.getInstance().getVisualOrder(font.substrByWidth(
                    proof.getHoverName(),
                    240 - CHOOSE_WIDTH - SLOT_SIZE - 10
                )),
                left + SLOT_SIZE + 6,
                PROOF_Y + 6,
                0xFFFFFFFF,
                true
            );
        }
    }

    private void label(
        GuiGraphicsExtractor graphics,
        String key,
        int x,
        int fieldY
    ) {
        graphics.text(
            font,
            Component.translatable(key),
            x,
            fieldY - 11,
            LABEL_COLOR,
            false
        );
    }

    private static void slot(
        GuiGraphicsExtractor graphics,
        int x,
        int y
    ) {
        graphics.fill(
            x,
            y,
            x + SLOT_SIZE,
            y + SLOT_SIZE,
            0xFFFFFFFF
        );

        graphics.fill(
            x,
            y,
            x + SLOT_SIZE - 1,
            y + SLOT_SIZE - 1,
            0xFF373737
        );

        graphics.fill(
            x + 1,
            y + 1,
            x + SLOT_SIZE - 1,
            y + SLOT_SIZE - 1,
            0xFF8B8B8B
        );
    }
}

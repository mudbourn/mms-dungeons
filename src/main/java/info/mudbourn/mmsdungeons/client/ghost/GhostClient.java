package info.mudbourn.mmsdungeons.client.ghost;

import com.mojang.blaze3d.platform.InputConstants;
import info.mudbourn.mmsdungeons.MmsDungeons;
import info.mudbourn.mmsdungeons.ghost.GhostView;
import info.mudbourn.mmsdungeons.ghost.Ghosts;
import info.mudbourn.mmsdungeons.net.GhostHelpPayload;
import info.mudbourn.mmsdungeons.net.GhostSyncPayload;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

public final class GhostClient {

    private static final int HUD_COLOR = 0xFFA8D8FF;
    private static final int HUD_BOTTOM = 40;

    private static KeyMapping soulLight;
    private static int heldSlot = -1;

    private GhostClient() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(
            GhostSyncPayload.TYPE,
            (payload, context) -> GhostView.update(
                payload.ghosts(),
                payload.glowing(),
                payload.charge(),
                payload.recharge()
            )
        );

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> GhostView.clear());

        soulLight = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.mms_dungeons.soul_light",
            InputConstants.KEY_G,
            KeyMapping.Category.register(MmsDungeons.id("ghost"))
        ));

        ClientTickEvents.START_CLIENT_TICK.register(GhostClient::tick);

        for (Identifier element : List.of(
            VanillaHudElements.HOTBAR,
            VanillaHudElements.ARMOR_BAR,
            VanillaHudElements.HEALTH_BAR,
            VanillaHudElements.FOOD_BAR,
            VanillaHudElements.AIR_BAR,
            VanillaHudElements.MOUNT_HEALTH,
            VanillaHudElements.INFO_BAR,
            VanillaHudElements.EXPERIENCE_LEVEL,
            VanillaHudElements.INFO_BAR_FOREGROUND,
            VanillaHudElements.HELD_ITEM_TOOLTIP
        )) {
            HudElementRegistry.replaceElement(
                element,
                GhostClient::hiddenForGhosts
            );
        }

        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CROSSHAIR,
            MmsDungeons.id("ghost_helps"),
            GhostClient::drawHelps
        );
    }

    private static HudElement hiddenForGhosts(HudElement element) {
        return (graphics, delta) -> {
            if (!isSelfGhost()) {
                element.extractRenderState(
                    graphics,
                    delta
                );
            }
        };
    }

    private static boolean isSelfGhost() {
        Minecraft minecraft = Minecraft.getInstance();

        return minecraft.player != null && Ghosts.isGhost(minecraft.player);
    }

    private static void tick(Minecraft client) {
        if (!isSelfGhost()) {
            heldSlot = -1;

            return;
        }

        if (heldSlot < 0) {
            heldSlot = client.player.getInventory().getSelectedSlot();
        }

        help(
            client.options.keyAttack,
            GhostHelpPayload.POINT_OUT
        );

        help(
            client.options.keyUse,
            GhostHelpPayload.CHILL
        );

        help(
            soulLight,
            GhostHelpPayload.SOUL_LIGHT
        );

        drain(client.options.keyDrop);
        drain(client.options.keyInventory);
        drain(client.options.keySwapOffhand);
        drain(client.options.keyPickItem);

        for (KeyMapping slot : client.options.keyHotbarSlots) {
            drain(slot);
        }

        client.player.getInventory().setSelectedSlot(heldSlot);
    }

    private static void help(
        KeyMapping key,
        int help
    ) {
        while (key.consumeClick()) {
            ClientPlayNetworking.send(new GhostHelpPayload(help));
        }
    }

    private static void drain(KeyMapping key) {
        while (key.consumeClick()) {
            key.setDown(false);
        }
    }

    private static void drawHelps(
        GuiGraphicsExtractor graphics,
        DeltaTracker delta
    ) {
        Minecraft minecraft = Minecraft.getInstance();

        if (!isSelfGhost() || minecraft.gui.hud.isHidden()) {
            return;
        }

        int percent = GhostView.chargePercent();
        Component charge = percent >= 100
            ? Component.translatable("gui.mms_dungeons.ghost.ready")
            : Component.literal(percent + "%");

        graphics.centeredText(
            minecraft.font,
            Component.translatable(
                "gui.mms_dungeons.ghost.hud",
                minecraft.options.keyAttack.getTranslatedKeyMessage(),
                minecraft.options.keyUse.getTranslatedKeyMessage(),
                soulLight.getTranslatedKeyMessage(),
                charge
            ),
            minecraft.getWindow().getGuiScaledWidth() / 2,
            minecraft.getWindow().getGuiScaledHeight() - HUD_BOTTOM,
            HUD_COLOR
        );
    }
}

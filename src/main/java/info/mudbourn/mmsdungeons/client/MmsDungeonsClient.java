package info.mudbourn.mmsdungeons.client;

import info.mudbourn.mmsdungeons.MmsDungeons;
import info.mudbourn.mmsdungeons.client.expedition.ExpeditionScreen;
import info.mudbourn.mmsdungeons.client.expedition.RunLoadingView;
import info.mudbourn.mmsdungeons.client.ghost.GhostClient;
import info.mudbourn.mmsdungeons.client.guild.GuildsClient;
import info.mudbourn.mmsdungeons.client.leaderboard.LeaderboardScreen;
import info.mudbourn.mmsdungeons.client.locator.LocatorClient;
import info.mudbourn.mmsdungeons.client.mobs.factions.FactionsClient;
import info.mudbourn.mmsdungeons.client.mobs.fangsnclaws.FangsNClawsClient;
import info.mudbourn.mmsdungeons.client.mobs.knightquest.KnightQuestClient;
import info.mudbourn.mmsdungeons.client.mobs.kobolds.KoboldsClient;
import info.mudbourn.mmsdungeons.client.mobs.luminous.LuminousClient;
import info.mudbourn.mmsdungeons.client.mobs.orpiment.OrpimentClient;
import info.mudbourn.mmsdungeons.config.FeaturesConfig;
import info.mudbourn.mmsdungeons.dungeon.DungeonBlocks;
import info.mudbourn.mmsdungeons.expedition.HealthCap;
import info.mudbourn.mmsdungeons.net.ExpeditionMenuPayload;
import info.mudbourn.mmsdungeons.net.PartyAlertPayload;
import info.mudbourn.mmsdungeons.net.PartySyncPayload;
import info.mudbourn.mmsdungeons.net.RegionNoticePayload;
import info.mudbourn.mmsdungeons.party.PartyView;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.event.Event;

public final class MmsDungeonsClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(PartySyncPayload.TYPE, (payload, context) ->
            context.client().execute(() -> PartyView.update(payload.members())));
        ClientPlayNetworking.registerGlobalReceiver(PartyAlertPayload.TYPE, (payload, context) ->
            context.client().execute(() -> PartyView.alert(
                payload.victim(),
                System.currentTimeMillis() + FeaturesConfig.get().alertSeconds * 1000L)));
        ClientPlayNetworking.registerGlobalReceiver(RegionNoticePayload.TYPE, (payload, context) ->
            context.client().execute(() -> RegionBanner.show(payload.title(), payload.color())));
        ClientPlayNetworking.registerGlobalReceiver(
            ExpeditionMenuPayload.TYPE,
            (payload, context) -> context.client().execute(() -> ExpeditionScreen.receive(
                context.client(),
                payload
            ))
        );

        BlockEntityRendererRegistry.register(DungeonBlocks.DUNGEON_PORTAL_ENTITY, context -> new DungeonPortalRenderer());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            PartyView.clear();
            RegionBanner.clear();
        });
        ClientLifecycleEvents.CLIENT_STARTED.addPhaseOrdering(
            Event.DEFAULT_PHASE,
            HealthCap.LATE_PHASE
        );
        ClientLifecycleEvents.CLIENT_STARTED.register(
            HealthCap.LATE_PHASE,
            client -> HealthCap.raise()
        );
        GhostClient.register();
        RunLoadingView.register();
        GuildsClient.register();
        LeaderboardScreen.register();
        LocatorClient.register();
        CasketClient.register();
        KoboldsClient.register();
        OrpimentClient.register();
        KnightQuestClient.register();
        LuminousClient.register();
        FangsNClawsClient.register();
        FactionsClient.register();

        HudElementRegistry.attachElementAfter(
            VanillaHudElements.HOTBAR,
            MmsDungeons.id("party_hud"),
            new PartyHudRenderer());
        HudElementRegistry.attachElementBefore(VanillaHudElements.TITLE_AND_SUBTITLE, MmsDungeons.id("region_banner"), new RegionBanner());
    }
}

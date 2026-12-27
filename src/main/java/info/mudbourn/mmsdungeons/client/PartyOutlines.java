package info.mudbourn.mmsdungeons.client;

import info.mudbourn.mmsdungeons.config.FeaturesConfig;
import info.mudbourn.mmsdungeons.ghost.GhostView;
import info.mudbourn.mmsdungeons.party.PartyView;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

public final class PartyOutlines {

    private static final int PARTY_COLOR = 0x55FFFF;
    private static final int POINTED_COLOR = 0xA8D8FF;

    private PartyOutlines() {
    }

    public static boolean outlined(Entity entity) {
        if (GhostView.isGlowing(entity.getId())) {
            return true;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (!(entity instanceof Player)
            || minecraft.player == null
            || entity == minecraft.player
            || GhostView.isGhost(entity.getUUID())) {
            return false;
        }

        double range = FeaturesConfig.get().outlineDistance;

        return PartyView.isMember(entity.getUUID()) && entity.distanceToSqr(minecraft.player) <= range * range;
    }

    public static int color(Entity entity) {
        return GhostView.isGlowing(entity.getId()) ? POINTED_COLOR : PARTY_COLOR;
    }
}

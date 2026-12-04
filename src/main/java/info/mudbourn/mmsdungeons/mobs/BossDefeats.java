package info.mudbourn.mmsdungeons.mobs;

import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

// Holds back mob AI tweaks' boss defeat message for a boss that did not fall to a player.
public final class BossDefeats {

    private static final Set<String> KEYS = Set.of(
        "mob-ai-tweaks.boss_defeated",
        "message.terraentity.boss_leave",
        "message.terraentity.boss_discard"
    );
    private static final ThreadLocal<Boolean> SILENT = ThreadLocal.withInitial(() -> false);

    private BossDefeats() {
    }

    public static boolean byPlayer(LivingEntity entity, Entity.RemovalReason reason) {
        return reason == Entity.RemovalReason.KILLED
            && (entity.getLastHurtByPlayer() != null || entity.getKillCredit() instanceof Player);
    }

    public static void silence(boolean silent) {
        SILENT.set(silent);
    }

    public static boolean silenced(Component message) {
        return SILENT.get() && message.getContents() instanceof TranslatableContents contents && KEYS.contains(contents.getKey());
    }
}

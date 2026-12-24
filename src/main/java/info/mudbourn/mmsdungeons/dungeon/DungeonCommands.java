package info.mudbourn.mmsdungeons.dungeon;

import java.util.Locale;
import java.util.Set;
import net.dungeonz.init.DimensionInit;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public final class DungeonCommands {

    private static final Component REFUSED = Component.literal("The dungeon swallows the command. It does not work down here.");
    private static final Set<String> BLOCKED = Set.of(
        "home",
        "back",
        "spawn",
        "rtp",
        "top",
        "warp",
        "bed",
        "tpa",
        "tpahere",
        "tpaccept",
        "tpr",
        "dimension",
        "jump",
        "player",
        "peek",
        "fly",
        "invuln",
        "god",
        "heal",
        "feed",
        "repair",
        "enderchest",
        "echest",
        "invsee",
        "near"
    );

    private DungeonCommands() {
    }

    public static boolean refuse(
        CommandSourceStack source,
        String root
    ) {
        ServerPlayer player = source.getPlayer();

        if (player == null || !inside(player)) {
            return false;
        }

        if (Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(source) || !BLOCKED.contains(root.toLowerCase(Locale.ROOT))) {
            return false;
        }

        source.sendFailure(REFUSED);

        return true;
    }

    private static boolean inside(ServerPlayer player) {
        return DungeonDimension.isDungeon(player.level()) || player.level().dimension() == DimensionInit.DUNGEON_WORLD;
    }
}

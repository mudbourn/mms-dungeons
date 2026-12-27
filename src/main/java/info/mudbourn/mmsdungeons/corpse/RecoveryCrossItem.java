package info.mudbourn.mmsdungeons.corpse;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import fr.factionbedrock.aerialhell.Registry.Worldgen.AerialHellDimensions;
import info.mudbourn.mmsdungeons.dungeon.DungeonDimension;
import java.util.List;
import java.util.UUID;
import net.dungeonz.init.DimensionInit;
import net.minecraft.core.BlockPos;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class RecoveryCrossItem extends Item {

    private static final String COMMAND = "recoverbody";
    private static final long MINUTE = 60_000L;
    private static final long HOUR = 60 * MINUTE;
    private static final long DAY = 24 * HOUR;
    private static final int GRID = 100;

    public RecoveryCrossItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(
        Level level,
        Player user,
        InteractionHand hand
    ) {
        if (level.isClientSide() || !(user instanceof ServerPlayer player)) {
            return InteractionResult.SUCCESS;
        }

        List<CorpseData.Corpse> corpses = Corpses.corpsesOf(player);

        if (corpses.isEmpty()) {
            player.sendSystemMessage(
                text("nothing"),
                true
            );

            return InteractionResult.FAIL;
        }

        if (corpses.size() == 1) {
            summon(
                player,
                corpses.get(0),
                player.getItemInHand(hand)
            );

            return InteractionResult.SUCCESS;
        }

        player.sendSystemMessage(text("choose"));

        for (CorpseData.Corpse corpse : corpses) {
            Style click = Style.EMPTY.withClickEvent(new ClickEvent.RunCommand("/" + COMMAND + " " + corpse.id));

            player.sendSystemMessage(text(
                "entry",
                place(corpse),
                ago(corpse.time)
            ).copy().withStyle(click));
        }

        return InteractionResult.SUCCESS;
    }

    static void registerCommand(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal(COMMAND)
            .then(Commands.argument(
                "body",
                StringArgumentType.word()
            ).executes(ctx -> {
                ServerPlayer player = ctx.getSource().getPlayerOrException();
                ItemStack cross = heldCross(player);
                UUID id = parse(StringArgumentType.getString(
                    ctx,
                    "body"
                ));
                CorpseData.Corpse corpse = id == null ? null : Corpses.corpse(
                    player,
                    id
                );

                if (cross == null) {
                    player.sendSystemMessage(
                        text("hold"),
                        true
                    );

                    return 0;
                }

                if (corpse == null || !player.getUUID().equals(corpse.owner)) {
                    player.sendSystemMessage(
                        text("gone"),
                        true
                    );

                    return 0;
                }

                summon(
                    player,
                    corpse,
                    cross
                );

                return 1;
            })));
    }

    private static void summon(
        ServerPlayer player,
        CorpseData.Corpse corpse,
        ItemStack cross
    ) {
        Corpses.summon(
            player,
            corpse
        );
        cross.consume(
            1,
            player
        );
        player.sendSystemMessage(
            text("called"),
            true
        );
    }

    private static ItemStack heldCross(ServerPlayer player) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);

            if (stack.is(Corpses.RECOVERY_CROSS)) {
                return stack;
            }
        }

        return null;
    }

    private static UUID parse(String text) {
        try {
            return UUID.fromString(text);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static Component text(
        String key,
        Object... values
    ) {
        return Component.translatable(
            "gui.mms_dungeons.death." + key,
            values
        );
    }

    private static Component place(CorpseData.Corpse corpse) {
        if (corpse.place instanceof Place.Adrift adrift) {
            return text(
                "place.adrift",
                adrift.region().regionName(),
                adrift.x(),
                adrift.z()
            );
        }

        if (corpse.place instanceof Place.Casket casket) {
            return casket.placed() && !casket.at().dimension().equals(DimensionInit.DUNGEON_WORLD)
                ? text(
                    "place.casket",
                    area(
                        casket.at().dimension(),
                        casket.at().pos()
                    ),
                    rounded(casket.at().pos().getX()),
                    rounded(casket.at().pos().getZ())
                )
                : text("place.carried");
        }

        Place.Lying lying = (Place.Lying) corpse.place;

        if (lying.dimension().equals(DimensionInit.DUNGEON_WORLD)) {
            return text("place.expedition");
        }

        boolean cavern = lying.dimension().equals(DungeonDimension.LEVEL);

        if (cavern && corpse.drifted) {
            return text(
                "place.drifted",
                DeathLevel.byDepth(lying.pos().getY()).regionName(),
                lying.pos().getX(),
                lying.pos().getZ()
            );
        }

        return text(
            "place.near",
            area(
                lying.dimension(),
                lying.pos()
            ),
            rounded(lying.pos().getX()),
            rounded(lying.pos().getZ())
        );
    }

    private static Component area(
        ResourceKey<Level> dimension,
        BlockPos pos
    ) {
        if (dimension.equals(DungeonDimension.LEVEL)) {
            return DeathLevel.byDepth(pos.getY()).regionName();
        }

        if (dimension.equals(AerialHellDimensions.AERIAL_HELL_DIMENSION)) {
            return text("region.aerial_hell");
        }

        return dimension.equals(Level.OVERWORLD) ? text("region.overworld") : text("region.elsewhere");
    }

    private static long rounded(int value) {
        return Math.round(value / (double) GRID) * GRID;
    }

    private static Component ago(long time) {
        long elapsed = Math.max(
            0L,
            System.currentTimeMillis() - time
        );

        if (elapsed < 2 * MINUTE) {
            return text("ago.moments");
        }

        if (elapsed < HOUR) {
            return text(
                "ago.minutes",
                elapsed / MINUTE
            );
        }

        if (elapsed < 2 * HOUR) {
            return text("ago.hour");
        }

        if (elapsed < 2 * DAY) {
            return text(
                "ago.hours",
                elapsed / HOUR
            );
        }

        return text(
            "ago.days",
            elapsed / DAY
        );
    }
}

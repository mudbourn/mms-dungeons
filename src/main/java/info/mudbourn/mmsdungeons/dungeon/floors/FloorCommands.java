package info.mudbourn.mmsdungeons.dungeon.floors;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.context.CommandContext;
import java.io.IOException;
import java.nio.file.Path;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;

// Dev-only /mmsdungeons floors build and report.
public final class FloorCommands {

    private FloorCommands() {
    }

    public static void register() {
        if (!FabricLoader.getInstance().isDevelopmentEnvironment()) {
            return;
        }
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> dispatcher.register(
            Commands.literal("mmsdungeons")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("floors")
                    .then(Commands.literal("build")
                        .then(Commands.argument("count", IntegerArgumentType.integer(1, 64))
                            .then(Commands.argument("tier", IntegerArgumentType.integer(1, 4))
                                .executes(ctx -> build(ctx, RandomSource.create().nextLong()))
                                .then(Commands.argument("seed", LongArgumentType.longArg())
                                    .executes(ctx -> build(ctx, LongArgumentType.getLong(ctx, "seed")))))))
                    .then(Commands.literal("report").executes(FloorCommands::report)))
        ));
    }

    private static int build(CommandContext<CommandSourceStack> ctx, long seed) {
        FloorBuilder.start(
            ctx.getSource(),
            IntegerArgumentType.getInteger(ctx, "count"),
            IntegerArgumentType.getInteger(ctx, "tier"),
            seed
        );
        return 1;
    }

    private static int report(CommandContext<CommandSourceStack> ctx) {
        try {
            Path file = FloorReport.write(ctx.getSource().getServer());
            ctx.getSource().sendSuccess(() -> Component.literal("Report written to " + file), false);
            return 1;
        } catch (IOException e) {
            ctx.getSource().sendFailure(Component.literal("Could not write the report: " + e.getMessage()));
            return 0;
        }
    }
}

package info.mudbourn.mmsdungeons.dungeon.rigs;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import java.io.IOException;
import java.nio.file.Path;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;

// The operator commands /mmsdungeons rigs build and report.
public final class RigCommands {

    private RigCommands() {
    }

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> {
            LiteralArgumentBuilder<CommandSourceStack> build = Commands.literal("build");
            for (RigLayer layer : RigLayer.values()) {
                build.then(Commands.literal(layer.id())
                    .then(Commands.argument("count", IntegerArgumentType.integer(1, 64))
                        .executes(ctx -> build(ctx, layer, RandomSource.create().nextLong()))
                        .then(Commands.argument("seed", LongArgumentType.longArg())
                            .executes(ctx -> build(ctx, layer, LongArgumentType.getLong(ctx, "seed"))))));
            }
            dispatcher.register(
                Commands.literal("mmsdungeons")
                    .requires(Commands.hasPermission(Commands.LEVEL_OWNERS))
                    .then(Commands.literal("rigs")
                        .then(build)
                        .then(Commands.literal("report").executes(RigCommands::report)))
            );
        });
    }

    private static int build(CommandContext<CommandSourceStack> ctx, RigLayer layer, long seed) {
        RigBuilder.start(ctx.getSource(), layer, IntegerArgumentType.getInteger(ctx, "count"), seed);
        return 1;
    }

    private static int report(CommandContext<CommandSourceStack> ctx) {
        try {
            Path file = RigReport.write(ctx.getSource().getServer());
            ctx.getSource().sendSuccess(() -> Component.literal("Report written to " + file), false);
            return 1;
        } catch (IOException e) {
            ctx.getSource().sendFailure(Component.literal("Could not write the report: " + e.getMessage()));
            return 0;
        }
    }
}

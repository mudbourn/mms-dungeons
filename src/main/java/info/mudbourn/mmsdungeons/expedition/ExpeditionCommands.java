package info.mudbourn.mmsdungeons.expedition;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Arrays;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.server.level.ServerPlayer;

final class ExpeditionCommands {

    private ExpeditionCommands() {
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("expedition")
            .then(Commands.literal("leave")
                .executes(ExpeditionCommands::leave))
            .then(Commands.literal("end")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.argument(
                    "player",
                    EntityArgument.player()
                )
                    .executes(ExpeditionCommands::end)))
            .then(Commands.literal("rank")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.argument(
                    "player",
                    EntityArgument.player()
                )
                    .then(rankArgument()))));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> rankArgument() {
        return Commands.argument(
            "rank",
            StringArgumentType.word()
        )
            .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                Arrays.stream(RunResult.Tier.values()).map(RunResult.Tier::name),
                builder
            ))
            .executes(ExpeditionCommands::rank);
    }

    private static int rank(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(
            ctx,
            "player"
        );
        String name = StringArgumentType.getString(
            ctx,
            "rank"
        );
        Optional<RunResult.Tier> tier = Arrays.stream(RunResult.Tier.values())
            .filter(each -> each.name().equalsIgnoreCase(name))
            .findFirst();

        if (tier.isEmpty()) {
            ctx.getSource().sendFailure(Expeditions.text("command.unknown_rank"));

            return 0;
        }

        GuildsmanRanks.set(
            ctx.getSource().getServer(),
            player.getUUID(),
            tier.get()
        );
        ctx.getSource().sendSuccess(
            () -> Expeditions.text(
                "rank.set",
                player.getDisplayName(),
                tier.get().label()
            ),
            true
        );

        return 1;
    }

    private static int leave(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        if (!Expeditions.leave(ctx.getSource().getPlayerOrException())) {
            ctx.getSource().sendFailure(Expeditions.text("command.not_in_one"));

            return 0;
        }

        return 1;
    }

    private static int end(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(
            ctx,
            "player"
        );

        if (!Expeditions.end(
            ctx.getSource().getServer(),
            player
        )) {
            ctx.getSource().sendFailure(Expeditions.text(
                "command.not_in_run",
                player.getDisplayName()
            ));

            return 0;
        }

        ctx.getSource().sendSuccess(
            () -> Expeditions.text(
                "command.ended",
                player.getDisplayName()
            ),
            true
        );

        return 1;
    }
}

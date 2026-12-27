package info.mudbourn.mmsdungeons.expedition;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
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
                    .executes(ExpeditionCommands::end))));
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

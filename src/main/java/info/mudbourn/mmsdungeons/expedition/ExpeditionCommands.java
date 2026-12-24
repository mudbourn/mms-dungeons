package info.mudbourn.mmsdungeons.expedition;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import info.mudbourn.mmsdungeons.guild.Guild;
import info.mudbourn.mmsdungeons.guild.GuildCommands;
import info.mudbourn.mmsdungeons.guild.Guilds;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

final class ExpeditionCommands {

    private ExpeditionCommands() {
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("expedition")
            .then(Commands.literal("leave")
                .executes(ExpeditionCommands::leave))
            .then(Commands.literal("end")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(GuildCommands.guildArgument("guild")
                    .executes(ExpeditionCommands::end))));
    }

    private static int leave(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        if (!Expeditions.leave(ctx.getSource().getPlayerOrException())) {
            ctx.getSource().sendFailure(Expeditions.text("command.not_in_one"));

            return 0;
        }

        return 1;
    }

    private static int end(CommandContext<CommandSourceStack> ctx) {
        String name = StringArgumentType.getString(
            ctx,
            "guild"
        );
        Guild guild = Guilds.data().byName(name);

        if (guild == null) {
            ctx.getSource().sendFailure(Expeditions.text(
                "command.no_guild",
                name
            ));

            return 0;
        }

        boolean ended = Expeditions.end(
            ctx.getSource().getServer(),
            guild
        );
        ctx.getSource().sendSuccess(
            () -> Expeditions.text(
                ended ? "command.ended" : "command.cooldown_cleared",
                guild.name
            ),
            true
        );

        return 1;
    }
}

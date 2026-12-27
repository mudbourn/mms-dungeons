package info.mudbourn.mmsdungeons.mixin.features;

import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.context.ParsedCommandNode;
import info.mudbourn.mmsdungeons.ghost.Ghosts;
import java.util.List;
import java.util.Set;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Commands.class)
public abstract class GhostCommandMixin {

    @Unique
    private static final Set<String> MMS_DUNGEONS$ALLOWED = Set.of(
        "balance",
        "expedition",
        "gc",
        "help",
        "list",
        "me",
        "msg",
        "party",
        "rules",
        "teammsg",
        "tell",
        "tm",
        "w"
    );

    @Inject(method = "performCommand", at = @At("HEAD"), cancellable = true)
    private void mmsDungeons$refuseGhosts(
        ParseResults<CommandSourceStack> parse,
        String command,
        CallbackInfo ci
    ) {
        CommandSourceStack source = parse.getContext().getSource();
        List<ParsedCommandNode<CommandSourceStack>> nodes = parse.getContext().getNodes();

        if (!(source.getEntity() instanceof ServerPlayer player)
            || !Ghosts.isGhost(player)
            || nodes.isEmpty()
            || Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(source)) {
            return;
        }

        String root = nodes.getFirst().getNode().getName();
        boolean chat = nodes.size() > 1 && nodes.get(1).getNode().getName().equals("chat");

        if (!MMS_DUNGEONS$ALLOWED.contains(root) && !(root.equals("guild") && chat)) {
            source.sendFailure(Component.translatable("gui.mms_dungeons.ghost.no_command"));

            ci.cancel();
        }
    }
}

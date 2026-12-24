package info.mudbourn.mmsdungeons.mixin.features;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import info.mudbourn.mmsdungeons.guild.GuildNames;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.ChatType;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChatType.class)
public abstract class ChatNameMixin {

    @ModifyReturnValue(
        method = "bind(Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/network/chat/ChatType$Bound;",
        at = @At("RETURN")
    )
    private static ChatType.Bound mmsDungeons$tagSpeaker(
        ChatType.Bound bound,
        ResourceKey<ChatType> type,
        Entity entity
    ) {
        return type == ChatType.CHAT ? mmsDungeons$tag(
            bound,
            entity
        ) : bound;
    }

    @ModifyReturnValue(
        method = "bind(Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/commands/CommandSourceStack;)Lnet/minecraft/network/chat/ChatType$Bound;",
        at = @At("RETURN")
    )
    private static ChatType.Bound mmsDungeons$tagEmote(
        ChatType.Bound bound,
        ResourceKey<ChatType> type,
        CommandSourceStack source
    ) {
        return type == ChatType.EMOTE_COMMAND ? mmsDungeons$tag(
            bound,
            source.getEntity()
        ) : bound;
    }

    @Unique
    private static ChatType.Bound mmsDungeons$tag(
        ChatType.Bound bound,
        Entity entity
    ) {
        return entity instanceof ServerPlayer player ? new ChatType.Bound(
            bound.chatType(),
            GuildNames.chat(
                player,
                bound.name()
            ),
            bound.targetName()
        ) : bound;
    }
}

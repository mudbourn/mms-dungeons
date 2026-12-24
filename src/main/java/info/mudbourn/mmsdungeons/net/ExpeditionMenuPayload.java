package info.mudbourn.mmsdungeons.net;

import info.mudbourn.mmsdungeons.MmsDungeons;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

public record ExpeditionMenuPayload(
    boolean open,
    Optional<Component> notice,
    Optional<Running> running,
    List<Entry> dungeons
) implements CustomPacketPayload {

    public static final Type<ExpeditionMenuPayload> TYPE = new Type<>(MmsDungeons.id("expedition_menu"));

    private static final StreamCodec<RegistryFriendlyByteBuf, Optional<Component>> REASON =
        ByteBufCodecs.optional(ComponentSerialization.TRUSTED_STREAM_CODEC);

    public static final StreamCodec<RegistryFriendlyByteBuf, ExpeditionMenuPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.BOOL,
        ExpeditionMenuPayload::open,
        REASON,
        ExpeditionMenuPayload::notice,
        ByteBufCodecs.optional(Running.CODEC),
        ExpeditionMenuPayload::running,
        Entry.CODEC.apply(ByteBufCodecs.list()),
        ExpeditionMenuPayload::dungeons,
        ExpeditionMenuPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public record Running(
        String dungeon,
        String difficulty,
        Optional<Component> joinProblem
    ) {

        private static final StreamCodec<RegistryFriendlyByteBuf, Running> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8,
            Running::dungeon,
            ByteBufCodecs.STRING_UTF8,
            Running::difficulty,
            REASON,
            Running::joinProblem,
            Running::new
        );
    }

    public record Entry(
        String dungeon,
        int minSize,
        int maxSize,
        int cooldownSeconds,
        List<Difficulty> difficulties
    ) {

        private static final StreamCodec<RegistryFriendlyByteBuf, Entry> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8,
            Entry::dungeon,
            ByteBufCodecs.VAR_INT,
            Entry::minSize,
            ByteBufCodecs.VAR_INT,
            Entry::maxSize,
            ByteBufCodecs.VAR_INT,
            Entry::cooldownSeconds,
            Difficulty.CODEC.apply(ByteBufCodecs.list()),
            Entry::difficulties,
            Entry::new
        );
    }

    public record Difficulty(
        String id,
        List<Required> required,
        List<ItemStack> loot,
        List<Member> members,
        Optional<Component> startProblem
    ) {

        private static final StreamCodec<RegistryFriendlyByteBuf, Difficulty> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8,
            Difficulty::id,
            Required.CODEC.apply(ByteBufCodecs.list()),
            Difficulty::required,
            ItemStack.OPTIONAL_LIST_STREAM_CODEC,
            Difficulty::loot,
            Member.CODEC.apply(ByteBufCodecs.list()),
            Difficulty::members,
            REASON,
            Difficulty::startProblem,
            Difficulty::new
        );
    }

    public record Required(
        ItemStack stack,
        int held
    ) {

        private static final StreamCodec<RegistryFriendlyByteBuf, Required> CODEC = StreamCodec.composite(
            ItemStack.OPTIONAL_STREAM_CODEC,
            Required::stack,
            ByteBufCodecs.VAR_INT,
            Required::held,
            Required::new
        );
    }

    public record Member(
        String name,
        Optional<Component> problem
    ) {

        private static final StreamCodec<RegistryFriendlyByteBuf, Member> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8,
            Member::name,
            REASON,
            Member::problem,
            Member::new
        );
    }
}

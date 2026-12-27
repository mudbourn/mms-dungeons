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
    boolean joinable,
    List<Difficulty> difficulties,
    List<Member> party,
    Aerial aerial,
    List<Opponent> opponents
) implements CustomPacketPayload {

    public static final Type<ExpeditionMenuPayload> TYPE = new Type<>(MmsDungeons.id("expedition_menu"));

    private static final StreamCodec<RegistryFriendlyByteBuf, Optional<Component>> REASON =
        ByteBufCodecs.optional(ComponentSerialization.TRUSTED_STREAM_CODEC);

    public static final StreamCodec<RegistryFriendlyByteBuf, ExpeditionMenuPayload> CODEC = StreamCodec.of(
        (buffer, payload) -> payload.write(buffer),
        ExpeditionMenuPayload::read
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private void write(RegistryFriendlyByteBuf buffer) {
        buffer.writeBoolean(open);

        REASON.encode(
            buffer,
            notice
        );

        buffer.writeBoolean(joinable);

        Difficulty.CODEC.apply(ByteBufCodecs.list()).encode(
            buffer,
            difficulties
        );

        Member.CODEC.apply(ByteBufCodecs.list()).encode(
            buffer,
            party
        );

        Aerial.CODEC.encode(
            buffer,
            aerial
        );

        Opponent.CODEC.apply(ByteBufCodecs.list()).encode(
            buffer,
            opponents
        );
    }

    private static ExpeditionMenuPayload read(RegistryFriendlyByteBuf buffer) {
        return new ExpeditionMenuPayload(
            buffer.readBoolean(),
            REASON.decode(buffer),
            buffer.readBoolean(),
            Difficulty.CODEC.apply(ByteBufCodecs.list()).decode(buffer),
            Member.CODEC.apply(ByteBufCodecs.list()).decode(buffer),
            Aerial.CODEC.decode(buffer),
            Opponent.CODEC.apply(ByteBufCodecs.list()).decode(buffer)
        );
    }

    public record Difficulty(
        String id,
        Optional<Component> locked,
        List<ItemStack> loot,
        int minSize,
        int maxSize,
        Optional<Component> startProblem
    ) {

        private static final StreamCodec<RegistryFriendlyByteBuf, Difficulty> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8,
            Difficulty::id,
            REASON,
            Difficulty::locked,
            ItemStack.OPTIONAL_LIST_STREAM_CODEC,
            Difficulty::loot,
            ByteBufCodecs.VAR_INT,
            Difficulty::minSize,
            ByteBufCodecs.VAR_INT,
            Difficulty::maxSize,
            REASON,
            Difficulty::startProblem,
            Difficulty::new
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

    public record Aerial(
        Optional<Component> locked,
        Optional<Component> problem,
        long regrowsAt,
        boolean firstTrip,
        List<Member> party
    ) {

        private static final StreamCodec<RegistryFriendlyByteBuf, Aerial> CODEC = StreamCodec.composite(
            REASON,
            Aerial::locked,
            REASON,
            Aerial::problem,
            ByteBufCodecs.VAR_LONG,
            Aerial::regrowsAt,
            ByteBufCodecs.BOOL,
            Aerial::firstTrip,
            Member.CODEC.apply(ByteBufCodecs.list()),
            Aerial::party,
            Aerial::new
        );
    }

    public record Opponent(
        Optional<Component> name,
        int count
    ) {

        private static final StreamCodec<RegistryFriendlyByteBuf, Opponent> CODEC = StreamCodec.composite(
            REASON,
            Opponent::name,
            ByteBufCodecs.VAR_INT,
            Opponent::count,
            Opponent::new
        );
    }
}

package info.mudbourn.mmsdungeons.net;

import java.util.List;
import java.util.Optional;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

public record BestiaryGroup(
    String name,
    List<Entry> entries
) {

    public static final String BOSSES = "bosses";
    public static final int KILLS_FOR_DROPS = 5;

    static final StreamCodec<RegistryFriendlyByteBuf, BestiaryGroup> CODEC = StreamCodec.composite(
        ByteBufCodecs.STRING_UTF8,
        BestiaryGroup::name,
        Entry.CODEC.apply(ByteBufCodecs.list()),
        BestiaryGroup::entries,
        BestiaryGroup::new
    );

    public boolean bosses() {
        return name.equals(BOSSES);
    }

    public long met() {
        return entries.stream()
            .filter(Entry::met)
            .count();
    }

    public record Entry(
        Identifier mob,
        boolean met,
        int kills,
        int health,
        int armor,
        Optional<List<ItemStack>> drops,
        List<Clear> clears
    ) {

        private static final StreamCodec<RegistryFriendlyByteBuf, Entry> CODEC = StreamCodec.composite(
            Identifier.STREAM_CODEC,
            Entry::mob,
            ByteBufCodecs.BOOL,
            Entry::met,
            ByteBufCodecs.VAR_INT,
            Entry::kills,
            ByteBufCodecs.VAR_INT,
            Entry::health,
            ByteBufCodecs.VAR_INT,
            Entry::armor,
            ByteBufCodecs.optional(ItemStack.OPTIONAL_LIST_STREAM_CODEC),
            Entry::drops,
            Clear.CODEC.apply(ByteBufCodecs.list()),
            Entry::clears,
            Entry::new
        );
    }

    public record Clear(
        String difficulty,
        int count,
        int fastest
    ) {

        private static final StreamCodec<RegistryFriendlyByteBuf, Clear> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8,
            Clear::difficulty,
            ByteBufCodecs.VAR_INT,
            Clear::count,
            ByteBufCodecs.VAR_INT,
            Clear::fastest,
            Clear::new
        );
    }
}

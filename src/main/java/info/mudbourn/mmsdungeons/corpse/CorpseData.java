package info.mudbourn.mmsdungeons.corpse;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import info.mudbourn.mmsdungeons.MmsDungeons;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

public final class CorpseData extends SavedData {

    private static final Codec<CorpseData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Corpse.CODEC.listOf().fieldOf("records").forGetter(data -> data.records)
    ).apply(
        instance,
        CorpseData::new
    ));

    private static final SavedDataType<CorpseData> TYPE = new SavedDataType<>(
        MmsDungeons.id("corpses"),
        CorpseData::new,
        CODEC,
        DataFixTypes.LEVEL
    );

    private final List<Corpse> records = new ArrayList<>();

    private CorpseData() {
    }

    private CorpseData(List<Corpse> loaded) {
        records.addAll(loaded);
    }

    static CorpseData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    void add(Corpse corpse) {
        records.add(corpse);
        setDirty();
    }

    List<Corpse> all() {
        return List.copyOf(records);
    }

    List<Corpse> of(UUID owner) {
        List<Corpse> found = new ArrayList<>();

        for (Corpse corpse : records) {
            if (owner.equals(corpse.owner)) {
                found.add(corpse);
            }
        }

        found.sort((a, b) -> Long.compare(
            b.time,
            a.time
        ));

        return found;
    }

    @Nullable Corpse byId(UUID id) {
        return records.stream()
            .filter(corpse -> corpse.id.equals(id))
            .findFirst()
            .orElse(null);
    }

    @Nullable Corpse byMarker(UUID marker) {
        return records.stream()
            .filter(corpse -> corpse.place instanceof Place.Lying lying && lying.marker().filter(marker::equals).isPresent())
            .findFirst()
            .orElse(null);
    }

    void remove(Corpse corpse) {
        if (records.remove(corpse)) {
            setDirty();
        }
    }

    public static final class Corpse {

        private static final Codec<Corpse> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("id").forGetter(corpse -> corpse.id),
            UUIDUtil.CODEC.fieldOf("owner").forGetter(corpse -> corpse.owner),
            ResolvableProfile.CODEC.fieldOf("profile").forGetter(corpse -> corpse.profile),
            ItemStack.CODEC.listOf().fieldOf("items").forGetter(corpse -> corpse.items),
            Codec.unboundedMap(
                Identifier.CODEC,
                Codec.INT
            ).fieldOf("brought").forGetter(corpse -> corpse.brought),
            DeathLevel.CODEC.fieldOf("level").forGetter(corpse -> corpse.level),
            ItemStack.OPTIONAL_CODEC.listOf().fieldOf("worn").forGetter(corpse -> corpse.worn),
            Codec.FLOAT.fieldOf("scale").forGetter(corpse -> corpse.scale),
            Codec.LONG.fieldOf("time").forGetter(corpse -> corpse.time),
            BlockPos.CODEC.fieldOf("portal").forGetter(corpse -> corpse.portal),
            Place.CODEC.fieldOf("place").forGetter(corpse -> corpse.place),
            Codec.BOOL.fieldOf("drifted").forGetter(corpse -> corpse.drifted),
            Codec.BOOL.fieldOf("notice_pending").forGetter(corpse -> corpse.noticePending)
        ).apply(
            instance,
            Corpse::new
        ));

        public final UUID id;
        public final UUID owner;
        public final ResolvableProfile profile;
        public final List<ItemStack> items;
        public final Map<Identifier, Integer> brought;
        public final DeathLevel level;
        public final List<ItemStack> worn;
        public final float scale;
        public final long time;
        public final BlockPos portal;
        Place place;
        boolean drifted;
        boolean noticePending;

        Corpse(
            UUID id,
            UUID owner,
            ResolvableProfile profile,
            List<ItemStack> items,
            Map<Identifier, Integer> brought,
            DeathLevel level,
            List<ItemStack> worn,
            float scale,
            long time,
            BlockPos portal,
            Place place,
            boolean drifted,
            boolean noticePending
        ) {
            this.id = id;
            this.owner = owner;
            this.profile = profile;
            this.items = List.copyOf(items);
            this.brought = Map.copyOf(brought);
            this.level = level;
            this.worn = List.copyOf(worn);
            this.scale = scale;
            this.time = time;
            this.portal = portal;
            this.place = place;
            this.drifted = drifted;
            this.noticePending = noticePending;
        }
    }
}

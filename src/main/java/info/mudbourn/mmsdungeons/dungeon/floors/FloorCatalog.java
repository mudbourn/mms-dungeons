package info.mudbourn.mmsdungeons.dungeon.floors;

import com.mojang.datafixers.util.Pair;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

// The templates one tier may place, the pools that lead to them and their rotated jigsaw lists.
public final class FloorCatalog {

    private static final String NAMESPACE = "ddd";
    private static final String[] ROADBLOCKS = {
        "dungeon_obstructed_hall",
        "fallen_hall",
        "floded_hall",
        "death_stairs",
        "/terminals",
        "/surfaces"
    };

    public record Variant(
        Identifier id,
        Rotation rotation,
        StructureTemplate template,
        List<StructureTemplate.JigsawBlockInfo> jigsaws
    ) {

        public BoundingBox box(BlockPos origin) {
            return template.getBoundingBox(new StructurePlaceSettings().setRotation(rotation), origin);
        }
    }

    private final StructureTemplateManager templates;
    private final HolderLookup.RegistryLookup<StructureTemplatePool> pools;
    private final int tier;
    private final String suffix;
    private final String commonFolder;
    private final Map<ResourceKey<StructureTemplatePool>, List<Identifier>> candidates = new HashMap<>();
    private final Map<Identifier, Map<Rotation, Variant>> variants = new HashMap<>();
    private final List<Identifier> checklist;

    public FloorCatalog(MinecraftServer server, int tier) {
        this.templates = server.getStructureTemplateManager();
        this.pools = server.registryAccess().lookupOrThrow(Registries.TEMPLATE_POOL);
        this.tier = tier;
        this.suffix = tier == 1 ? "" : "_liv" + tier;
        this.commonFolder = tier <= 2 ? "dungeon/common/maze" : "dungeon/common/maze_low";
        Set<Identifier> all = new LinkedHashSet<>();
        for (String pool : new String[] {roomsPool(), hallsPool(), commonFolder}) {
            all.addAll(candidates(poolKey(pool)));
        }
        this.checklist = all.stream().sorted().toList();
    }

    public int tier() {
        return tier;
    }

    // Every template this tier may place.
    public List<Identifier> checklist() {
        return checklist;
    }

    public ResourceKey<StructureTemplatePool> hallsKey() {
        return poolKey(hallsPool());
    }

    // The jigsaw name and target a hall doorway of this tier carries.
    public Identifier hallName() {
        return Identifier.fromNamespaceAndPath(NAMESPACE, tier == 1 ? "hall" : "hall_liv" + tier);
    }

    public boolean followable(ResourceKey<StructureTemplatePool> pool) {
        return !candidates(pool).isEmpty();
    }

    // Allowed templates the pool offers, empty for a pool a floor of this tier does not follow.
    public List<Identifier> candidates(ResourceKey<StructureTemplatePool> pool) {
        return candidates.computeIfAbsent(pool, this::resolve);
    }

    public Variant variant(Identifier id, Rotation rotation) {
        return variants.computeIfAbsent(id, key -> new EnumMap<>(Rotation.class)).computeIfAbsent(rotation, key -> {
            StructureTemplate template = templates.get(id).orElseThrow();
            return new Variant(id, rotation, template, template.getJigsaws(BlockPos.ZERO, rotation));
        });
    }

    private List<Identifier> resolve(ResourceKey<StructureTemplatePool> key) {
        Identifier pool = key.identifier();
        if (!pool.getNamespace().equals(NAMESPACE) || !isFloorPool(pool.getPath())) {
            return List.of();
        }
        Optional<? extends StructureTemplatePool> found = pools.get(key).map(reference -> reference.value());
        if (found.isEmpty()) {
            return List.of();
        }
        Set<Identifier> ids = new LinkedHashSet<>();
        for (Pair<StructurePoolElement, Integer> entry : found.get().getTemplates()) {
            if (entry.getFirst() instanceof SinglePoolElement single) {
                Identifier id = single.getTemplateLocation();
                if (allowedTemplate(id.getPath()) && templates.get(id).isPresent()) {
                    ids.add(id);
                }
            }
        }
        return new ArrayList<>(ids);
    }

    private boolean isFloorPool(String path) {
        return path.equals(roomsPool()) || path.equals(hallsPool()) || path.equals(commonFolder);
    }

    private boolean allowedTemplate(String path) {
        for (String roadblock : ROADBLOCKS) {
            if (path.contains(roadblock)) {
                return false;
            }
        }
        return path.startsWith(roomsPool() + "/")
            || path.startsWith(hallsPool() + "/")
            || path.startsWith(commonFolder + "/");
    }

    private String roomsPool() {
        return "dungeon/plains/rooms" + suffix;
    }

    private String hallsPool() {
        return "dungeon/plains/halls" + suffix;
    }

    private static ResourceKey<StructureTemplatePool> poolKey(String path) {
        return ResourceKey.create(Registries.TEMPLATE_POOL, Identifier.fromNamespaceAndPath(NAMESPACE, path));
    }
}

package info.mudbourn.mmsdungeons.mobs;

import info.mudbourn.mmsdungeons.MmsDungeons;
import info.mudbourn.mmsdungeons.mobs.fangsnclaws.FangsNClaws;
import info.mudbourn.mmsdungeons.mobs.knightquest.KnightQuest;
import info.mudbourn.mmsdungeons.mobs.kobolds.Kobolds;
import info.mudbourn.mmsdungeons.mobs.luminous.Luminous;
import info.mudbourn.mmsdungeons.mobs.orpiment.Orpiment;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

// Resolves the old mms_dungeons ids of the ported mods to their original namespaces.
public final class RegistryAliases {

    private static final List<String> PORTED = List.of(
        FangsNClaws.NAMESPACE,
        Luminous.NAMESPACE,
        KnightQuest.NAMESPACE,
        Kobolds.NAMESPACE,
        Orpiment.NAMESPACE
    );

    private RegistryAliases() { }

    public static boolean isPorted(String namespace) {
        return PORTED.contains(namespace);
    }

    public static boolean isOurs(String namespace) {
        return MmsDungeons.MOD_ID.equals(namespace) || isPorted(namespace);
    }

    // Returns the ported id for an old mms_dungeons id that is missing but exists in a ported namespace.
    public static Identifier resolve(Identifier id, Predicate<Identifier> exists) {
        if (!MmsDungeons.MOD_ID.equals(id.getNamespace()) || exists.test(id)) {
            return id;
        }
        for (String namespace : PORTED) {
            Identifier ported = Identifier.fromNamespaceAndPath(namespace, id.getPath());
            if (exists.test(ported)) {
                return ported;
            }
        }
        return id;
    }

    public static <T> ResourceKey<T> resolve(ResourceKey<T> key, Predicate<Identifier> exists) {
        Identifier id = key.identifier();
        Identifier resolved = resolve(id, exists);
        return resolved == id ? key : ResourceKey.create(key.registryKey(), resolved);
    }
}

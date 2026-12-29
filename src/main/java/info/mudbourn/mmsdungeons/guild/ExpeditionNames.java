package info.mudbourn.mmsdungeons.guild;

import info.mudbourn.mmsdungeons.expedition.Difficulties;
import net.minecraft.network.chat.Component;

public final class ExpeditionNames {

    private ExpeditionNames() {
    }

    public static Component dungeon(String id) {
        return Component.translatable("dungeon." + id);
    }

    public static Component difficulty(String id) {
        return Difficulties.name(id);
    }
}

package info.mudbourn.mmsdungeons.corpse;

import eu.pb4.trinkets.api.TrinketAttachment;
import eu.pb4.trinkets.api.TrinketsApi;
import io.github.apace100.apoli.component.PowerHolderComponent;
import io.github.apace100.apoli.power.InventoryPower;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;

final class WornInventories {

    private WornInventories() {
    }

    static List<Container> of(ServerPlayer player) {
        List<Container> inventories = new ArrayList<>();

        if (FabricLoader.getInstance().isModLoaded("trinkets")) {
            inventories.addAll(Trinkets.of(player));
        }

        if (FabricLoader.getInstance().isModLoaded("apoli")) {
            inventories.addAll(Apoli.of(player));
        }

        return inventories;
    }

    private static final class Trinkets {

        private static List<Container> of(ServerPlayer player) {
            TrinketAttachment worn = TrinketsApi.getAttachment(player);

            return worn == null ? List.of() : List.copyOf(worn.getInventories().values());
        }
    }

    private static final class Apoli {

        private static List<Container> of(ServerPlayer player) {
            return List.copyOf(PowerHolderComponent.KEY.get(player).getPowers(
                InventoryPower.class,
                true
            ));
        }
    }
}

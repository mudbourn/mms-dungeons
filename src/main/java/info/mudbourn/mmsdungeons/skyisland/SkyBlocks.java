package info.mudbourn.mmsdungeons.skyisland;

import info.mudbourn.mmsdungeons.MmsDungeons;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;

public final class SkyBlocks {

    public static Block CLOUD;
    public static Block CLOUD_SHADE;

    private static final float HARDNESS = 0.3f;

    private SkyBlocks() {
    }

    public static void register() {
        CLOUD = block("cloud");

        CLOUD_SHADE = block("cloud_shade");
    }

    private static Block block(String name) {
        Identifier id = MmsDungeons.id(name);

        ResourceKey<Block> blockKey = ResourceKey.create(BuiltInRegistries.BLOCK.key(), id);

        BlockBehaviour.Properties properties = BlockBehaviour.Properties.of()
            .setId(blockKey)
            .strength(HARDNESS)
            .sound(SoundType.WOOL);

        Block block = Registry.register(BuiltInRegistries.BLOCK, id, new CloudBlock(properties));

        ResourceKey<Item> itemKey = ResourceKey.create(BuiltInRegistries.ITEM.key(), id);

        Item.Properties itemProperties = new Item.Properties()
            .setId(itemKey)
            .useBlockDescriptionPrefix();

        BlockItem item = Registry.register(BuiltInRegistries.ITEM, id, new BlockItem(block, itemProperties));

        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES)
            .register(output -> output.accept(item));

        return block;
    }
}

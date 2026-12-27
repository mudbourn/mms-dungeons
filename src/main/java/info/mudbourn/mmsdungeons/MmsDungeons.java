package info.mudbourn.mmsdungeons;

import info.mudbourn.mmsdungeons.aerialhell.AerialHellPortals;
import info.mudbourn.mmsdungeons.aerialhell.AerialHellRegrowth;
import info.mudbourn.mmsdungeons.aerialhell.AerialHellVoid;
import info.mudbourn.mmsdungeons.aerialhell.ChainedGodCredit;
import info.mudbourn.mmsdungeons.census.SeedCensus;
import info.mudbourn.mmsdungeons.corpse.Corpses;
import info.mudbourn.mmsdungeons.dungeon.DungeonDimension;
import info.mudbourn.mmsdungeons.dungeon.DungeonFishing;
import info.mudbourn.mmsdungeons.expedition.Expeditions;
import info.mudbourn.mmsdungeons.expedition.HealthCap;
import info.mudbourn.mmsdungeons.ghost.Ghosts;
import info.mudbourn.mmsdungeons.guild.Guilds;
import info.mudbourn.mmsdungeons.guild.Milestones;
import info.mudbourn.mmsdungeons.locator.Locators;
import info.mudbourn.mmsdungeons.mobs.factions.HumanFactions;
import info.mudbourn.mmsdungeons.mobs.swing.ArmedSwings;
import info.mudbourn.mmsdungeons.mobs.fangsnclaws.FangsNClaws;
import info.mudbourn.mmsdungeons.mobs.knightquest.KnightQuest;
import info.mudbourn.mmsdungeons.mobs.kobolds.Kobolds;
import info.mudbourn.mmsdungeons.mobs.luminous.Luminous;
import info.mudbourn.mmsdungeons.mobs.orpiment.Orpiment;
import info.mudbourn.mmsdungeons.party.Parties;
import info.mudbourn.mmsdungeons.relations.MobRelations;
import info.mudbourn.mmsdungeons.skyisland.SkyIslands;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;

public final class MmsDungeons implements ModInitializer {

    public static final String MOD_ID = "mms_dungeons";

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        DungeonDimension.register();
        DungeonFishing.register();
        Parties.register();
        Guilds.register();
        Expeditions.register();
        HealthCap.register();
        Milestones.register();
        Corpses.register();
        Ghosts.register();
        AerialHellPortals.register();
        AerialHellVoid.register();
        ChainedGodCredit.register();
        AerialHellRegrowth.register();
        Kobolds.register();
        Orpiment.register();
        KnightQuest.register();
        Luminous.register();
        FangsNClaws.register();
        HumanFactions.register();
        ArmedSwings.register();
        MobRelations.register();
        Locators.register();
        SkyIslands.register();
        SeedCensus.register();
    }
}

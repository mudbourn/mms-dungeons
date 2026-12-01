package info.mudbourn.mmsdungeons.mobs.factions;

import info.mudbourn.mmsorigins.fur.BodyFurAttachment;
import info.mudbourn.mmsorigins.fur.BodyTailAttachment;
import info.mudbourn.mmsorigins.fur.BodyWingAttachment;
import java.util.UUID;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.decoration.Mannequin;

// Gives a faction member's corpse the fur, tail and wings MMS Origins draws on bodies. Only touched when MMS Origins is loaded.
public final class FactionCorpseLooks {

    private FactionCorpseLooks() {
    }

    public static void apply(Mannequin body, FactionOrigin origin, UUID id) {
        Identifier fur = FactionLooks.fur(origin, id);
        if (fur != null) {
            body.setAttached(BodyFurAttachment.TYPE, fur);
        }
        Identifier tail = FactionLooks.tail(origin, id);
        if (tail != null) {
            body.setAttached(BodyTailAttachment.TYPE, tail);
        }
        Identifier wing = FactionLooks.wing(origin, id);
        if (wing != null) {
            body.setAttached(BodyWingAttachment.TYPE, wing);
        }
    }
}

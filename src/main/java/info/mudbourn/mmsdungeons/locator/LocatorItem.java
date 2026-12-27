package info.mudbourn.mmsdungeons.locator;

import fr.factionbedrock.aerialhell.Registry.Worldgen.AerialHellDimensions;
import info.mudbourn.mmsdungeons.aerialhell.AerialHellRegrowth;
import info.mudbourn.mmsdungeons.dungeon.DungeonDimension;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

public final class LocatorItem extends Item {

    private static final int TOGGLE_COOLDOWN = 10;
    private static final String SET = "LocatorSet";
    private static final String FOCUS = "LocatorFocus";
    private static final String PICK_KIND = "Kind";
    private static final String PICK_ID = "Id";
    private static final String FOUND_KIND = "LocatorFoundKind";
    private static final String FOUND_ID = "LocatorFoundId";
    private static final String ON = "LocatorOn";
    private static final String X = "LocatorX";
    private static final String Y = "LocatorY";
    private static final String Z = "LocatorZ";
    private static final String FOUND_DIM = "LocatorFoundDim";
    private static final String FOUND_REGROWTH = "LocatorFoundRegrowth";
    private static final String CHARGES = "LocatorCharges";
    private static final int BLOCK_CHARGES = 9;
    private static final int BAR_COLOR = 0xC8201A;

    private final boolean redstone;

    public LocatorItem(Properties properties, boolean redstone) {
        super(properties);
        this.redstone = redstone;
    }

    public static boolean isRedstone(ItemStack stack) {
        return stack.is(Locators.REDSTONE_LOCATOR);
    }

    public static int charges(ItemStack stack) {
        return Math.max(0, Math.min(Locators.MAX_CHARGES, tag(stack).getIntOr(CHARGES, 0)));
    }

    static void setCharges(ItemStack stack, int charges) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt(CHARGES, Math.max(0, Math.min(Locators.MAX_CHARGES, charges))));
    }

    static boolean works(ServerLevel level, ItemStack stack) {
        return LocatorSignal.of(
            level.dimension(),
            isRedstone(stack)
        ) != null;
    }

    static boolean hasCharge(ServerLevel level, ItemStack stack) {
        LocatorSignal signal = LocatorSignal.of(
            level.dimension(),
            isRedstone(stack)
        );

        return signal == null || !isRedstone(stack) || charges(stack) >= signal.charges();
    }

    static void spendCharge(ServerLevel level, ItemStack stack) {
        LocatorSignal signal = LocatorSignal.of(
            level.dimension(),
            true
        );

        setCharges(
            stack,
            charges(stack) - signal.charges()
        );
    }

    static boolean anyWorking(ServerPlayer player, ServerLevel level) {
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (Locators.isLocator(stack) && isOn(stack) && works(
                level,
                stack
            )) {
                return true;
            }
        }
        return false;
    }

    static List<LocatorTarget> focusedHere(ItemStack stack, ServerLevel level) {
        return focused(stack).stream().filter(target -> Locators.validIn(level, target)).toList();
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return redstone || super.isBarVisible(stack);
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return redstone ? Math.round(13.0F * charges(stack) / Locators.MAX_CHARGES) : super.getBarWidth(stack);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return redstone ? BAR_COLOR : super.getBarColor(stack);
    }

    @Override
    public void appendHoverText(
        ItemStack stack,
        Item.TooltipContext context,
        TooltipDisplay display,
        Consumer<Component> lines,
        TooltipFlag flag
    ) {
        super.appendHoverText(stack, context, display, lines, flag);
        if (redstone) {
            lines.accept(Component.translatable("locator.mms_dungeons.charges", charges(stack), Locators.MAX_CHARGES).withStyle(ChatFormatting.RED));
            lines.accept(Component.translatable("locator.mms_dungeons.charge_hint").withStyle(ChatFormatting.GRAY));
        } else {
            lines.accept(Component.translatable("locator.mms_dungeons.council_made").withStyle(ChatFormatting.GRAY));
        }
    }

    @Override
    public boolean overrideOtherStackedOnMe(
        ItemStack self,
        ItemStack other,
        Slot slot,
        ClickAction action,
        Player player,
        SlotAccess access
    ) {
        int per = other.is(Items.REDSTONE) ? 1 : other.is(Items.REDSTONE_BLOCK) ? BLOCK_CHARGES : 0;
        int have = charges(self);
        if (!redstone || per == 0 || have >= Locators.MAX_CHARGES) {
            return false;
        }
        int units = Math.min(other.getCount(), (Locators.MAX_CHARGES - have + per - 1) / per);
        setCharges(self, have + units * per);
        other.shrink(units);
        return true;
    }

    @Override
    public InteractionResult use(Level level, Player user, InteractionHand hand) {
        if (hand == InteractionHand.OFF_HAND) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide() || !(user instanceof ServerPlayer player) || !(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.SUCCESS;
        }
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            LocatorNetworking.open(player);
        } else if (isOn(stack)) {
            LocatorSessions.stop(player);
            setOn(stack, false);
            LocatorSounds.play(player, LocatorSounds.TOGGLE);
            player.getCooldowns().addCooldown(stack, TOGGLE_COOLDOWN);
        } else {
            turnOn(serverLevel, player, stack);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, EquipmentSlot slot) {
        if (!(entity instanceof ServerPlayer player) || !isOn(stack) || LocatorSessions.has(player)) {
            return;
        }
        if (!works(level, stack)) {
            LocatorSessions.startStatic(player, focused(stack));
            return;
        }
        BlockPos found = foundPos(stack);
        LocatorTarget target = found(stack);
        if (found == null || target == null || !foundIn(stack, level)) {
            setOn(stack, false);
            return;
        }
        LocatorSessions.resumeLocked(player, target, found);
    }

    static void select(ServerPlayer player, ItemStack stack, List<LocatorTarget> targets) {
        LocatorSessions.stop(player);
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            ListTag list = new ListTag();
            for (LocatorTarget target : targets) {
                CompoundTag entry = new CompoundTag();
                entry.putString(PICK_KIND, target.kind().name());
                entry.putString(PICK_ID, target.id().toString());
                list.add(entry);
            }
            tag.put(SET, list);
            tag.putInt(FOCUS, -1);
            tag.putBoolean(ON, false);
            clearFound(tag);
        });
    }

    static void cycle(ServerPlayer player) {
        ItemStack stack = player.getMainHandItem();
        if (!Locators.isLocator(stack) || !isOn(stack) || player.getCooldowns().isOnCooldown(stack)) {
            return;
        }
        List<LocatorTarget> targets = selection(stack);
        if (targets.size() < 2) {
            player.sendSystemMessage(targets.isEmpty() ? Component.translatable("locator.mms_dungeons.no_target") : targets.get(0).label(), true);
            return;
        }
        if (player.level() instanceof ServerLevel level && !hasCharge(level, stack)) {
            player.sendSystemMessage(Component.translatable("locator.mms_dungeons.no_charge"), true);
            return;
        }
        int next = focus(stack) + 1 >= targets.size() ? -1 : focus(stack) + 1;
        LocatorSessions.stop(player);
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            tag.putInt(FOCUS, next);
            clearFound(tag);
        });
        LocatorSounds.play(player, LocatorSounds.TOGGLE);
        player.getCooldowns().addCooldown(stack, TOGGLE_COOLDOWN);
        player.sendSystemMessage(focusLabel(stack), true);
        if (player.level() instanceof ServerLevel level && works(level, stack)) {
            List<LocatorTarget> here = focusedHere(stack, level);
            if (here.isEmpty()) {
                setOn(stack, false);
                player.sendSystemMessage(Component.translatable("locator.mms_dungeons.not_here"), true);
            } else {
                LocatorSessions.startSearch(
                    player,
                    level,
                    stack,
                    here
                );
            }
        } else {
            LocatorSessions.startStatic(player, focused(stack));
        }
    }

    public static boolean isOn(ItemStack stack) {
        return tag(stack).getBooleanOr(ON, false);
    }

    static void setOn(ItemStack stack, boolean on) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            tag.putBoolean(ON, on);
            if (!on) {
                clearFound(tag);
            }
        });
    }

    static void setFound(ItemStack stack, ServerLevel level, LocatorTarget target, BlockPos pos) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            tag.putString(FOUND_DIM, level.dimension().identifier().toString());
            tag.putInt(FOUND_REGROWTH, AerialHellRegrowth.generation());
            tag.putString(FOUND_KIND, target.kind().name());
            tag.putString(FOUND_ID, target.id().toString());
            tag.putInt(X, pos.getX());
            tag.putInt(Y, pos.getY());
            tag.putInt(Z, pos.getZ());
        });
    }

    static InteractionHand activeHand(ServerPlayer player) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (Locators.isLocator(stack) && isOn(stack)) {
                return hand;
            }
        }
        return null;
    }

    static void turnOffAll(ServerPlayer player) {
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (Locators.isLocator(stack) && isOn(stack)) {
                setOn(stack, false);
            }
        }
    }

    static void clearLocks(ServerPlayer player) {
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (Locators.isLocator(stack) && isOn(stack)) {
                CustomData.update(DataComponents.CUSTOM_DATA, stack, LocatorItem::clearFound);
            }
        }
    }

    private static void turnOn(ServerLevel level, ServerPlayer player, ItemStack stack) {
        List<LocatorTarget> targets = focused(stack);
        LocatorSounds.play(player, LocatorSounds.TOGGLE);
        player.getCooldowns().addCooldown(stack, TOGGLE_COOLDOWN);
        if (targets.isEmpty()) {
            player.sendSystemMessage(Component.translatable("locator.mms_dungeons.no_target"), true);
        } else if (!works(level, stack)) {
            setOn(stack, true);
            player.sendSystemMessage(Component.translatable("locator.mms_dungeons.no_signal"), true);
            LocatorSessions.startStatic(player, targets);
        } else if (!hasCharge(level, stack)) {
            player.sendSystemMessage(Component.translatable("locator.mms_dungeons.no_charge"), true);
        } else if (focusedHere(stack, level).isEmpty()) {
            player.sendSystemMessage(Component.translatable("locator.mms_dungeons.not_here"), true);
        } else {
            setOn(stack, true);
            LocatorSessions.startSearch(
                player,
                level,
                stack,
                focusedHere(stack,
                level)
            );
        }
    }

    static List<LocatorTarget> selection(ItemStack stack) {
        CompoundTag tag = tag(stack);
        List<LocatorTarget> out = new ArrayList<>();
        for (Tag entry : tag.getListOrEmpty(SET)) {
            if (entry instanceof CompoundTag compound) {
                LocatorTarget target = named(compound, PICK_KIND, PICK_ID);
                if (target != null) {
                    out.add(target);
                }
            }
        }
        return out;
    }

    static int focus(ItemStack stack) {
        int focus = tag(stack).getIntOr(FOCUS, -1);
        return focus >= selection(stack).size() ? -1 : focus;
    }

    static List<LocatorTarget> focused(ItemStack stack) {
        List<LocatorTarget> targets = selection(stack);
        int focus = focus(stack);
        return focus < 0 ? targets : List.of(targets.get(focus));
    }

    static Component focusLabel(ItemStack stack) {
        int focus = focus(stack);
        return focus < 0 ? Component.translatable("locator.mms_dungeons.nearest") : selection(stack).get(focus).label();
    }

    private static LocatorTarget found(ItemStack stack) {
        return named(tag(stack), FOUND_KIND, FOUND_ID);
    }

    private static boolean foundIn(ItemStack stack, ServerLevel level) {
        String dimension = tag(stack).getStringOr(FOUND_DIM, DungeonDimension.LEVEL.identifier().toString());
        boolean regrown = level.dimension().equals(AerialHellDimensions.AERIAL_HELL_DIMENSION)
            && tag(stack).getIntOr(FOUND_REGROWTH, 0) != AerialHellRegrowth.generation();

        return !regrown && dimension.equals(level.dimension().identifier().toString());
    }

    private static BlockPos foundPos(ItemStack stack) {
        CompoundTag tag = tag(stack);
        return tag.contains(X) ? new BlockPos(tag.getIntOr(X, 0), tag.getIntOr(Y, 0), tag.getIntOr(Z, 0)) : null;
    }

    private static LocatorTarget named(CompoundTag tag, String kindKey, String idKey) {
        LocatorTarget.Kind kind = LocatorTarget.Kind.byName(tag.getStringOr(kindKey, ""));
        Identifier id = Identifier.tryParse(tag.getStringOr(idKey, ""));
        return kind == null || id == null ? null : LocatorTarget.single(kind, id);
    }

    private static void clearFound(CompoundTag tag) {
        tag.remove(FOUND_KIND);
        tag.remove(FOUND_ID);
        tag.remove(X);
        tag.remove(Y);
        tag.remove(Z);
        tag.remove(FOUND_DIM);
        tag.remove(FOUND_REGROWTH);
    }

    private static CompoundTag tag(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? new CompoundTag() : data.copyTag();
    }
}

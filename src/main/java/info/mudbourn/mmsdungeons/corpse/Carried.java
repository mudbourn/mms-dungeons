package info.mudbourn.mmsdungeons.corpse;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;

final class Carried {

    private Carried() {
    }

    record Loss(
        List<ItemStack> items,
        Map<Identifier, Integer> brought
    ) {
    }

    private static final class Node {

        private final ItemStack stack;
        private final int copies;
        private final List<Node> contained = new ArrayList<>();
        private final List<Node> bundled = new ArrayList<>();
        private int slot;
        private int brought;
        private int taken;
        private boolean picked;

        private Node(
            ItemStack stack,
            int copies
        ) {
            this.stack = stack;
            this.copies = copies;
        }

        private Identifier item() {
            return BuiltInRegistries.ITEM.getKey(stack.getItem());
        }
    }

    private record Root(
        Container container,
        Node node
    ) {
    }

    static int rolled(
        double amount,
        RandomSource random
    ) {
        int whole = (int) Math.floor(amount);

        return random.nextDouble() < amount - whole ? whole + 1 : whole;
    }

    static Map<Identifier, Integer> count(ServerPlayer player) {
        Map<Identifier, Integer> counts = new HashMap<>();

        for (Node node : breadthFirst(roots(player))) {
            if (Caskets.sealed(node.stack)) {
                continue;
            }

            counts.merge(
                node.item(),
                node.stack.getCount() * node.copies,
                Integer::sum
            );
        }

        return counts;
    }

    static Loss take(
        ServerPlayer player,
        Map<Identifier, Integer> broughtCounts,
        DeathLevel level
    ) {
        RandomSource random = player.getRandom();
        List<Root> roots = roots(player);
        List<Node> nodes = breadthFirst(roots);
        Map<Identifier, Integer> left = new HashMap<>(broughtCounts);
        List<Node> withBrought = new ArrayList<>();

        for (Node node : nodes) {
            int allowed = left.getOrDefault(
                node.item(),
                0
            );

            node.brought = Math.min(
                node.stack.getCount(),
                allowed / node.copies
            );

            left.put(
                node.item(),
                allowed - node.brought * node.copies
            );

            node.taken = rolled(
                (node.stack.getCount() - node.brought) * level.foundShare(),
                random
            );

            if (node.brought > 0) {
                withBrought.add(node);
            }
        }

        Util.shuffle(
            withBrought,
            random
        );

        for (Node node : withBrought.subList(
            0,
            level.broughtStacks(
                withBrought.size(),
                random
            )
        )) {
            node.picked = true;
            node.taken += node.brought;
        }

        for (Node node : nodes) {
            if (Caskets.sealed(node.stack) || !node.picked && holdsKept(node)) {
                node.taken = 0;
            }
        }

        Loss loss = new Loss(
            new ArrayList<>(),
            new HashMap<>()
        );

        for (Root root : roots) {
            ItemStack rest = apply(
                root.node,
                loss
            );

            if (!ItemStack.matches(
                rest,
                root.node.stack
            )) {
                root.container.setItem(
                    root.node.slot,
                    rest
                );
                root.container.setChanged();
            }
        }

        return loss;
    }

    private static boolean holdsKept(Node node) {
        for (List<Node> children : List.of(
            node.contained,
            node.bundled
        )) {
            for (Node child : children) {
                if (child.brought > 0 && !child.picked || holdsKept(child)) {
                    return true;
                }
            }
        }

        return false;
    }

    static void stow(ServerPlayer player) {
        Inventory inventory = player.getInventory();
        ItemStack cursor = player.containerMenu.getCarried();

        player.containerMenu.setCarried(ItemStack.EMPTY);

        if (!cursor.isEmpty()) {
            inventory.placeItemBackInInventory(
                cursor,
                Prediction.SERVER_ONLY
            );
        }

        Container grid = player.inventoryMenu.getCraftSlots();

        for (int slot = 0; slot < grid.getContainerSize(); slot++) {
            ItemStack stack = grid.removeItemNoUpdate(slot);

            if (!stack.isEmpty()) {
                inventory.placeItemBackInInventory(
                    stack,
                    Prediction.SERVER_ONLY
                );
            }
        }
    }

    static List<Container> containers(ServerPlayer player) {
        List<Container> containers = new ArrayList<>();
        Set<Container> seen = Collections.newSetFromMap(new IdentityHashMap<>());

        containers.add(player.getInventory());

        for (Container worn : WornInventories.of(player)) {
            if (seen.add(worn)) {
                containers.add(worn);
            }
        }

        return containers;
    }

    static ItemStack rewrite(
        ItemStack stack,
        UnaryOperator<ItemStack> casket
    ) {
        if (stack.is(Caskets.ITEM)) {
            return casket.apply(stack);
        }

        ItemStack result = stack;
        ItemContainerContents container = stack.get(DataComponents.CONTAINER);

        if (container != null) {
            NonNullList<ItemStack> slots = slots(container);
            boolean changed = false;

            for (int slot = 0; slot < slots.size(); slot++) {
                ItemStack inner = slots.get(slot);

                if (inner.isEmpty()) {
                    continue;
                }

                ItemStack left = rewrite(
                    inner,
                    casket
                );

                if (left != inner) {
                    slots.set(
                        slot,
                        left
                    );
                    changed = true;
                }
            }

            if (changed) {
                result = stack.copy();
                result.set(
                    DataComponents.CONTAINER,
                    ItemContainerContents.fromItems(slots)
                );
            }
        }

        BundleContents bundle = stack.get(DataComponents.BUNDLE_CONTENTS);

        if (bundle != null) {
            List<ItemStackTemplate> kept = new ArrayList<>();
            boolean changed = false;

            for (ItemStackTemplate template : bundle.items()) {
                ItemStack inner = template.create();
                ItemStack left = rewrite(
                    inner,
                    casket
                );

                changed |= left != inner;

                if (!left.isEmpty()) {
                    kept.add(ItemStackTemplate.fromNonEmptyStack(left));
                }
            }

            if (changed) {
                result = result == stack ? stack.copy() : result;
                result.set(
                    DataComponents.BUNDLE_CONTENTS,
                    new BundleContents(kept)
                );
            }
        }

        return result;
    }

    private static List<Root> roots(ServerPlayer player) {
        Inventory inventory = player.getInventory();
        Set<Integer> order = new LinkedHashSet<>();

        for (int slot = Inventory.INVENTORY_SIZE; slot < inventory.getContainerSize(); slot++) {
            if (slot != Inventory.SLOT_OFFHAND) {
                order.add(slot);
            }
        }

        order.add(inventory.getSelectedSlot());
        order.add(Inventory.SLOT_OFFHAND);

        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
            order.add(slot);
        }

        List<Root> roots = new ArrayList<>();

        for (int slot : order) {
            addRoot(
                roots,
                inventory,
                slot
            );
        }

        for (Container container : containers(player)) {
            if (container == inventory) {
                continue;
            }

            for (int slot = 0; slot < container.getContainerSize(); slot++) {
                addRoot(
                    roots,
                    container,
                    slot
                );
            }
        }

        return roots;
    }

    private static void addRoot(
        List<Root> roots,
        Container container,
        int slot
    ) {
        ItemStack stack = container.getItem(slot);

        if (stack.isEmpty()) {
            return;
        }

        Node node = node(
            stack.copy(),
            1
        );

        node.slot = slot;

        roots.add(new Root(
            container,
            node
        ));
    }

    private static Node node(
        ItemStack stack,
        int copies
    ) {
        Node node = new Node(
            stack,
            copies
        );
        int inner = copies * stack.getCount();
        ItemContainerContents container = stack.get(DataComponents.CONTAINER);

        if (container != null) {
            NonNullList<ItemStack> slots = slots(container);

            for (int slot = 0; slot < slots.size(); slot++) {
                if (slots.get(slot).isEmpty()) {
                    continue;
                }

                Node child = node(
                    slots.get(slot),
                    inner
                );

                child.slot = slot;
                node.contained.add(child);
            }
        }

        BundleContents bundle = stack.get(DataComponents.BUNDLE_CONTENTS);

        if (bundle != null) {
            for (ItemStackTemplate template : bundle.items()) {
                node.bundled.add(node(
                    template.create(),
                    inner
                ));
            }
        }

        return node;
    }

    private static NonNullList<ItemStack> slots(ItemContainerContents container) {
        NonNullList<ItemStack> slots = NonNullList.withSize(
            ItemContainerContents.MAX_SIZE,
            ItemStack.EMPTY
        );

        container.copyInto(slots);

        return slots;
    }

    private static List<Node> breadthFirst(List<Root> roots) {
        List<Node> nodes = new ArrayList<>();

        for (Root root : roots) {
            nodes.add(root.node);
        }

        for (int index = 0; index < nodes.size(); index++) {
            nodes.addAll(nodes.get(index).contained);
            nodes.addAll(nodes.get(index).bundled);
        }

        return Collections.unmodifiableList(nodes);
    }

    private static ItemStack apply(
        Node node,
        Loss loss
    ) {
        if (node.picked) {
            record(
                loss,
                node
            );
        }

        if (node.taken >= node.stack.getCount()) {
            give(
                loss,
                node,
                node.stack
            );
            recordInside(
                loss,
                node
            );

            return ItemStack.EMPTY;
        }

        ItemStack rest = node.stack.copy();

        emptyContained(
            node,
            rest,
            loss
        );
        emptyBundled(
            node,
            rest,
            loss
        );

        if (node.taken > 0) {
            give(
                loss,
                node,
                rest.copyWithCount(node.taken)
            );
            rest.shrink(node.taken);
        }

        return rest;
    }

    private static void emptyContained(
        Node node,
        ItemStack rest,
        Loss loss
    ) {
        if (node.contained.isEmpty()) {
            return;
        }

        NonNullList<ItemStack> slots = slots(rest.get(DataComponents.CONTAINER));
        boolean changed = false;

        for (Node child : node.contained) {
            ItemStack left = apply(
                child,
                loss
            );

            changed |= !ItemStack.matches(
                left,
                child.stack
            );
            slots.set(
                child.slot,
                left
            );
        }

        if (changed) {
            rest.set(
                DataComponents.CONTAINER,
                ItemContainerContents.fromItems(slots)
            );
        }
    }

    private static void emptyBundled(
        Node node,
        ItemStack rest,
        Loss loss
    ) {
        if (node.bundled.isEmpty()) {
            return;
        }

        List<ItemStackTemplate> kept = new ArrayList<>();
        boolean changed = false;

        for (Node child : node.bundled) {
            ItemStack left = apply(
                child,
                loss
            );

            changed |= !ItemStack.matches(
                left,
                child.stack
            );

            if (!left.isEmpty()) {
                kept.add(ItemStackTemplate.fromNonEmptyStack(left));
            }
        }

        if (changed) {
            rest.set(
                DataComponents.BUNDLE_CONTENTS,
                new BundleContents(kept)
            );
        }
    }

    private static void give(
        Loss loss,
        Node node,
        ItemStack stack
    ) {
        for (int copy = 0; copy < node.copies; copy++) {
            loss.items.add(stack.copy());
        }
    }

    private static void record(
        Loss loss,
        Node node
    ) {
        if (node.brought > 0) {
            loss.brought.merge(
                node.item(),
                node.brought * node.copies,
                Integer::sum
            );
        }
    }

    private static void recordInside(
        Loss loss,
        Node node
    ) {
        for (List<Node> children : List.of(
            node.contained,
            node.bundled
        )) {
            for (Node child : children) {
                record(
                    loss,
                    child
                );
                recordInside(
                    loss,
                    child
                );
            }
        }
    }
}

package info.mudbourn.mmsdungeons.guild;

import info.mudbourn.mmsdungeons.config.GuildsConfig;
import info.mudbourn.mmsdungeons.net.PostBountyPayload;
import info.mudbourn.mmseconomy.deal.Spot;
import info.mudbourn.mmseconomy.economy.Billing;
import info.mudbourn.mmseconomy.economy.Currency;
import info.mudbourn.mmseconomy.economy.Wallet;
import info.mudbourn.mmseconomy.history.History;
import info.mudbourn.mmseconomy.history.HistoryCategory;
import info.mudbourn.mmseconomy.history.HistoryEntry;
import info.mudbourn.mmseconomy.market.Depot;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.dungeonz.dungeon.Dungeon;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

final class BountyService {

    private static final Logger LOG = LoggerFactory.getLogger("mms_dungeons");
    private static final int MAX_TITLE = 40;
    private static final int MAX_DESCRIPTION = 200;

    private BountyService() {
    }

    static String post(
        ServerPlayer player,
        Guild guild,
        PostBountyPayload request
    ) {
        MinecraftServer server = player.level().getServer();
        GuildData data = Guilds.data();
        GuildsConfig config = GuildsConfig.get();
        String title = request.title().strip();
        String description = request.description().strip();
        ItemStack template = request.proof().copyWithCount(1);

        if (title.isEmpty() || title.length() > MAX_TITLE) {
            return "Give the posting a title of 1 to " + MAX_TITLE + " characters.";
        }

        if (description.length() > MAX_DESCRIPTION) {
            return "The description is limited to " + MAX_DESCRIPTION + " characters.";
        }

        boolean expedition = request.tag() == BountyType.EXPEDITION;

        if (expedition && !knownGoal(
            request.dungeon(),
            request.difficulty()
        )) {
            return "Choose a dungeon and a difficulty.";
        }

        if (!expedition && (template.isEmpty() || request.count() < 1 || request.count() > config.maxProofCount)) {
            return "Choose a proof item and a count from 1 to " + config.maxProofCount + ".";
        }

        if (request.reward() < 1) {
            return "Set a reward above zero.";
        }

        if (data.bountiesOf(guild.id).stream().filter(Bounty::open).count() >= config.bountiesPerGuild) {
            return "This guild has too many open postings.";
        }

        if (!expedition && GuildAccounts.barrels(
            server,
            guild
        ).isEmpty()) {
            return guild.name + " has no working depot, so it cannot take postings yet.";
        }

        UUID id = player.getUUID();
        boolean asGuild = Guilds.allowed(
            player,
            guild,
            GuildRank.OFFICER
        );

        if (!asGuild && guild.has(id)) {
            return "Only officers post quests for the guild.";
        }

        if (expedition && !asGuild) {
            return "Only a guild posts expedition quests.";
        }

        long today = Billing.today(server);

        Bounty.Proof proof = expedition
            ? new Bounty.Proof(
                ItemStack.EMPTY,
                0
            )
            : new Bounty.Proof(
                template,
                request.count()
            );

        Bounty.Goal goal = expedition
            ? new Bounty.Goal(
                request.dungeon(),
                request.difficulty(),
                false
            )
            : null;

        Bounty bounty;

        if (asGuild) {
            if (!GuildAccounts.move(
                server,
                guild,
                -request.reward(),
                "Quest reward: " + title
            )) {
                return "The guild treasury holds only " + Currency.format(GuildAccounts.balance(
                    server,
                    guild
                )) + ".";
            }

            bounty = new Bounty(
                guild.id,
                BountyKind.QUEST,
                id,
                title,
                description,
                proof,
                request.reward(),
                request.tag(),
                today,
                today + config.questExpiryDays,
                null,
                goal
            );
        } else {
            Spot depot = BountyDepots.ownedNearby(player);

            if (depot == null) {
                return "Stand at a depot you own, or look at it, so the proof items can be shipped to you.";
            }

            if (!Wallet.withdraw(
                player,
                request.reward()
            )) {
                return "You cannot afford " + Currency.format(request.reward()) + ".";
            }

            History.log(
                player,
                new HistoryEntry(
                    today,
                    HistoryCategory.PAYMENT,
                    "",
                    0,
                    request.reward(),
                    0L,
                    -request.reward(),
                    guild.name + ": " + title
                )
            );

            bounty = new Bounty(
                guild.id,
                BountyKind.CONTRACT,
                id,
                title,
                description,
                proof,
                request.reward(),
                request.tag(),
                today,
                today + config.contractExpiryDays,
                depot,
                null
            );
        }

        data.bounties.add(bounty);
        data.setDirty();

        if (asGuild) {
            announceQuest(
                server,
                guild,
                bounty
            );
        }

        return null;
    }

    private static void announceQuest(
        MinecraftServer server,
        Guild guild,
        Bounty bounty
    ) {
        Component message = Component.literal(guild.name + " posted a new quest: ").withStyle(ChatFormatting.GOLD)
            .append(Component.literal(bounty.title).withStyle(ChatFormatting.YELLOW))
            .append(Component.literal(" for " + Currency.format(bounty.reward) + ".").withStyle(ChatFormatting.GOLD));

        for (UUID member : guild.members) {
            ServerPlayer online = server.getPlayerList().getPlayer(member);

            if (online != null) {
                online.sendSystemMessage(message);
            }
        }
    }

    static String take(
        ServerPlayer player,
        UUID bountyId
    ) {
        GuildData data = Guilds.data();
        Bounty bounty = data.bounty(bountyId);

        if (bounty == null || bounty.status != BountyStatus.AVAILABLE) {
            return "That posting is no longer available.";
        }

        List<UUID> party = Guilds.partyMembers(player.getUUID());

        if (bounty.kind == BountyKind.CONTRACT && party.contains(bounty.poster)) {
            return "Your party cannot take its own member's posting.";
        }

        long held = data.bounties.stream()
            .filter(other -> other.status == BountyStatus.IN_PROGRESS && party.contains(other.taker))
            .count();

        if (held >= GuildsConfig.get().bountiesPerParty) {
            return "Your party already holds " + held + " postings.";
        }

        bounty.status = BountyStatus.IN_PROGRESS;
        bounty.taker = player.getUUID();
        data.setDirty();

        return null;
    }

    static String abandon(
        ServerPlayer player,
        UUID bountyId
    ) {
        GuildData data = Guilds.data();
        Bounty bounty = data.bounty(bountyId);

        if (bounty == null || bounty.status != BountyStatus.IN_PROGRESS) {
            return "That posting is not in progress.";
        }

        if (!Guilds.partyMembers(bounty.taker).contains(player.getUUID())) {
            return "Your party does not hold that posting.";
        }

        bounty.status = BountyStatus.AVAILABLE;
        bounty.taker = null;

        if (bounty.goal != null) {
            bounty.goal = bounty.goal.withCleared(false);
        }

        data.setDirty();

        return null;
    }

    static String delete(
        ServerPlayer player,
        UUID bountyId
    ) {
        MinecraftServer server = player.level().getServer();
        GuildData data = Guilds.data();
        Bounty bounty = data.bounty(bountyId);

        if (bounty == null || !bounty.open()) {
            return "That posting is already finished.";
        }

        Guild guild = data.byId(bounty.guild);
        boolean poster = bounty.kind == BountyKind.CONTRACT && player.getUUID().equals(bounty.poster);
        boolean guildStaff = bounty.kind == BountyKind.QUEST
            && guild != null
            && Guilds.allowed(
                player,
                guild,
                GuildRank.OFFICER
            );

        if (!poster && !guildStaff) {
            return bounty.kind == BountyKind.QUEST
                ? "Only officers can delete the guild's quests."
                : "Only the poster can delete this.";
        }

        if (bounty.status == BountyStatus.IN_PROGRESS) {
            return "A party holds this posting. It can be deleted once they abandon it.";
        }

        refund(
            server,
            data,
            bounty,
            "Deleted"
        );

        data.bounties.remove(bounty);
        data.setDirty();

        return null;
    }

    static String handIn(
        ServerPlayer player,
        UUID bountyId
    ) {
        MinecraftServer server = player.level().getServer();
        GuildData data = Guilds.data();
        Bounty bounty = data.bounty(bountyId);

        if (bounty == null || bounty.status != BountyStatus.IN_PROGRESS) {
            return "That posting is not in progress.";
        }

        List<UUID> party = Guilds.partyMembers(bounty.taker);

        if (!party.contains(player.getUUID())) {
            return "Your party does not hold that posting.";
        }

        Guild guild = data.byId(bounty.guild);

        if (guild == null) {
            return "The guild no longer exists.";
        }

        String problem = bounty.goal == null
            ? deliverProof(
                player,
                server,
                guild,
                bounty
            )
            : bounty.goal.cleared() ? null : "Your party has not cleared that dungeon on that difficulty yet.";

        if (problem != null) {
            return problem;
        }

        bounty.status = BountyStatus.COMPLETED;
        bounty.finishedDay = Billing.today(server);

        Payout.settle(
            server,
            data,
            bounty,
            guild,
            party
        );

        if (bounty.kind == BountyKind.CONTRACT) {
            Shipping.queue(
                server,
                data,
                guild,
                bounty
            );
        }

        data.setDirty();

        return null;
    }

    private static String deliverProof(
        ServerPlayer player,
        MinecraftServer server,
        Guild guild,
        Bounty bounty
    ) {
        List<Container> barrels = GuildAccounts.barrels(
            server,
            guild
        );

        if (barrels.isEmpty()) {
            return guild.name + "'s depot is missing or incomplete.";
        }

        ItemStack template = bounty.proof.stack();
        int need = bounty.proof.count();
        int have = count(
            player,
            template
        );

        if (have < need) {
            return "You carry " + have + " of the " + need + " required.";
        }

        if (BountyDepots.room(
            barrels,
            template
        ) < need) {
            return guild.name + "'s depot is full.";
        }

        int inserted = Depot.insert(
            barrels,
            template,
            need
        );

        if (inserted < need) {
            Depot.take(
                barrels,
                template,
                inserted
            );

            return guild.name + "'s depot is full.";
        }

        remove(
            player,
            template,
            need
        );

        return null;
    }

    static void expeditionFinished(
        MinecraftServer server,
        GuildData data,
        String dungeon,
        String difficulty,
        Set<UUID> finishers
    ) {
        for (Bounty bounty : data.bounties) {
            Bounty.Goal goal = bounty.goal;

            if (goal == null || goal.cleared() || bounty.status != BountyStatus.IN_PROGRESS || !goal.dungeon().equals(dungeon)) {
                continue;
            }

            List<UUID> party = Guilds.partyMembers(bounty.taker);

            if (Collections.disjoint(
                party,
                finishers
            ) || !hardEnough(
                dungeon,
                difficulty,
                goal.difficulty()
            )) {
                continue;
            }

            bounty.goal = goal.withCleared(true);
            data.setDirty();

            Component message = Component.translatable(
                "chat.mms_dungeons.expedition_quest_cleared",
                bounty.title
            ).withStyle(ChatFormatting.GOLD);

            for (UUID member : party) {
                ServerPlayer online = server.getPlayerList().getPlayer(member);

                if (online != null) {
                    online.sendSystemMessage(message);
                }
            }
        }
    }

    private static boolean knownGoal(
        String dungeon,
        String difficulty
    ) {
        Dungeon known = Dungeon.getDungeon(dungeon);

        return known != null && known.getDifficultyList().contains(difficulty);
    }

    private static boolean hardEnough(
        String dungeon,
        String done,
        String wanted
    ) {
        if (done.equals(wanted)) {
            return true;
        }

        Dungeon known = Dungeon.getDungeon(dungeon);

        if (known == null) {
            return false;
        }

        List<String> order = known.getDifficultyList();
        int needed = order.indexOf(wanted);

        return needed >= 0 && order.indexOf(done) >= needed;
    }

    static void dayChange(
        MinecraftServer server,
        GuildData data
    ) {
        long today = Billing.today(server);

        for (Bounty bounty : new ArrayList<>(data.bounties)) {
            boolean earned = bounty.goal != null && bounty.goal.cleared();

            if (bounty.open() && !earned && bounty.expiryDay <= today) {
                refund(
                    server,
                    data,
                    bounty,
                    "Expired"
                );

                bounty.status = BountyStatus.EXPIRED;
                bounty.taker = null;
                bounty.finishedDay = today;
            } else if (!bounty.open() && bounty.finishedDay + GuildsConfig.get().finishedRetentionDays <= today) {
                data.bounties.remove(bounty);
            }
        }

        Shipping.deliver(
            server,
            data,
            today
        );

        data.lastDay = today;
        data.setDirty();
    }

    static BountyView view(
        ServerPlayer viewer,
        GuildData data,
        Bounty bounty,
        long today
    ) {
        Guild guild = data.byId(bounty.guild);
        boolean inProgress = bounty.status == BountyStatus.IN_PROGRESS;
        List<UUID> members = inProgress ? Guilds.partyMembers(bounty.taker) : Guilds.partyMembers(viewer.getUUID());
        long share = 0L;
        long commission = 0L;

        if (guild != null) {
            Payout.Plan plan = Payout.plan(
                data,
                bounty,
                guild,
                members
            );
            commission = plan.commission();

            for (Payout.Share each : plan.shares()) {
                if (each.member().equals(viewer.getUUID())) {
                    share = each.paid();
                }
            }
        }

        return new BountyView(
            bounty,
            guild == null ? "" : guild.name,
            Guilds.nameOf(bounty.poster),
            bounty.taker == null ? "" : Guilds.nameOf(bounty.taker),
            inProgress && members.contains(viewer.getUUID()),
            members.size(),
            share,
            commission,
            bounty.goal == null ? count(
                viewer,
                bounty.proof.stack()
            ) : 0,
            Math.max(
                0L,
                bounty.expiryDay - today
            ));
    }

    private static void refund(
        MinecraftServer server,
        GuildData data,
        Bounty bounty,
        String reason
    ) {
        Guild guild = data.byId(bounty.guild);

        if (bounty.kind == BountyKind.QUEST) {
            if (guild == null) {
                LOG.warn(
                    "Quest {} lost guild {}; its {} Pice reward was not refunded.",
                    bounty.id,
                    bounty.guild,
                    bounty.reward
                );

                return;
            }

            GuildAccounts.move(
                server,
                guild,
                bounty.reward,
                "Quest refund: " + bounty.title + " (" + reason + ")"
            );

            return;
        }

        long day = Billing.today(server);
        String label = (guild == null ? "" : guild.name + ": ") + bounty.title + " (" + reason + ")";
        HistoryEntry entry = new HistoryEntry(
            day,
            HistoryCategory.PAYMENT,
            "",
            0,
            bounty.reward,
            0L,
            bounty.reward,
            label
        );
        String returned = Currency.format(bounty.reward);
        String message = bounty.title + " " + reason.toLowerCase() + ". " + returned + " returned to your wallet.";

        Payout.credit(
            server,
            bounty.poster,
            bounty.reward,
            entry,
            message
        );
    }

    static int count(
        ServerPlayer player,
        ItemStack template
    ) {
        int total = 0;
        Inventory inventory = player.getInventory();

        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);

            if (!stack.isEmpty() && ItemStack.isSameItemSameComponents(
                stack,
                template
            )) {
                total += stack.getCount();
            }
        }

        return total;
    }

    private static void remove(
        ServerPlayer player,
        ItemStack template,
        int amount
    ) {
        int left = amount;
        Inventory inventory = player.getInventory();

        for (int slot = 0; slot < inventory.getContainerSize() && left > 0; slot++) {
            ItemStack stack = inventory.getItem(slot);

            if (!stack.isEmpty() && ItemStack.isSameItemSameComponents(
                stack,
                template
            )) {
                int taken = Math.min(
                    left,
                    stack.getCount()
                );
                stack.shrink(taken);
                left -= taken;
            }
        }
    }
}

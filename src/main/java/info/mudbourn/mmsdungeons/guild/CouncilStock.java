package info.mudbourn.mmsdungeons.guild;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import info.mudbourn.mmsdungeons.config.GuildsConfig;
import info.mudbourn.mmsdungeons.corpse.Corpses;
import info.mudbourn.mmsdungeons.locator.Locators;
import info.mudbourn.mmseconomy.economy.Billing;
import info.mudbourn.mmseconomy.economy.ServerLibrary;
import info.mudbourn.mmseconomy.market.ServerBuyList;
import info.mudbourn.mmseconomy.market.ServerShop;
import info.mudbourn.mmseconomy.market.ServerShopCategory;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;

final class CouncilStock {

    private static final String PRICES = "/mms_dungeons_prices.json";
    private static final int SHIP_DAYS = 7;

    private record Price(
        long worth,
        int limit,
        ServerShopCategory category
    ) {
    }

    private CouncilStock() {
    }

    static List<Item> alwaysSold() {
        return List.of(
            Locators.LOCATOR,
            Corpses.RECOVERY_CROSS
        );
    }

    static long alwaysPrice(Item item) {
        if (item == Locators.LOCATOR) {
            return GuildsConfig.get().locatorPricePice;
        }

        return item == Corpses.RECOVERY_CROSS ? GuildsConfig.get().recoveryCrossPricePice : 0L;
    }

    static void start() {
        ServerShop.close();

        try (
            InputStream stream = CouncilStock.class.getResourceAsStream(PRICES);
            Reader reader = new InputStreamReader(
                stream,
                StandardCharsets.UTF_8
            )
        ) {
            Map<String, Price> prices = new Gson().fromJson(
                reader,
                new TypeToken<LinkedHashMap<String, Price>>() {
                }.getType()
            );
            Map<String, ServerBuyList.Entry> offered = new LinkedHashMap<>();

            prices.forEach((item, price) -> offered.put(
                item,
                new ServerBuyList.Entry(
                    price.worth(),
                    price.category(),
                    price.limit()
                )
            ));
            ServerBuyList.seed(
                "mms_dungeons",
                offered
            );
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    static void dayChange(
        MinecraftServer server,
        GuildData data
    ) {
        long today = Billing.today(server);

        if (data.stockDay < 0L || data.stockDay > today) {
            data.stockDay = today;
            data.setDirty();

            return;
        }

        ServerLibrary library = ServerLibrary.get(server);

        while (today - data.stockDay >= SHIP_DAYS) {
            library.view().forEach((item, count) -> library.take(
                item,
                count / 10L + (count % 10L == 0L ? 0L : 1L)
            ));
            data.stockDay += SHIP_DAYS;
            data.setDirty();

            if (library.view().isEmpty()) {
                data.stockDay = today - (today - data.stockDay) % SHIP_DAYS;
            }
        }
    }
}

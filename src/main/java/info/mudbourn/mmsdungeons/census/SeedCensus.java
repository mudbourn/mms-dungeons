package info.mudbourn.mmsdungeons.census;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import info.mudbourn.mmsdungeons.MmsDungeons;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinWorkerThread;
import java.util.concurrent.atomic.AtomicBoolean;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class SeedCensus {

    private static final Logger LOGGER = LoggerFactory.getLogger(MmsDungeons.MOD_ID);
    private static final AtomicBoolean RUNNING = new AtomicBoolean();
    private static final ForkJoinPool WORKERS = new ForkJoinPool(
        Math.max(
            1,
            Runtime.getRuntime().availableProcessors() / 2
        ),
        SeedCensus::worker,
        null,
        false
    );

    private static final int DEFAULT_SIZE = 8192;
    private static final int DEFAULT_STEP = 32;
    private static final int DEFAULT_SAVED_SIZE = 2048;
    private static final int MAX_SIZE = 32768;
    private static final int MAX_COLUMNS = 1024;

    private SeedCensus() {
    }

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> registerCommand(dispatcher));
    }

    private static ForkJoinWorkerThread worker(ForkJoinPool pool) {
        ForkJoinWorkerThread thread = ForkJoinPool.defaultForkJoinWorkerThreadFactory.newThread(pool);

        thread.setName("mms-seed-census-" + thread.getPoolIndex());

        thread.setPriority(Thread.MIN_PRIORITY);

        thread.setContextClassLoader(SeedCensus.class.getClassLoader());

        return thread;
    }

    private static void registerCommand(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("seedcensus")
            .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
            .executes(context -> seed(
                context,
                DEFAULT_SIZE,
                DEFAULT_STEP
            ))
            .then(Commands.literal("baseline")
                .executes(SeedCensus::baseline))
            .then(Commands.literal("saved")
                .executes(context -> saved(
                    context,
                    DEFAULT_SAVED_SIZE
                ))
                .then(size()
                    .executes(context -> saved(
                        context,
                        size(context)
                    ))))
            .then(size()
                .executes(context -> seed(
                    context,
                    size(context),
                    DEFAULT_STEP
                ))
                .then(Commands.argument(
                    "step",
                    IntegerArgumentType.integer(
                        4,
                        1024
                    )
                )
                    .executes(context -> seed(
                        context,
                        size(context),
                        IntegerArgumentType.getInteger(
                            context,
                            "step"
                        )
                    )))));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, Integer> size() {
        return Commands.argument(
            "size",
            IntegerArgumentType.integer(
                64,
                MAX_SIZE
            )
        );
    }

    private static int size(CommandContext<CommandSourceStack> context) {
        return IntegerArgumentType.getInteger(
            context,
            "size"
        );
    }

    private static CensusArea area(
        CommandSourceStack source,
        int size,
        int step
    ) {
        return new CensusArea(
            source.getLevel(),
            (int) Math.floor(source.getPosition().x),
            (int) Math.floor(source.getPosition().z),
            size,
            step
        );
    }

    private static Path file(
        ServerLevel level,
        String suffix
    ) {
        String name = level.dimension()
            .identifier()
            .toString()
            .replaceAll(
                "[:/]",
                "_"
            );

        return level.getServer()
            .getServerDirectory()
            .resolve("seed_census")
            .resolve(name + suffix);
    }

    private static int seed(
        CommandContext<CommandSourceStack> context,
        int size,
        int step
    ) {
        CommandSourceStack source = context.getSource();

        if (size / step > MAX_COLUMNS) {
            source.sendFailure(Component.literal("Use a step of at least " + Math.ceilDiv(
                size,
                MAX_COLUMNS
            ) + " for that size."));

            return 0;
        }

        CensusArea area = area(
            source,
            size,
            step
        );

        return run(
            source,
            "Sampling the seed in " + area.describe() + "...",
            file(
                area.level(),
                ".txt"
            ),
            () -> {
                CensusReport report = new CensusReport(area.describe());

                new BiomeSample(
                    area,
                    report
                ).run();

                new StructureSample(area.level()).run(
                    area,
                    report
                );

                report.save(file(
                    area.level(),
                    "_last.json"
                ));

                return report.lines(file(
                    area.level(),
                    "_baseline.json"
                ));
            }
        );
    }

    private static int saved(
        CommandContext<CommandSourceStack> context,
        int size
    ) {
        CommandSourceStack source = context.getSource();
        CensusArea area = area(
            source,
            size,
            DEFAULT_STEP
        );

        return run(
            source,
            "Comparing saved chunks with the seed in a " + size + " block square...",
            file(
                area.level(),
                "_saved.txt"
            ),
            () -> new SavedSample(area).run()
        );
    }

    private static int baseline(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        Path last = file(
            source.getLevel(),
            "_last.json"
        );

        if (!Files.exists(last)) {
            source.sendFailure(Component.literal("Run /seedcensus in this dimension first."));

            return 0;
        }

        try {
            Files.copy(
                last,
                file(
                    source.getLevel(),
                    "_baseline.json"
                ),
                StandardCopyOption.REPLACE_EXISTING
            );
        } catch (IOException error) {
            source.sendFailure(Component.literal("Could not save the baseline: " + error.getMessage()));

            return 0;
        }

        reply(
            source,
            "The last census of this dimension is now the baseline. Later runs over the same area show what changed."
        );

        return 1;
    }

    private static int run(
        CommandSourceStack source,
        String start,
        Path out,
        Callable<List<String>> work
    ) {
        if (!RUNNING.compareAndSet(
            false,
            true
        )) {
            source.sendFailure(Component.literal("A census is already running."));

            return 0;
        }

        reply(
            source,
            start
        );

        WORKERS.execute(() -> work(
            source,
            out,
            work
        ));

        return 1;
    }

    private static void work(
        CommandSourceStack source,
        Path out,
        Callable<List<String>> work
    ) {
        try {
            List<String> lines = work.call();

            Files.createDirectories(out.getParent());

            Files.write(
                out,
                lines
            );

            source.getServer().execute(() -> {
                CensusReport.summary(lines).forEach(line -> reply(
                    source,
                    line
                ));

                reply(
                    source,
                    "Full census written to " + out.toAbsolutePath()
                );
            });
        } catch (Throwable error) {
            LOGGER.error(
                "The seed census failed",
                error
            );

            source.getServer().execute(() -> source.sendFailure(Component.literal("The census failed: " + error)));
        } finally {
            RUNNING.set(false);
        }
    }

    private static void reply(
        CommandSourceStack source,
        String text
    ) {
        source.sendSuccess(
            () -> Component.literal(text),
            false
        );
    }
}

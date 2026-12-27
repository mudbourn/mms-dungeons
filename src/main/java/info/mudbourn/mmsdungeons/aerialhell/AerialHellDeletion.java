package info.mudbourn.mmsdungeons.aerialhell;

import fr.factionbedrock.aerialhell.Registry.Worldgen.AerialHellDimensions;
import info.mudbourn.mmsdungeons.mixin.features.ServerStorageAccessor;
import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

final class AerialHellDeletion {

    private static final Path DIMENSION = Path.of(
        "dimensions",
        "aerialhell",
        "aerial_hell"
    );

    private static final List<String> CHUNK_FOLDERS = List.of(
        "region",
        "entities",
        "poi"
    );

    private static final String OLD = ".old";

    private static final List<Path> PLACE_DATA = List.of(
        Path.of("data", "minecraft", "chunk_tickets.dat"),
        Path.of("data", "minecraft", "raids.dat"),
        Path.of("data", "minecraft", "mms_metro_computers.dat"),
        Path.of("data", "minecraft", "mms_metro_depots_aerialhell_aerial_hell.dat"),
        Path.of("data", "casinosound", "station.dat"),
        Path.of("data", "fishofthieves", "fishofthieves_bait_preserve.dat")
    );

    private AerialHellDeletion() {
    }

    static void delete(MinecraftServer server) throws IOException {
        Path world = server.getWorldPath(LevelResource.ROOT)
            .toAbsolutePath()
            .normalize();
        Path folder = ((ServerStorageAccessor) server).mmsDungeons$storageSource()
            .getDimensionPath(AerialHellDimensions.AERIAL_HELL_DIMENSION)
            .toAbsolutePath()
            .normalize();

        if (!folder.equals(world.resolve(DIMENSION))) {
            throw new IOException("Not Aerial Hell's folder in the world folder: " + folder);
        }

        if (!Files.exists(
            folder,
            LinkOption.NOFOLLOW_LINKS
        )) {
            return;
        }

        if (!folder.toRealPath().equals(world.toRealPath().resolve(DIMENSION))) {
            throw new IOException("Aerial Hell's folder is reached through a link: " + folder);
        }

        for (String name : CHUNK_FOLDERS) {
            deleteTree(folder.resolve(name + OLD));
        }

        setAside(folder);

        for (String name : CHUNK_FOLDERS) {
            deleteTree(folder.resolve(name + OLD));
        }

        for (Path file : PLACE_DATA) {
            deleteData(
                folder,
                file
            );
        }
    }

    private static void setAside(Path folder) throws IOException {
        List<String> moved = new ArrayList<>();

        try {
            for (String name : CHUNK_FOLDERS) {
                Path chunks = folder.resolve(name);

                if (Files.exists(
                    chunks,
                    LinkOption.NOFOLLOW_LINKS
                )) {
                    Files.move(
                        chunks,
                        folder.resolve(name + OLD)
                    );

                    moved.add(name);
                }
            }
        } catch (IOException e) {
            for (String name : moved) {
                Files.move(
                    folder.resolve(name + OLD),
                    folder.resolve(name)
                );
            }

            throw e;
        }
    }

    private static void deleteTree(Path root) throws IOException {
        if (!Files.exists(
            root,
            LinkOption.NOFOLLOW_LINKS
        )) {
            return;
        }

        if (Files.isSymbolicLink(root)) {
            throw new IOException("Refusing to delete through a link: " + root);
        }

        Files.walkFileTree(root, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(
                Path file,
                BasicFileAttributes attributes
            ) throws IOException {
                Files.delete(file);

                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(
                Path directory,
                IOException failure
            ) throws IOException {
                if (failure != null) {
                    throw failure;
                }

                Files.delete(directory);

                return FileVisitResult.CONTINUE;
            }
        });
    }

    private static void deleteData(
        Path folder,
        Path file
    ) throws IOException {
        Path target = folder.resolve(file);

        if (!Files.exists(
            target,
            LinkOption.NOFOLLOW_LINKS
        )) {
            return;
        }

        Path parent = folder.toRealPath().resolve(file.getParent());

        if (!target.getParent().toRealPath().equals(parent)) {
            throw new IOException("Refusing to delete through a link: " + target);
        }

        Files.delete(target);
    }
}

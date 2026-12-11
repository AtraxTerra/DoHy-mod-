package fr.atraxterra.dohy.client.gallery;

import fr.atraxterra.dohy.DoHy;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.AddPackFindersEvent;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Les packs de la galerie du clicker : chaque {@code .zip} (ou dossier de pack) du dossier
 * {@code dohy_galerie} du jeu est charge tout seul, toujours actif, comme un pack de
 * ressources que l'on ne peut pas oublier de cocher.
 *
 * <p>Les images et les videos de la galerie restent ainsi sur le PC du joueur : elles ne
 * passent ni par le serveur ni par le depot du mod, qui est public. Un nouveau pack
 * s'ajoute a cote des autres ; il compte au prochain demarrage, ou apres F3 + T.
 */
@EventBusSubscriber(value = Dist.CLIENT)
public final class GalleryPacks {

    public static final String FOLDER = "dohy_galerie";

    private static final String README = """
            Galerie du clicker de Berskar
            =============================

            Mets ici le pack de la galerie (fichier .zip) que l'on t'a donne. Il se charge tout
            seul au demarrage du jeu, ou avec F3 + T, sans passer par le menu des packs de
            ressources. Plusieurs packs peuvent cohabiter : chacun ajoute ses cartes.

            Les cartes que tu possedes se gagnent dans le clicker (/clicker, bouton GALERIE).
            """;

    private GalleryPacks() {
    }

    public static Path folder() {
        return FMLPaths.GAMEDIR.get().resolve(FOLDER);
    }

    @SubscribeEvent
    public static void onAddPackFinders(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.CLIENT_RESOURCES) {
            return;
        }
        event.addRepositorySource(consumer -> {
            Path folder = folder();
            try {
                Files.createDirectories(folder);
                Path readme = folder.resolve("LISEZMOI.txt");
                if (!Files.exists(readme)) {
                    Files.writeString(readme, README, StandardCharsets.UTF_8);
                }
                List<Path> entries;
                try (Stream<Path> listing = Files.list(folder)) {
                    entries = listing.sorted().toList();
                }
                for (Path path : entries) {
                    String name = path.getFileName().toString();
                    Pack.ResourcesSupplier supplier;
                    if (Files.isRegularFile(path) && name.toLowerCase(Locale.ROOT).endsWith(".zip")) {
                        supplier = new FilePackResources.FileResourcesSupplier(path);
                    } else if (Files.isDirectory(path) && Files.isRegularFile(path.resolve("pack.mcmeta"))) {
                        supplier = new PathPackResources.PathResourcesSupplier(path);
                    } else {
                        continue;
                    }
                    PackLocationInfo info = new PackLocationInfo(FOLDER + "/" + name,
                            Component.literal("Galerie Berskar : " + name), PackSource.BUILT_IN, Optional.empty());
                    Pack pack = Pack.readMetaAndCreate(info, supplier, PackType.CLIENT_RESOURCES,
                            new PackSelectionConfig(true, Pack.Position.TOP, false));
                    if (pack == null) {
                        DoHy.LOGGER.warn("Galerie : {} n'est pas un pack de ressources lisible", path);
                    } else {
                        consumer.accept(pack);
                        DoHy.LOGGER.info("Galerie : pack {} charge", name);
                    }
                }
            } catch (IOException | RuntimeException error) {
                DoHy.LOGGER.warn("Galerie : dossier {} illisible ({})", folder, error.toString());
            }
        });
    }
}

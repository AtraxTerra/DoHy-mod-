package fr.atraxterra.dohy.mine;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.spawn.SpawnApi;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * L'ancienne Mine ({@code dohy:mine}), remplacee le 2026-12-01 par les Grottes de Fallendor et les
 * Landes. La dimension reste enregistree, vide : un joueur deconnecte la-bas se reconnecte dans la
 * dimension sauvee, il en est ramene au spawn. Ses fichiers sont effaces au demarrage, comme
 * l'ancienne Mine effacait ses zones passees.
 */
@EventBusSubscriber
public final class LegacyMine {

    public static final ResourceKey<Level> DIMENSION =
            ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "mine"));

    private LegacyMine() {
    }

    public static boolean inLegacyMine(Entity entity) {
        return entity.level().dimension() == DIMENSION;
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && inLegacyMine(player)) {
            player.sendSystemMessage(Component.literal("La Mine a laisse place aux Grottes de Fallendor et aux Landes :"
                    + " va voir le contremaitre du spawn.").withStyle(ChatFormatting.GOLD));
            player.closeContainer();
            SpawnApi.backToPad(player);
        }
    }

    /** Avant l'ouverture des mondes : les regions de l'ancienne Mine, devenues inutiles, sont effacees. */
    @SubscribeEvent
    public static void onAboutToStart(ServerAboutToStartEvent event) {
        Path folder = event.getServer().getWorldPath(LevelResource.ROOT).resolve("dimensions")
                .resolve(DoHy.MOD_ID).resolve("mine");
        if (!Files.isDirectory(folder)) {
            return;
        }
        Pattern name = Pattern.compile("r\\.(-?\\d+)\\.(-?\\d+)\\.mca");
        int removed = 0;
        for (String sub : new String[] {"region", "entities", "poi"}) {
            Path dir = folder.resolve(sub);
            if (!Files.isDirectory(dir)) {
                continue;
            }
            try (Stream<Path> files = Files.list(dir)) {
                for (Path file : files.toList()) {
                    if (name.matcher(file.getFileName().toString()).matches()) {
                        Files.deleteIfExists(file);
                        removed++;
                    }
                }
            } catch (IOException error) {
                DoHy.LOGGER.warn("Ancienne Mine : menage incomplet dans {}", dir, error);
            }
        }
        if (removed > 0) {
            DoHy.LOGGER.info("Ancienne Mine : {} fichiers effaces", removed);
        }
    }
}

package fr.atraxterra.dohy.spawn;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.communaute.CommunityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Le PNJ d'un evenement communautaire au spawn ({@code NPCListener} de PalaCommunityEvent : le PNJ
 * dont le nom est celui de l'evenement ouvre son ecran), le temps de l'evenement : la boulangere
 * de la galette des rois en janvier, le capitaine en mars... Il se tient sur le parvis, de l'autre
 * cote de l'allee que le Pere Noel, pres de l'autel des offrandes (au village, de l'autre cote de
 * l'arrivee), tourne vers elle, sous deux enseignes : « EVENEMENT COMMUNAUTAIRE » et le nom de
 * l'evenement.
 *
 * <p>Comme le decor de Noel ({@link SpawnChristmas}) : il ne se pose que dans l'air libre, ce qu'il
 * remplace est garde et remis a la fin de l'evenement, et un spawn reconstruit repart sans lui (il
 * revient a la verification suivante).
 */
public final class SpawnCommunity {

    /** Ou il se tient (le sol sous ses pieds est a {@code y - 1}), et ou il regarde (90 : l'ouest). */
    record Spot(BlockPos npc, float facing) {
    }

    /**
     * Le parvis : a l'ouest de l'allee, en face du Pere Noel mais cinq blocs plus au sud (pas devant
     * l'autel des offrandes, qu'il cacherait), tourne vers l'est.
     */
    static final Spot PARVIS = new Spot(new BlockPos(-14, SpawnBuilder.FLOOR + 1, SpawnBuilder.ALTAR_Z + 5),
            270.0f);

    /** Le village : a l'ouest de l'arrivee, en face du Pere Noel, tourne vers elle. */
    static final Spot VILLAGE = new Spot(new BlockPos(77, SpawnBuilder.SQUARE + 1, SpawnBuilder.ARRIVAL_Z), 270.0f);

    /**
     * Le PNJ pose : l'edition de son evenement ({@code galette:2027}), vide sans PNJ, et ce que le
     * poste et les enseignes ont remplace.
     */
    public record Decor(String key, List<SpawnChristmas.Saved> undo) {
        public static final Decor NONE = new Decor("", List.of());
        public static final Codec<Decor> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("key").forGetter(Decor::key),
                SpawnChristmas.Saved.CODEC.listOf().fieldOf("undo").forGetter(Decor::undo)
        ).apply(instance, Decor::new));

        public boolean isNone() {
            return key.isEmpty();
        }
    }

    private SpawnCommunity() {
    }

    /** Toutes les cinq secondes, depuis {@link SpawnApi#tick} : l'evenement et le PNJ s'accordent. */
    static void tick(MinecraftServer server) {
        ServerLevel level = server.getLevel(DoHySpawn.DIMENSION);
        if (level == null || SpawnApi.building() || level.getData(DoHySpawn.BUILT.get()) != SpawnApi.target(server)) {
            return;
        }
        Optional<CommunityEvents.Edition> running = CommunityEvents.running();
        String key = running.map(CommunityEvents.Edition::key).orElse("");
        Decor decor = level.getData(DoHySpawn.COMMUNITY.get());
        if (!decor.isNone() && !decor.key().equals(key)) {
            remove(level, decor);
            decor = Decor.NONE;
        }
        if (running.isPresent() && decor.isNone()) {
            apply(level, running.get(), SpawnApi.village(server) ? VILLAGE : PARVIS);
        }
    }

    /** Un spawn reconstruit n'a plus le PNJ : ce qu'il gardait n'a plus de sens. */
    static void forget(ServerLevel level) {
        level.setData(DoHySpawn.COMMUNITY.get(), Decor.NONE);
    }

    private static void apply(ServerLevel level, CommunityEvents.Edition edition, Spot spot) {
        SpawnNpc.Role role = SpawnNpc.Role.ofEventTheme(edition.event().theme());
        if (role == null) {
            DoHy.LOGGER.warn("Spawn : pas de PNJ pour le theme {} de l'evenement {}", edition.event().theme(),
                    edition.event().id());
            level.setData(DoHySpawn.COMMUNITY.get(), new Decor(edition.key(), List.of()));
            return;
        }
        List<SpawnChristmas.Saved> undo = new ArrayList<>();
        BlockPos npc = spot.npc();
        int color = edition.event().titleColor() & 0xFFFFFF;
        label(level, npc.above(4), "EVENEMENT COMMUNAUTAIRE", 0xFFFFFF, 0.6f, undo);
        label(level, npc.above(3), edition.event().name().toUpperCase(Locale.ROOT), color, 1.0f, undo);
        boolean placed = false;
        if (level.getBlockState(npc).isAir() && level.getBlockState(npc.above()).isAir()) {
            undo.add(new SpawnChristmas.Saved(npc.asLong(), level.getBlockState(npc)));
            level.setBlock(npc, DoHySpawn.NPC_POST.get().defaultBlockState(), Block.UPDATE_CLIENTS);
            if (level.getBlockEntity(npc) instanceof NpcPostBlockEntity post) {
                post.set(role, spot.facing());
                placed = true;
            }
        } else {
            DoHy.LOGGER.warn("Spawn : pas de place pour le PNJ de l'evenement en {}", npc);
        }
        level.setData(DoHySpawn.COMMUNITY.get(), new Decor(edition.key(), List.copyOf(undo)));
        DoHy.LOGGER.info("Spawn : {} ({}) pose en {} pour l'evenement {}", role.title(), placed ? "PNJ" : "enseignes",
                npc, edition.key());
    }

    private static void label(ServerLevel level, BlockPos pos, String text, int color, float scale,
                              List<SpawnChristmas.Saved> undo) {
        if (!level.getBlockState(pos).isAir()) {
            DoHy.LOGGER.warn("Spawn : l'enseigne \"{}\" en {} gene un bloc, elle n'est pas posee", text, pos);
            return;
        }
        undo.add(new SpawnChristmas.Saved(pos.asLong(), level.getBlockState(pos)));
        level.setBlock(pos, DoHySpawn.HOLOGRAM.get().defaultBlockState(), Block.UPDATE_CLIENTS);
        if (level.getBlockEntity(pos) instanceof HologramBlockEntity hologram) {
            hologram.set(text, color, scale);
        }
    }

    private static void remove(ServerLevel level, Decor decor) {
        List<SpawnChristmas.Saved> undo = decor.undo();
        for (int index = undo.size() - 1; index >= 0; index--) {
            SpawnChristmas.Saved saved = undo.get(index);
            level.setBlock(BlockPos.of(saved.pos()), saved.state(), Block.UPDATE_CLIENTS);
        }
        level.setData(DoHySpawn.COMMUNITY.get(), Decor.NONE);
        DoHy.LOGGER.info("Spawn : PNJ de l'evenement {} retire ({} blocs remis)", decor.key(), undo.size());
    }
}

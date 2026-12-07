package fr.atraxterra.dohy.mine;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.spawn.DoHySpawn;
import fr.atraxterra.dohy.spawn.HologramBlockEntity;
import fr.atraxterra.dohy.spawn.SpawnApi;
import fr.atraxterra.dohy.spawn.SpawnTerminalBlock;
import fr.atraxterra.dohy.util.RealClock;
import fr.atraxterra.dohy.world.SpawnerBirth;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerSetSpawnEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Les Landes (dimension {@code dohy:landes}, demande du 2026-12-01) : « un monde overworld basique
 * avec Biomes O' Plenty (monde de farm en surface), avec des structures de spawner pour le metier
 * de chasseur ». Elles reprennent le calendrier de l'ancienne Mine, que les Grottes de Fallendor
 * remplacent.
 *
 * <h2>Le monde</h2>
 * Le generateur de l'overworld (type de dimension {@code minecraft:overworld}, biomes multi-noise
 * du preset overworld) : TerraBlender y ajoute les biomes de Biomes O' Plenty comme a l'overworld.
 * Les salles a spawner du Chasseur ({@link MineSpawnerRoomFeature}) et les minerais y sont poses
 * par des copies filtrees sur la dimension ({@link InDimensionFilter}) : le datapack de la Terre
 * retire les minerais du jeu, le zinc de Create et ceux de NTM NEXT de tous les biomes de
 * l'overworld, et les copies ne se posent qu'ici.
 *
 * <h2>Le calendrier (celui de l'ancienne Mine)</h2>
 * Une zone de 2 000 x 2 000 blocs, neuve a 5 h, 10 h, 15 h, 20 h et 1 h (heure de Paris) : chaque
 * tranche a la sienne, 20 000 blocs plus loin en x. Les joueurs presents sont prevenus dix, cinq
 * et une minute avant, puis ramenes au spawn ; les fichiers des zones passees sont effaces au
 * demarrage suivant. Un redemarrage ne remet rien a neuf : la plateforme d'arrivee de la tranche
 * est gardee sur la dimension.
 *
 * <h2>Les regles</h2>
 * <ul>
 *   <li>on y entre par le contremaitre du spawn ou {@code /landes} ; on en sort par la borne
 *       RETOUR de la plateforme ou {@code /spawn} ;</li>
 *   <li>mourir aux Landes ne fait rien perdre ({@link KeepOnDeath}) ;</li>
 *   <li>les creatures du monde apparaissent comme a l'overworld ; celles des spawners des salles,
 *       non (la regle de l'ancienne Mine, demandee le 2026-11-28) : on y vient casser les spawners
 *       au marteau des cavernes, pour leur ame et l'XP de Chasseur ;</li>
 *   <li>pas de point de reapparition aux Landes (lit, ancre) : la zone change ;</li>
 *   <li>on ne sort pas de la zone en cours.</li>
 * </ul>
 * La pierre donne de nouveau sa cobblestone : la regle de l'ancienne Mine (« la pierre ne donne
 * rien ») venait d'un monde tout en roche, qu'on creusait sans fin ; les Landes sont un monde de
 * surface.
 */
@EventBusSubscriber
public final class Landes {

    public static final ResourceKey<Level> DIMENSION =
            ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "landes"));

    /** La demi-largeur de la zone en cours : 2 000 x 2 000 blocs. */
    static final int HALF = 1000;
    /** L'heure de la premiere remise a neuf de la journee. */
    static final int RESET_HOUR = 5;
    /** Les remises a neuf, en heures apres 5 h : 5 h, 10 h, 15 h, 20 h et 1 h. */
    static final int[] RESET_OFFSETS = {0, 5, 10, 15, 20};
    /** L'ecart entre les zones de deux tranches. */
    static final int SPACING = 20_000;
    /** Les avertissements avant la remise a neuf, en minutes. */
    private static final int[] WARNINGS = {10, 5, 1};
    /** Les essais pour poser la plateforme au sec, autour du centre de la zone. */
    private static final int[][] PROBES = {{0, 0}, {64, 0}, {0, 64}, {-64, 0}, {0, -64}, {128, 128}, {-128, 128},
            {128, -128}, {-128, -128}, {256, 0}, {0, 256}, {-256, 0}, {0, -256}, {384, 384}, {-384, -384}};

    /**
     * Les secondes d'attente des chunks d'un essai avant de les charger d'un coup. Le repli ne sert
     * que si le serveur ne les fournit pas : la generation d'un essai prend quelques secondes.
     */
    private static final int PREPARE_TIMEOUT = 120;

    /** Les tranches avancees par {@code /fallendor admin landes remise}, pour essayer sans attendre l'heure. */
    private static int shift;

    private static long lastPeriod = Long.MIN_VALUE;
    private static long arrivalPeriod = Long.MIN_VALUE;
    private static BlockPos arrival;
    private static int warned = Integer.MAX_VALUE;
    private static int ticks;

    /*
     * La preparation de la plateforme et l'arrivee, sans bloquer le serveur (audit du 2026-12-07).
     * Avant, le premier joueur d'une tranche faisait generer les chunks de la zone neuve d'un coup,
     * sur le fil du serveur : 10 a 15 secondes de gel (« Can't keep up », 2, 3, 4 et 6 decembre).
     * Et a l'arrivee, le premier tick du joueur lisait le bloc sous ses pieds dans un chunk qui
     * n'etait plus charge : le serveur l'attendait derriere toute la generation de la zone autour du
     * joueur (11 s de gel en CI). Les chunks d'un essai sont maintenant demandes par un ticket,
     * generes a cote et lus quand ils sont prets ; ceux de la plateforme sont tenus charges avant et
     * pendant chaque arrivee.
     */
    /** La tranche dont la plateforme se prepare, ou {@code Long.MIN_VALUE}. */
    private static long preparing = Long.MIN_VALUE;
    /** L'essai en cours, dans {@link #PROBES}. */
    private static int probe;
    /** Aucun sol sec dans les essais : la plateforme va au premier, comme avant. */
    private static boolean firstProbe;
    /** Le chunk tenu par le ticket : celui de l'essai en cours, ou celui de la plateforme. */
    private static boolean holding;
    private static int heldX;
    private static int heldZ;
    private static int waited;
    /** La fin du ticket de la plateforme, en ticks du serveur ; pas de fin pendant une preparation. */
    private static long holdUntil = Long.MAX_VALUE;
    /** La plateforme reste chargee ce temps apres un depart : le joueur arrive sur des chunks prets. */
    private static final int ARRIVAL_HOLD = 200;
    /** Les joueurs qui ont demande les Landes : ils y vont des que la plateforme est posee et chargee. */
    private static final Set<UUID> WAITING = new LinkedHashSet<>();

    private Landes() {
    }

    // -- Le calendrier et la zone en cours ------------------------------------------------------

    /** La tranche des Landes : elle change a 5 h, 10 h, 15 h, 20 h et 1 h. */
    static long period() {
        return RealClock.slotKey(RESET_HOUR, RESET_OFFSETS) + shift;
    }

    /** Les minutes avant la prochaine remise a neuf : l'agenda de l'accueil. */
    public static long minutesUntilReset() {
        return RealClock.minutesUntilNextSlot(RESET_HOUR, RESET_OFFSETS);
    }

    /** L'heure de la prochaine remise a neuf, pour les messages et les ecrans (pause, liste des joueurs). */
    public static int nextResetHour() {
        return RealClock.nextSlot(RESET_HOUR, RESET_OFFSETS).getHour();
    }

    /** Le centre, en x, de la zone d'une tranche. */
    static int base(long period) {
        return 200_000 + (int) Math.floorMod(period, 500L) * SPACING;
    }

    public static ServerLevel level(MinecraftServer server) {
        return server.getLevel(DIMENSION);
    }

    public static boolean inLandes(Entity entity) {
        return entity.level().dimension() == DIMENSION;
    }

    /** Le centre de la zone en cours. */
    static BlockPos center() {
        return new BlockPos(base(period()), 0, 0);
    }

    static boolean contains(BlockPos middle, double x, double z) {
        return Math.abs(x - middle.getX()) <= HALF && Math.abs(z - middle.getZ()) <= HALF;
    }

    // -- Entrer, sortir -----------------------------------------------------------------------------

    /** Le contremaitre, ou {@code /landes} : vers la plateforme de la zone en cours. */
    public static void enter(ServerPlayer player) {
        ServerLevel level = level(player.level().getServer());
        if (level == null) {
            tell(player, "Les Landes n'existent pas dans ce monde.", ChatFormatting.RED);
            return;
        }
        if (inLandes(player)) {
            tell(player, "Tu es deja aux Landes.", ChatFormatting.GRAY);
            return;
        }
        BlockPos pad = built(level);
        boolean first = WAITING.add(player.getUUID());
        if (pad == null) {
            // la zone neuve se genere a cote : le joueur y va des que la plateforme est posee
            prepare(level);
            if (first) {
                tell(player, "Les Landes se preparent : tu y seras dans quelques secondes.", ChatFormatting.GOLD);
            }
            return;
        }
        if (!arrive(level, pad) && first) {
            tell(player, "Les Landes se chargent : tu y seras dans quelques secondes.", ChatFormatting.GOLD);
        }
    }

    /**
     * Les joueurs en attente partent sur la plateforme des que ses chunks sont charges, et le ticket
     * de la plateforme les tient charges pendant l'arrivee. Sans cela, le premier tick du joueur aux
     * Landes lisait le bloc sous ses pieds dans un chunk decharge, et le serveur l'attendait derriere
     * toute la generation de la zone autour du joueur.
     *
     * @return vrai si personne n'attend plus
     */
    private static boolean arrive(ServerLevel level, BlockPos pad) {
        if (WAITING.isEmpty()) {
            return true;
        }
        int chunkX = pad.getX() >> 4;
        int chunkZ = pad.getZ() >> 4;
        hold(level, chunkX, chunkZ);
        holdUntil = level.getServer().getTickCount() + (long) ARRIVAL_HOLD;
        if (!ready(level, chunkX, chunkZ)) {
            return false;
        }
        for (UUID id : List.copyOf(WAITING)) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);
            if (player != null && player.isAlive() && !inLandes(player)) {
                go(player, level, pad);
            }
        }
        WAITING.clear();
        return true;
    }

    private static void go(ServerPlayer player, ServerLevel level, BlockPos pad) {
        player.closeContainer();
        player.fallDistance = 0.0f;
        player.teleport(new TeleportTransition(level, new Vec3(pad.getX() + 0.5d, pad.getY(), pad.getZ() + 0.5d),
                Vec3.ZERO, 180.0f, 0.0f, TeleportTransition.DO_NOTHING));
        fr.atraxterra.dohy.world.SupportingBlockReset.clear(player);
        tell(player, "Les Landes : remise a neuf a " + nextResetHour() + " h.", ChatFormatting.GOLD);
        tell(player, "Sortie : la borne RETOUR ou /spawn.", ChatFormatting.GRAY);
    }

    /** La borne RETOUR de la plateforme, ou {@code /spawn} : vers la plateforme du spawn. */
    public static void leave(ServerPlayer player) {
        player.closeContainer();
        SpawnApi.backToPad(player);
    }

    /**
     * La plateforme de la tranche en cours, si elle est posee (en memoire, puis gardee sur la
     * dimension : un redemarrage ne la deplace pas) ; {@code null} sinon.
     */
    private static BlockPos built(ServerLevel level) {
        long period = period();
        if (arrival != null && arrivalPeriod == period) {
            return arrival;
        }
        LandesArrival saved = level.getData(DoHyLandes.ARRIVAL.get());
        if (saved.period() == period) {
            arrival = BlockPos.of(saved.pos());
            arrivalPeriod = period;
            return arrival;
        }
        return null;
    }

    /**
     * Lance la preparation de la plateforme de la tranche en cours : a la remise a neuf, au
     * demarrage, ou quand un joueur la demande. Rien si elle est posee ou deja en route.
     */
    private static void prepare(ServerLevel level) {
        long period = period();
        if (preparing == period || built(level) != null) {
            return;
        }
        release(level);
        preparing = period;
        probe = 0;
        firstProbe = false;
    }

    /**
     * La plateforme de la tranche : 7 x 7 en planches de sapin, au sec, pres du centre de la zone ;
     * quatre lanternes, la borne RETOUR au nord, le panneau au-dessus. Posee une fois par tranche.
     *
     * <p>Chaque seconde, un pas : demander les chunks de l'essai (un ticket de rayon 1, generes a
     * cote du fil du serveur), attendre qu'ils soient prets, regarder le sol. Au sec (ni eau, ni lave,
     * ni tronc, le feuillage ignore), la plateforme est posee et les joueurs en attente y vont ;
     * sinon, l'essai suivant. Sans sol sec nulle part, le premier essai, comme avant.
     */
    private static void advance(ServerLevel level) {
        if (preparing == Long.MIN_VALUE) {
            return;
        }
        if (preparing != period()) {
            // la tranche a change en route : on prepare la nouvelle
            preparing = Long.MIN_VALUE;
            prepare(level);
            return;
        }
        BlockPos middle = center();
        int[] offset = PROBES[firstProbe ? 0 : probe];
        int x = middle.getX() + offset[0];
        int z = middle.getZ() + offset[1];
        int chunkX = x >> 4;
        int chunkZ = z >> 4;
        if (!holding || heldX != chunkX || heldZ != chunkZ) {
            hold(level, chunkX, chunkZ);
            holdUntil = Long.MAX_VALUE;
            return;
        }
        if (!ready(level, chunkX, chunkZ)) {
            if (++waited < PREPARE_TIMEOUT) {
                return;
            }
            DoHy.LOGGER.warn("Landes : les chunks de l'essai {} ne viennent pas en {} s, charges d'un coup",
                    probe, PREPARE_TIMEOUT);
            level.getChunk(chunkX, chunkZ);
        }
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        BlockPos here = new BlockPos(x, y, z);
        if (!firstProbe) {
            BlockState top = level.getBlockState(here.below());
            boolean dry = !top.isAir() && top.getFluidState().isEmpty() && !top.is(BlockTags.LOGS)
                    && !top.is(BlockTags.LEAVES);
            if (!dry) {
                if (++probe >= PROBES.length) {
                    firstProbe = true;
                }
                return;
            }
        }
        long period = preparing;
        build(level, here, period);
        arrival = here;
        arrivalPeriod = period;
        level.setData(DoHyLandes.ARRIVAL.get(), new LandesArrival(period, here.asLong()));
        preparing = Long.MIN_VALUE;
        // le ticket de l'essai tient deja la plateforme : il sert a l'arrivee, puis se rend
        holdUntil = level.getServer().getTickCount() + (long) ARRIVAL_HOLD;
        DoHy.LOGGER.info("Landes : zone de la tranche {} autour de {} {}, plateforme en {}", period, middle.getX(),
                middle.getZ(), here.toShortString());
        arrive(level, here);
    }

    /** Pose le ticket (rayon 1) sur ce chunk, apres avoir rendu l'ancien s'il en tenait un autre. */
    private static void hold(ServerLevel level, int chunkX, int chunkZ) {
        if (holding && heldX == chunkX && heldZ == chunkZ) {
            return;
        }
        release(level);
        level.getChunkSource().addTicketWithRadius(TicketType.FORCED, new ChunkPos(chunkX, chunkZ), 1);
        holding = true;
        heldX = chunkX;
        heldZ = chunkZ;
        waited = 0;
    }

    /** Les chunks de l'essai et leurs voisins (la plateforme peut deborder) : prets, sans attendre. */
    private static boolean ready(ServerLevel level, int chunkX, int chunkZ) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (level.getChunkSource().getChunkNow(chunkX + dx, chunkZ + dz) == null) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Rend le ticket de l'essai en cours, ou de la plateforme. */
    private static void release(ServerLevel level) {
        if (holding) {
            level.getChunkSource().removeTicketWithRadius(TicketType.FORCED, new ChunkPos(heldX, heldZ), 1);
            holding = false;
        }
    }

    private static void build(ServerLevel level, BlockPos at, long period) {
        BlockState floor = Blocks.SPRUCE_PLANKS.defaultBlockState();
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                level.setBlock(at.offset(dx, -1, dz), floor, Block.UPDATE_ALL);
                for (int dy = 0; dy <= 5; dy++) {
                    BlockPos pos = at.offset(dx, dy, dz);
                    if (!level.getBlockState(pos).isAir()) {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                    }
                }
                for (int dy = -2; dy >= -4; dy--) {
                    BlockPos pos = at.offset(dx, dy, dz);
                    BlockState below = level.getBlockState(pos);
                    if (below.isAir() || !below.getFluidState().isEmpty()) {
                        level.setBlock(pos, Blocks.SPRUCE_PLANKS.defaultBlockState(), Block.UPDATE_ALL);
                    }
                }
            }
        }
        for (int dx = -3; dx <= 3; dx += 6) {
            for (int dz = -3; dz <= 3; dz += 6) {
                level.setBlock(at.offset(dx, 0, dz), Blocks.SPRUCE_FENCE.defaultBlockState(), Block.UPDATE_ALL);
                level.setBlock(at.offset(dx, 1, dz), Blocks.LANTERN.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
        level.setBlock(at.offset(0, 0, -3), DoHySpawn.TERMINAL.get().defaultBlockState()
                .setValue(SpawnTerminalBlock.FACING, Direction.SOUTH)
                .setValue(SpawnTerminalBlock.KIND, SpawnTerminalBlock.Kind.RETURN), Block.UPDATE_ALL);
        BlockPos sign = at.above(3);
        level.setBlock(sign, DoHySpawn.HOLOGRAM.get().defaultBlockState(), Block.UPDATE_CLIENTS);
        if (level.getBlockEntity(sign) instanceof HologramBlockEntity hologram) {
            hologram.set("Les Landes \u00B7 remise a neuf a " + nextResetHour() + " h", 0x22E558, 1.0f);
        }
    }

    // -- Chaque seconde : remise a neuf, avertissements, bords --------------------------------------

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (++ticks % 20 != 0) {
            return;
        }
        ServerLevel level = level(event.getServer());
        if (level == null) {
            return;
        }
        long period = period();
        if (lastPeriod == Long.MIN_VALUE) {
            lastPeriod = period;
            // au demarrage : la plateforme de la zone en cours se prepare d'avance, si elle manque
            prepare(level);
        }
        if (period != lastPeriod) {
            lastPeriod = period;
            warned = Integer.MAX_VALUE;
            for (ServerPlayer player : List.copyOf(level.players())) {
                tell(player, "Les Landes sont remises a neuf : une nouvelle zone vous attend.", ChatFormatting.RED);
                leave(player);
            }
            DoHy.LOGGER.info("Landes : remise a neuf (tranche {})", period);
            // la zone neuve se prepare tout de suite, a cote : le premier joueur n'attend pas
            prepare(level);
            return;
        }
        advance(level);
        if (preparing == Long.MIN_VALUE) {
            BlockPos pad = WAITING.isEmpty() ? null : built(level);
            if (pad != null) {
                arrive(level, pad);
            } else if (holding && WAITING.isEmpty() && event.getServer().getTickCount() > holdUntil) {
                release(level);
            }
        }
        long minutes = minutesUntilReset();
        for (int warning : WARNINGS) {
            if (minutes < warning && warning < warned) {
                warned = warning;
                for (ServerPlayer player : level.players()) {
                    tell(player, "Les Landes seront remises a neuf dans " + warning + " minute"
                            + (warning > 1 ? "s" : "") + " : ressors avant, ou tu seras ramene au spawn.",
                            ChatFormatting.GOLD);
                }
            }
        }
        BlockPos middle = center();
        for (ServerPlayer player : level.players()) {
            if (player.isCreative() || player.isSpectator() || contains(middle, player.getX(), player.getZ())) {
                continue;
            }
            int x = (int) Math.floor(Math.clamp(player.getX(), middle.getX() - HALF + 1.0d,
                    middle.getX() + HALF - 1.0d));
            int z = (int) Math.floor(Math.clamp(player.getZ(), middle.getZ() - HALF + 1.0d,
                    middle.getZ() + HALF - 1.0d));
            int y = Math.max((int) Math.floor(player.getY()),
                    level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z));
            player.teleportTo(x + 0.5d, y, z + 0.5d);
            tell(player, "C'est le bord des Landes.", ChatFormatting.RED);
        }
    }

    /** Reconnecte dans une zone qui a change depuis : retour au spawn. */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && inLandes(player)
                && !contains(center(), player.getX(), player.getZ())) {
            tell(player, "Les Landes ont ete remises a neuf pendant ton absence.", ChatFormatting.GOLD);
            leave(player);
        }
    }

    // -- Les regles --------------------------------------------------------------------------------

    /**
     * Les creatures des spawners des salles n'apparaissent pas (la regle de l'ancienne Mine) : on y
     * vient pour l'ame d'un spawner et l'XP de Chasseur. Celles du monde, si.
     */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().dimension() == DIMENSION
                && (SpawnerBirth.of(event.getEntity()) || SpawnerBirth.of(event.getEntity().getRootVehicle()))) {
            event.setCanceled(true);
        }
    }

    /** Pas de point de reapparition aux Landes : la zone change toutes les cinq heures. */
    @SubscribeEvent
    public static void onSetSpawn(PlayerSetSpawnEvent event) {
        if (!event.isForced() && event.getSpawnLevel() == DIMENSION) {
            event.setCanceled(true);
            if (event.getEntity() instanceof ServerPlayer player) {
                tell(player, "Pas de point de reapparition aux Landes : la zone change toutes les cinq heures.",
                        ChatFormatting.GRAY);
            }
        }
    }

    // -- Le menage au demarrage -----------------------------------------------------------------------

    /**
     * Avant l'ouverture des mondes : efface les fichiers des zones des tranches passees (regions,
     * entites, points d'interet). Seule la bande en cours est gardee, et seulement dans le dossier
     * des Landes.
     */
    @SubscribeEvent
    public static void onAboutToStart(ServerAboutToStartEvent event) {
        lastPeriod = Long.MIN_VALUE;
        arrivalPeriod = Long.MIN_VALUE;
        arrival = null;
        shift = 0;
        preparing = Long.MIN_VALUE;
        holding = false;
        holdUntil = Long.MAX_VALUE;
        WAITING.clear();
        Path folder = event.getServer().getWorldPath(LevelResource.ROOT).resolve("dimensions")
                .resolve(DoHy.MOD_ID).resolve("landes");
        if (!Files.isDirectory(folder)) {
            return;
        }
        int start = base(period());
        int minRegionX = Math.floorDiv(start - HALF, 512) - 1;
        int maxRegionX = Math.floorDiv(start + HALF, 512) + 1;
        int minRegionZ = Math.floorDiv(-HALF, 512) - 1;
        int maxRegionZ = Math.floorDiv(HALF, 512) + 1;
        int removed = 0;
        Pattern name = Pattern.compile("r\\.(-?\\d+)\\.(-?\\d+)\\.mca");
        for (String sub : new String[] {"region", "entities", "poi"}) {
            Path dir = folder.resolve(sub);
            if (!Files.isDirectory(dir)) {
                continue;
            }
            try (Stream<Path> files = Files.list(dir)) {
                for (Path file : files.toList()) {
                    Matcher match = name.matcher(file.getFileName().toString());
                    if (!match.matches()) {
                        continue;
                    }
                    int x = Integer.parseInt(match.group(1));
                    int z = Integer.parseInt(match.group(2));
                    if (x < minRegionX || x > maxRegionX || z < minRegionZ || z > maxRegionZ) {
                        Files.deleteIfExists(file);
                        removed++;
                    }
                }
            } catch (IOException error) {
                DoHy.LOGGER.warn("Landes : menage incomplet dans {}", dir, error);
            }
        }
        if (removed > 0) {
            DoHy.LOGGER.info("Landes : {} fichiers des zones passees effaces", removed);
        }
    }

    // -- L'administration : /fallendor admin landes ---------------------------------------------------

    public static LiteralArgumentBuilder<CommandSourceStack> admin() {
        return Commands.literal("landes")
                .then(Commands.literal("remise").executes(context -> {
                    shift++;
                    context.getSource().sendSuccess(() -> Component.literal(
                            "Landes remises a neuf a la main (tranche " + period() + ")."), true);
                    return 1;
                }))
                .then(Commands.literal("info").executes(context -> {
                    String where = preparing != Long.MIN_VALUE
                            ? "en preparation (essai " + (firstProbe ? 1 : probe + 1) + "/" + PROBES.length + ")"
                            : arrival == null || arrivalPeriod != period() ? "pas encore posee"
                            : arrival.toShortString();
                    context.getSource().sendSuccess(() -> Component.literal("Landes : tranche " + period()
                            + ", centre " + center().getX() + " 0, plateforme " + where + ", remise a neuf dans "
                            + minutesUntilReset() + " min, a " + nextResetHour() + " h."), false);
                    return 1;
                }));
    }

    private static void tell(ServerPlayer player, String text, ChatFormatting color) {
        player.sendSystemMessage(Component.literal(text).withStyle(color));
    }
}

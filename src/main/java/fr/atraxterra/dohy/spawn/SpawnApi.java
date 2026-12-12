package fr.atraxterra.dohy.spawn;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.earth.EarthData;
import fr.atraxterra.dohy.palamod.dungeon.ReturnPoint;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Aller au spawn, en revenir, et le construire quand il le faut.
 *
 * <p>La construction se fait par tranches, quelques milliers de blocs par
 * tick, pour ne pas figer le jeu : celui qui demande le spawn pendant ce temps
 * attend ou il est et y est envoye a la fin.
 */
public final class SpawnApi {

    /** Blocs poses par tick pendant la construction. */
    private static final int PER_TICK = 5000;
    /** Tranches de x videes par tick avant une reconstruction : environ 50 000 blocs lus chacune. */
    private static final int CLEAR_SLICES = 6;

    /** Largeur de la carte du monde dessinee au spawn, en blocs (la hauteur suit la carte). */
    private static final int MOSAIC_COLUMNS = 104;

    private static Job job;
    /** La carte du monde du spawn, et la carte de la Terre dont elle a ete tiree. */
    private static EarthData mapSource;
    private static int[][] mapMosaic;
    /** Le pays de chaque pixel de la carte du monde (0 : la mer), pour y dessiner les pays pris. */
    private static int[][] mapCountries;
    private static SpawnBuilder.MapSite mapSite;
    /** Le lieu pour lequel {@link #mapSite} a ete calcule : le village ou l'ancien dessin. */
    private static boolean mapVillage;
    /** Ceux qu'il faut envoyer au spawn au prochain tick : une connexion ou une reapparition n'est pas le moment. */
    private static final Set<UUID> ARRIVALS = new LinkedHashSet<>();

    private SpawnApi() {
    }

    /** Le dessin de la carte du monde, refait quand la carte de la Terre change ; {@code null} sans carte. */
    private static int[][] mosaic() {
        EarthData earth = EarthData.get();
        if (earth != mapSource) {
            mapSource = earth;
            mapMosaic = earth == null ? null : earth.mosaic(MOSAIC_COLUMNS);
            mapSite = null;
            mapCountries = null;
            if (mapMosaic != null) {
                mapCountries = new int[mapMosaic.length][];
                for (int row = 0; row < mapMosaic.length; row++) {
                    mapCountries[row] = new int[mapMosaic[row].length];
                    for (int column = 0; column < mapMosaic[row].length; column++) {
                        EarthData.Country country = mapMosaic[row][column] == 0 ? null
                                : earth.countryOfPixel(MOSAIC_COLUMNS, column, row);
                        mapCountries[row][column] = country == null ? 0 : country.id();
                    }
                }
            }
        }
        return mapMosaic;
    }

    /** Ou la carte du monde est posee dans le spawn ; {@code null} si ce monde n'a pas de carte de la Terre. */
    static SpawnBuilder.MapSite mapSite(MinecraftServer server) {
        int[][] mosaic = mosaic();
        boolean village = village(server);
        if (mosaic != null && (mapSite == null || mapVillage != village)) {
            mapSite = SpawnBuilder.site(mosaic, layout(village));
            mapVillage = village;
        }
        return mosaic == null ? null : mapSite;
    }

    /**
     * Le spawn est-il le village ? Oui des que la carte du village est posee dans le dossier du
     * monde ({@link SpawnVillage#FOLDER}) ; sinon, l'ancien dessin.
     */
    static boolean village(MinecraftServer server) {
        return SpawnVillage.present(server);
    }

    static SpawnBuilder.Layout layout(boolean village) {
        return village ? SpawnBuilder.VILLAGE : SpawnBuilder.BRUTALIST;
    }

    /** Ou sont les choses du spawn de ce serveur : l'arrivee, les tableaux, la carte du monde. */
    static SpawnBuilder.Layout layout(MinecraftServer server) {
        return layout(village(server));
    }

    /**
     * Le milieu de la cage de l'ascenseur des grottes, la ou l'on marche (le village, ou l'ancien
     * dessin) ; regarde le disque, a ne pas demander a chaque tick.
     */
    public static net.minecraft.core.BlockPos elevator(MinecraftServer server) {
        return layout(server).elevator();
    }

    /** Le pays dessine sous ce point de la dalle, ou {@code null} (la mer, ou hors de la carte). */
    static EarthData.Country countryOnMap(MinecraftServer server, double x, double z) {
        SpawnBuilder.MapSite site = mapSite(server);
        EarthData earth = EarthData.get();
        if (site == null || earth == null) {
            return null;
        }
        int column = site.column((int) Math.floor(x));
        int row = site.row((int) Math.floor(z));
        if (column < 0 || row < 0 || mapMosaic[row][column] == 0) {
            return null;
        }
        return earth.countryOfPixel(MOSAIC_COLUMNS, column, row);
    }

    /**
     * Les pays a prendre sur la carte du monde : ceux que tiennent des joueurs
     * en or, les capitales en rouge, le reste dans sa teinte. Ne touche qu'aux
     * pixels qui changent ; rien tant que le spawn n'est pas construit.
     */
    public static void paintNations(MinecraftServer server) {
        int[][] mosaic = mosaic();
        SpawnBuilder.MapSite site = mapSite(server);
        EarthData earth = EarthData.get();
        if (mosaic == null || site == null || earth == null || job != null) {
            return;
        }
        ServerLevel level = server.getLevel(DoHySpawn.DIMENSION);
        if (level == null || level.getData(DoHySpawn.BUILT.get()) != target(server)) {
            return;
        }
        Set<Integer> held = new java.util.HashSet<>();
        for (fr.atraxterra.dohy.earth.EarthNations.Held entry : fr.atraxterra.dohy.earth.EarthNations.ledger(server)
                .held()) {
            held.add(entry.country());
        }
        EarthData.Grid grid = earth.config().grid();
        int step = Math.max(1, grid.width() / MOSAIC_COLUMNS);
        Set<Integer> capitals = new java.util.HashSet<>();
        for (int[] capital : fr.atraxterra.dohy.earth.EarthNations.capitals(server)) {
            int column = Math.floorDiv(capital[0] - grid.minX(), grid.cell()) / step;
            int row = Math.floorDiv(capital[1] - grid.minZ(), grid.cell()) / step;
            if (row >= 0 && row < mosaic.length && column >= 0 && column < mosaic[row].length) {
                capitals.add(row << 12 | column);
            }
        }
        BlockState gold = Blocks.GOLD_BLOCK.defaultBlockState();
        BlockState red = Blocks.REDSTONE_BLOCK.defaultBlockState();
        int changed = 0;
        for (int row = 0; row < mosaic.length; row++) {
            for (int column = 0; column < mosaic[row].length; column++) {
                int tint = mosaic[row][column];
                if (tint == 0) {
                    continue;
                }
                BlockState wanted = capitals.contains(row << 12 | column) ? red
                        : held.contains(mapCountries[row][column]) ? gold : SpawnBuilder.mapTint(tint);
                BlockPos pos = site.pixel(column, row);
                if (!level.getBlockState(pos).equals(wanted)) {
                    level.setBlock(pos, wanted, Block.UPDATE_CLIENTS);
                    changed++;
                }
            }
        }
        if (changed > 0) {
            DoHy.LOGGER.info("Spawn : {} pixel(s) de la carte du monde redessines ({} pays pris, {} capitale(s))",
                    changed, held.size(), capitals.size());
        }
    }

    /**
     * La version du spawn que ce monde doit avoir : celle du dessin, plus mille
     * quand une carte de la Terre s'y ajoute — poser ou retirer le datapack
     * d'une carte fait donc redessiner le lieu. Le village a ses propres numeros, bien au-dela :
     * poser ou retirer sa carte, ou changer ce qui s'y pose, le fait reconstruire.
     */
    static int target(MinecraftServer server) {
        int map = mosaic() == null ? 0 : 1000;
        if (village(server)) {
            return 1_000_000 + SpawnVillage.VERSION * 10_000 + SpawnBuilder.VILLAGE_VERSION * 10 + map / 1000;
        }
        return SpawnBuilder.VERSION + map;
    }

    public static boolean inSpawn(net.minecraft.world.entity.Entity entity) {
        return entity.level().dimension() == DoHySpawn.DIMENSION;
    }

    /** La commande et la carte du menu : au spawn si l'on n'y est pas, retour sinon. */
    public static void toggle(ServerPlayer player) {
        if (inSpawn(player)) {
            leave(player);
        } else {
            enter(player);
        }
    }

    /**
     * Le spawn ne se rejoint que depuis les trois dimensions du jeu, les Grottes de Fallendor, les
     * Landes (et l'ancienne Mine, d'ou l'on est ramene), Arrakis et la farmland : ni d'un donjon, ni
     * d'une arene. Le selecteur de serveurs ({@link ServerSelector}) suit la meme regle.
     */
    static boolean reachable(ServerPlayer player) {
        return player.level().dimension() == Level.OVERWORLD || player.level().dimension() == Level.NETHER
                || player.level().dimension() == Level.END || fr.atraxterra.dohy.fallendor.Fallendor.inFallendor(player)
                || fr.atraxterra.dohy.mine.Landes.inLandes(player)
                || fr.atraxterra.dohy.mine.LegacyMine.inLegacyMine(player)
                || fr.atraxterra.dohy.arrakis.DoHyArrakis.onArrakis(player)
                || fr.atraxterra.dohy.farmland.Farmland.inFarmland(player);
    }

    /**
     * Depuis les grottes ou les Landes, vers la plateforme du spawn. Le point de retour reste celui
     * d'avant : la borne RETOUR du spawn ramene la ou l'on etait avant d'y descendre.
     */
    public static void backToPad(ServerPlayer player) {
        enter(player);
    }

    public static void enter(ServerPlayer player) {
        if (!reachable(player)) {
            tell(player, "Le spawn ne se rejoint pas d'ici.", ChatFormatting.RED);
            return;
        }
        MinecraftServer server = player.level().getServer();
        ServerLevel level = server.getLevel(DoHySpawn.DIMENSION);
        if (level == null) {
            tell(player, "Le spawn n'existe pas dans ce monde.", ChatFormatting.RED);
            return;
        }
        if (level.getData(DoHySpawn.BUILT.get()) != target(server)) {
            if (job == null) {
                start(level);
            }
            job.waiting.add(player.getUUID());
            tell(player, "Le spawn se construit, tu y seras envoye dans quelques secondes.", ChatFormatting.GOLD);
            return;
        }
        send(player, level);
    }

    private static void send(ServerPlayer player, ServerLevel level) {
        // depuis les grottes, les Landes, Arrakis ou la farmland, le point de retour reste celui
        // d'avant : la borne RETOUR ne doit pas devenir une navette gratuite vers Arrakis (ni vers la
        // farmland, ni vers une zone des Landes)
        if (!fr.atraxterra.dohy.fallendor.Fallendor.inFallendor(player)
                && !fr.atraxterra.dohy.mine.Landes.inLandes(player)
                && !fr.atraxterra.dohy.mine.LegacyMine.inLegacyMine(player)
                && !fr.atraxterra.dohy.arrakis.DoHyArrakis.onArrakis(player)
                && !fr.atraxterra.dohy.farmland.Farmland.inFarmland(player)) {
            player.setData(DoHySpawn.RETURN.get(), ReturnPoint.of(player));
        }
        player.closeContainer();
        toPad(player, level);
        tell(player, "Bienvenue au spawn. /spawn pour repartir.", ChatFormatting.GREEN);
    }

    /**
     * Pose le joueur au point d'arrivee : au centre de la plateforme, tourne vers le pont ; au
     * village, au sud de la place, tourne vers la halle.
     */
    static void toPad(ServerPlayer player, ServerLevel level) {
        SpawnBuilder.Layout layout = layout(level.getServer());
        player.fallDistance = 0.0f;
        player.teleport(new TeleportTransition(level, new Vec3(layout.x(), layout.y(), layout.z()), Vec3.ZERO,
                layout.yaw(), 0.0f, TeleportTransition.DO_NOTHING));
    }

    /**
     * Lance la construction. Qui est au spawn en est sorti (renvoye d'ou il venait) le temps des
     * travaux, et y revient a la fin : on ne reconstruit pas sous les pieds de quelqu'un.
     */
    private static void start(ServerLevel level) {
        job = new Job(level, level.getData(DoHySpawn.BUILT.get()) > 0);
        DoHy.LOGGER.info("Spawn : construction de la version {} ({})", job.version,
                job.importing != null ? "le village, " + job.importing.chunkCount() + " troncons de carte"
                        : job.plan.blocks().size() + " blocs");
        for (ServerPlayer player : List.copyOf(level.players())) {
            job.waiting.add(player.getUUID());
            leave(player);
            tell(player, "Le spawn se reconstruit : tu y reviendras dans quelques secondes.", ChatFormatting.GOLD);
        }
    }

    /** Ramene le joueur d'ou il venait. */
    public static void leave(ServerPlayer player) {
        if (!inSpawn(player)) {
            return;
        }
        sendBack(player);
    }

    /**
     * Le passeur, d'ou que l'on parte : la ou l'on etait avant le spawn. Depuis les grottes, les
     * Landes, la farmland ou Arrakis, le point de retour est encore celui d'avant le spawn (voir
     * {@link #send}) : y aller d'un coup revient a passer par la plateforme puis par le passeur.
     */
    static void sendBack(ServerPlayer player) {
        ReturnPoint point = player.getData(DoHySpawn.RETURN.get());
        player.setData(DoHySpawn.RETURN.get(), ReturnPoint.NONE);
        player.closeContainer();
        player.fallDistance = 0.0f;
        point.send(player);
    }

    private static void tell(ServerPlayer player, String text, ChatFormatting color) {
        player.sendSystemMessage(Component.literal(text).withStyle(color));
    }

    /** Envoie le joueur au spawn au prochain tick. */
    static void arriveSoon(ServerPlayer player) {
        ARRIVALS.add(player.getUUID());
    }

    /** Un tick : les arrivees en attente, les tableaux, puis la construction s'il y en a une en cours. */
    static void tick(MinecraftServer server) {
        if (!ARRIVALS.isEmpty()) {
            List<UUID> due = new ArrayList<>(ARRIVALS);
            ARRIVALS.clear();
            for (UUID id : due) {
                ServerPlayer player = server.getPlayerList().getPlayer(id);
                if (player != null && player.isAlive() && reachable(player)) {
                    enter(player);
                }
            }
        }
        SpawnBoards.tick(server);
        if (server.getTickCount() % 20 == 0) {
            // les etiquettes et les guichetiers des coins charges, meme hors de la distance de simulation
            HologramBlockEntity.upkeep();
            NpcPostBlockEntity.upkeep();
        }
        if (job == null && server.getTickCount() % 100 == 0) {
            // quelqu'un est dans un spawn d'une autre version (il s'y etait deconnecte) : on le refait
            ServerLevel spawn = server.getLevel(DoHySpawn.DIMENSION);
            if (spawn != null && !spawn.players().isEmpty()
                    && spawn.getData(DoHySpawn.BUILT.get()) != target(server)) {
                start(spawn);
                return;
            }
            // le decor de Noel, du 1er decembre au 6 janvier
            SpawnChristmas.tick(server);
            // le PNJ de l'evenement communautaire, le temps de l'evenement
            SpawnCommunity.tick(server);
        }
        if (job == null) {
            return;
        }
        if (job.step()) {
            Job done = job;
            job = null;
            done.level.setData(DoHySpawn.BUILT.get(), done.version);
            // la reconstruction a tout efface : le decor de Noel se repose a la verification suivante
            SpawnChristmas.forget(done.level);
            SpawnCommunity.forget(done.level);
            DoHy.LOGGER.info("Spawn : construit");
            paintNations(server);
            for (UUID id : done.waiting) {
                ServerPlayer player = server.getPlayerList().getPlayer(id);
                if (player != null && !inSpawn(player)) {
                    send(player, done.level);
                }
            }
        }
    }

    static void stop() {
        ARRIVALS.clear();
        HologramBlockEntity.LOADED.clear();
        NpcPostBlockEntity.LOADED.clear();
        job = null;
        SpawnChristmas.placedAt = -1L;
        mapSource = null;
        mapMosaic = null;
        mapCountries = null;
        mapSite = null;
        mapVillage = false;
    }

    /** Vrai tant qu'une construction est en cours. */
    public static boolean building() {
        return job != null;
    }

    /**
     * Une construction en cours : vider l'ancien, poser le nouveau, raccorder, etiqueter, poster
     * les PNJ. Au village, le nouveau vient en deux temps : le village recopie de sa carte
     * ({@link SpawnVillage.Import}), puis ce qui s'y pose, tire du terrain une fois la ({@link
     * SpawnBuilder#village}).
     */
    private static final class Job {
        private final ServerLevel level;
        /** La version en cours de construction : celle du moment ou la construction a commence. */
        private final int version;
        private final Set<UUID> waiting = new LinkedHashSet<>();
        private final List<BlockPos> shaped = new ArrayList<>();
        private SpawnVillage.Import importing;
        private SpawnBuilder.Plan plan;
        private ObjectIterator<Long2ObjectMap.Entry<BlockState>> placing;
        private boolean clearing;
        private int clearX = -SpawnBuilder.CLEAR_X;
        private int shapeIndex;
        private boolean labelled;

        Job(ServerLevel level, boolean rebuild) {
            this.level = level;
            this.version = target(level.getServer());
            if (village(level.getServer())) {
                this.importing = new SpawnVillage.Import(level, version);
            } else {
                this.plan = SpawnBuilder.plan(mosaic());
                this.placing = plan.blocks().long2ObjectEntrySet().iterator();
            }
            this.clearing = rebuild;
            if (rebuild) {
                // le decor d'un village precedent : retire avant ses murs, sinon il tomberait en objets
                int removed = 0;
                AABB volume = new AABB(-SpawnBuilder.CLEAR_X, SpawnBuilder.CLEAR_Y_MIN, SpawnBuilder.CLEAR_Z_MIN,
                        SpawnBuilder.CLEAR_X + 1, SpawnBuilder.CLEAR_Y_MAX + 1, SpawnBuilder.CLEAR_Z_MAX + 1);
                for (Entity entity : level.getEntities((Entity) null, volume, SpawnVillage::isDecor)) {
                    entity.discard();
                    removed++;
                }
                if (removed > 0) {
                    DoHy.LOGGER.info("Spawn : {} decor(s) du village precedent retire(s)", removed);
                }
            }
        }

        /** Avance d'un tick ; vrai quand tout est fini. */
        boolean step() {
            if (clearing) {
                clear();
                return false;
            }
            if (importing != null) {
                if (importing.step(PER_TICK)) {
                    importing = null;
                    plan = SpawnBuilder.village(mosaic(), level);
                    placing = plan.blocks().long2ObjectEntrySet().iterator();
                    DoHy.LOGGER.info("Spawn : la place du village ({} blocs, {} enseignes, {} guichetiers)",
                            plan.blocks().size(), plan.labels().size(), plan.npcs().size());
                }
                return false;
            }
            if (placing.hasNext()) {
                for (int count = 0; count < PER_TICK && placing.hasNext(); count++) {
                    Long2ObjectMap.Entry<BlockState> entry = placing.next();
                    BlockPos pos = BlockPos.of(entry.getLongKey());
                    BlockState state = entry.getValue();
                    level.setBlock(pos, state, Block.UPDATE_CLIENTS);
                    if (state.getBlock() instanceof IronBarsBlock || state.getBlock() instanceof WallBlock
                            || state.getBlock() instanceof FenceBlock) {
                        shaped.add(pos);
                    }
                }
                return false;
            }
            if (shapeIndex < shaped.size()) {
                // Barreaux, murets et barrieres : leur forme depend de leurs voisins, connus maintenant.
                for (int count = 0; count < PER_TICK && shapeIndex < shaped.size(); count++) {
                    BlockPos pos = shaped.get(shapeIndex++);
                    BlockState state = level.getBlockState(pos);
                    BlockState joined = Block.updateFromNeighbourShapes(state, level, pos);
                    if (joined != state) {
                        level.setBlock(pos, joined, Block.UPDATE_CLIENTS);
                    }
                }
                return false;
            }
            if (!labelled) {
                labelled = true;
                for (SpawnBuilder.Label label : plan.labels()) {
                    level.setBlock(label.pos(), DoHySpawn.HOLOGRAM.get().defaultBlockState(), Block.UPDATE_CLIENTS);
                    if (level.getBlockEntity(label.pos()) instanceof HologramBlockEntity hologram) {
                        hologram.set(label.text(), label.color(), label.scale());
                    }
                }
                // les guichetiers : chaque poste fait venir son PNJ a son premier tick
                for (SpawnBuilder.Npc npc : plan.npcs()) {
                    level.setBlock(npc.pos(), DoHySpawn.NPC_POST.get().defaultBlockState(), Block.UPDATE_CLIENTS);
                    if (level.getBlockEntity(npc.pos()) instanceof NpcPostBlockEntity post) {
                        post.set(npc.role(), npc.facing());
                    }
                }
                return false;
            }
            return true;
        }

        /**
         * Vide tout le volume ou une version du spawn a pu batir, quelques
         * tranches de x par tick : ce qui n'est pas dans le nouveau plan
         * redevient de l'air, pitons de l'ancien dessin compris. Le village, lui,
         * se repose sur un volume entierement vide.
         */
        private void clear() {
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            BlockState air = Blocks.AIR.defaultBlockState();
            for (int slice = 0; slice < CLEAR_SLICES && clearX <= SpawnBuilder.CLEAR_X; slice++, clearX++) {
                for (int z = SpawnBuilder.CLEAR_Z_MIN; z <= SpawnBuilder.CLEAR_Z_MAX; z++) {
                    for (int y = SpawnBuilder.CLEAR_Y_MIN; y <= SpawnBuilder.CLEAR_Y_MAX; y++) {
                        pos.set(clearX, y, z);
                        if (!level.getBlockState(pos).isAir()
                                && (plan == null || !plan.blocks().containsKey(pos.asLong()))) {
                            level.setBlock(pos, air, Block.UPDATE_CLIENTS | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS);
                        }
                    }
                }
            }
            if (clearX > SpawnBuilder.CLEAR_X) {
                clearing = false;
            }
        }
    }
}

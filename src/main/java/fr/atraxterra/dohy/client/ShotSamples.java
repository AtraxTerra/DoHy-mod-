package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.guide.ariane.Ariane;
import fr.atraxterra.dohy.spawn.DoHySpawn;
import fr.atraxterra.dohy.spawn.SpawnApi;
import fr.atraxterra.dohy.teammate.BotPlayer;
import fr.atraxterra.dohy.teammate.BotRecord;
import fr.atraxterra.dohy.teammate.PlayerBots;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.capabilities.Capabilities;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

/** Temporaire : l'elevage (v76). */
final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();

    private ShotSamples() {
    }

    private static ShotHarness.Shot server(String name, int extra, Consumer<ServerPlayer> action) {
        return new ShotHarness.Shot(name, () -> {
            ShotHarness.extraWait = extra;
            IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
            server.execute(() -> {
                try {
                    action.accept(host());
                } catch (Throwable t) {
                    LOG.error("dohy-shots: ECHEC serveur " + name, t);
                }
            });
            return null;
        });
    }

    private static ShotHarness.Shot client(String name, int extra, Runnable action) {
        return new ShotHarness.Shot(name, () -> {
            ShotHarness.extraWait = extra;
            try {
                action.run();
            } catch (Throwable t) {
                LOG.error("dohy-shots: ECHEC client " + name, t);
            }
            return null;
        });
    }

    private static void until(int cap, BooleanSupplier test) {
        int[] ticks = {0};
        ShotHarness.until = () -> {
            try {
                return ++ticks[0] > cap || test.getAsBoolean();
            } catch (RuntimeException error) {
                return ticks[0] > cap;
            }
        };
    }

    private static void command(ServerPlayer player, String command) {
        MinecraftServer server = player.level().getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
        LOG.info("dohy-shots: console /{}", command);
    }

    private static void as(ServerPlayer player, String command) {
        player.level().getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack(), command);
        LOG.info("dohy-shots: joueur /{}", command);
    }

    private static ServerPlayer host() {
        IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!(player instanceof BotPlayer)) {
                return player;
            }
        }
        return null;
    }

    private static BotPlayer bot() {
        IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
        return server.getPlayerList().getPlayerByName("Gaston") instanceof BotPlayer bot ? bot : null;
    }

    private static ServerLevel world() {
        return Minecraft.getInstance().getSingleplayerServer().overworld();
    }

    private static boolean open(BlockPos pos) {
        BlockState state = world().getBlockState(pos);
        return state.hasProperty(BlockStateProperties.OPEN) && state.getValue(BlockStateProperties.OPEN);
    }

    private static void report(String label) {
        BotPlayer bot = bot();
        ServerPlayer host = host();
        if (bot == null || host == null) {
            LOG.info("dohy-shots: {} : pas de Gaston", label);
            return;
        }
        BotRecord record = PlayerBots.record(bot.level().getServer(), bot.getUUID());
        LOG.info("dohy-shots: {} : Gaston a {} {} {}, ordre {}, poste {}, distance au joueur {}", label,
                String.format("%.1f", bot.getX()), String.format("%.1f", bot.getY()), String.format("%.1f", bot.getZ()),
                record == null ? "?" : record.order(), record == null ? "?" : record.post(),
                String.format("%.1f", Math.sqrt(bot.distanceToSqr(host))));
    }

    private static void teleport(ServerPlayer player, double x, double y, double z, float yaw, float pitch) {
        player.teleportTo(world(), x, y, z, Set.of(), yaw, pitch, false);
    }

    private static void aim(ServerPlayer player, Vec3 target) {
        player.lookAt(EntityAnchorArgument.Anchor.EYES, target);
    }

    private static ShotHarness.Shot talk(String name, String text, int extra) {
        return client(name, extra, () -> {
            LOG.info("dohy-shots: dit > {}", text);
            Minecraft.getInstance().player.connection.sendChat(text);
        });
    }

    private static void mind(String label) {
        BotPlayer bot = bot();
        if (bot == null) {
            return;
        }
        BotRecord record = PlayerBots.record(bot.level().getServer(), bot.getUUID());
        LOG.info("dohy-shots: {} : ce qu'il a vu {}", label, record == null ? "?" : record.mind().sights());
    }

    private static void bag(String label) {
        BotPlayer bot = bot();
        if (bot == null) {
            return;
        }
        StringBuilder text = new StringBuilder();
        for (int slot = 0; slot < bot.getInventory().getContainerSize(); slot++) {
            if (!bot.getInventory().getItem(slot).isEmpty()) {
                text.append(slot).append('=').append(bot.getInventory().getItem(slot)).append(' ');
            }
        }
        LOG.info("dohy-shots: {} : sac de Gaston {}", label, text);
    }


    private static final BlockPos CHEST = new BlockPos(498, -60, 500);
    private static final BlockPos FURNACE = new BlockPos(500, -60, 500);
    private static final BlockPos BARREL = new BlockPos(502, -60, 500);
    private static final BlockPos DRAWER = new BlockPos(505, -60, 500);
    private static final BlockPos FURNACE2 = new BlockPos(506, -60, 494);
    private static final BlockPos STORE = new BlockPos(492, -60, 497);
    private static final net.minecraft.world.phys.AABB PEN = new net.minecraft.world.phys.AABB(494.0d, -62.0d, 498.0d,
            507.0d, -55.0d, 509.0d);

    private static int cows() {
        return world().getEntitiesOfClass(net.minecraft.world.entity.animal.cow.Cow.class, PEN, cow -> cow.isAlive())
                .size();
    }

    private static int shorn() {
        return world().getEntitiesOfClass(net.minecraft.world.entity.animal.sheep.Sheep.class, PEN,
                sheep -> sheep.isAlive() && !sheep.isBaby() && !sheep.readyForShearing()).size();
    }

    private static int wool() {
        int count = 0;
        BotPlayer bot = bot();
        for (int slot = 0; bot != null && slot < 36; slot++) {
            if (bot.getInventory().getItem(slot).is(net.minecraft.tags.ItemTags.WOOL)) {
                count += bot.getInventory().getItem(slot).getCount();
            }
        }
        return count;
    }

    private static final BlockPos GATE = new BlockPos(500, -60, 499);
    private static final net.minecraft.world.phys.AABB AROUND = new net.minecraft.world.phys.AABB(470.0d, -62.0d,
            470.0d, 530.0d, -50.0d, 530.0d);

    /** Les vaches et les moutons sortis de l'enclos (le portillon reste ouvert ?). */
    private static int escaped() {
        return world().getEntitiesOfClass(net.minecraft.world.entity.animal.Animal.class, AROUND,
                animal -> animal.isAlive() && (animal instanceof net.minecraft.world.entity.animal.cow.Cow
                        || animal instanceof net.minecraft.world.entity.animal.sheep.Sheep)
                        && !(animal.getX() > 495.0d && animal.getX() < 506.0d && animal.getZ() > 499.0d
                        && animal.getZ() < 508.0d)).size();
    }

    private static int pigs() {
        return world().getEntitiesOfClass(net.minecraft.world.entity.animal.Animal.class, AROUND,
                pig -> pig.isAlive() && net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                        .getKey(pig.getType()).getPath().equals("pig")).size();
    }

    private static int chickens() {
        return world().getEntitiesOfClass(net.minecraft.world.entity.animal.chicken.Chicken.class, AROUND,
                chicken -> chicken.isAlive()).size();
    }

    private static final BlockPos DOOR = new BlockPos(481, -60, 489);

    private static boolean indoors() {
        BotPlayer bot = bot();
        return bot != null && bot.getX() > 480.0d && bot.getX() < 483.0d && bot.getZ() > 490.0d && bot.getZ() < 493.0d;
    }

    /** Ce qui traine encore par terre autour. */
    private static void leftovers(String label) {
        StringBuilder text = new StringBuilder();
        for (net.minecraft.world.entity.item.ItemEntity item : world().getEntitiesOfClass(
                net.minecraft.world.entity.item.ItemEntity.class, AROUND, item -> item.isAlive())) {
            text.append(item.getItem()).append(" a ").append(String.format("%.2f %.2f %.2f", item.getX(), item.getY(),
                    item.getZ())).append(" ; ");
        }
        LOG.info("dohy-shots: {} : par terre : {}", label, text);
        StringBuilder sheep = new StringBuilder();
        for (net.minecraft.world.entity.animal.sheep.Sheep one : world().getEntitiesOfClass(
                net.minecraft.world.entity.animal.sheep.Sheep.class, AROUND, one -> one.isAlive())) {
            sheep.append(String.format("%.2f %.2f %.2f", one.getX(), one.getY(), one.getZ())).append(" ; ");
        }
        LOG.info("dohy-shots: {} : moutons : {}", label, sheep);
    }

    private static void herd(String label) {
        LOG.info("dohy-shots: {} : vaches {}, moutons tondus {}, laine {}, lait {}, oeufs {}, cochons {}, poules {},"
                        + " sortis {}, portillon {}, ordre {}", label, cows(), shorn(), wool(),
                bagged(Items.MILK_BUCKET), bagged(Items.EGG), pigs(), chickens(), escaped(),
                open(GATE) ? "OUVERT" : "ferme", order());
        LOG.info("dohy-shots: {} : porte de la cabane {} ({}), Gaston dedans {}, portillon {}", label,
                open(DOOR) ? "OUVERTE" : "fermee", world().getBlockState(DOOR), indoors(), world().getBlockState(GATE));
        report(label);
        bag(label);
    }

    private static final BlockPos MILLSTONE = new BlockPos(493, -60, 500);
    private static final BlockPos DEPOT = new BlockPos(490, -60, 500);
    private static final BlockPos BASIN = new BlockPos(487, -60, 500);

    /** La fausse IA des essais : ce qu'elle repond (null : en panne). */
    private static void ai(java.util.function.Function<String, String> reply) {
        try {
            var field = Class.forName("fr.atraxterra.dohy.teammate.BotAi").getDeclaredField("TEST");
            field.setAccessible(true);
            field.set(null, reply);
        } catch (ReflectiveOperationException error) {
            LOG.error("dohy-shots: ECHEC ia", error);
        }
    }
    private static final BlockPos CRUSHER = new BlockPos(496, -60, 500);
    private static final BlockPos INSCRIBER = new BlockPos(493, -60, 500);
    private static final BlockPos SKY = new BlockPos(490, -60, 500);
    private static final BlockPos PALAFURNACE = new BlockPos(508, -60, 500);

    private static String order() {
        BotPlayer bot = bot();
        BotRecord record = bot == null ? null : PlayerBots.record(bot.level().getServer(), bot.getUUID());
        return record == null ? "?" : record.order() + " " + record.post().map(post -> post.pos().toShortString())
                .orElse("-");
    }

    private static int logs(BlockPos pos) {
        int count = 0;
        for (Item item : new Item[]{Items.OAK_LOG, Items.BIRCH_LOG, Items.SPRUCE_LOG}) {
            count += pos == null ? bagged(item) : has(pos, item);
        }
        return count;
    }

    /** Une reponse de l'IA, comme si elle venait d'arriver : ses actions se font. */
    private static void answer(ServerPlayer player, String raw, String answer) {
        try {
            Class<?> ai = Class.forName("fr.atraxterra.dohy.teammate.BotAi");
            var deliver = ai.getDeclaredMethod("deliver", MinecraftServer.class, java.util.UUID.class,
                    java.util.UUID.class, boolean.class, boolean.class, String.class, String.class, Throwable.class,
                    Runnable.class);
            deliver.setAccessible(true);
            LOG.info("dohy-shots: l'IA repond > {}", answer);
            deliver.invoke(null, player.level().getServer(), bot().getUUID(), player.getUUID(), false, true, raw,
                    answer, null, null);
        } catch (ReflectiveOperationException error) {
            LOG.error("dohy-shots: ECHEC ia", error);
        }
    }

    /** Le premier bloc de ce mod dont le nom contient ces morceaux (null : le mod n'est pas la). */
    private static String find(String namespace, String... parts) {
        for (Identifier id : BuiltInRegistries.BLOCK.keySet()) {
            if (!id.getNamespace().equals(namespace)) {
                continue;
            }
            boolean all = true;
            for (String part : parts) {
                all &= id.getPath().contains(part);
            }
            if (all) {
                return id.toString();
            }
        }
        return null;
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.getOptional(Identifier.tryParse(id)).orElse(Items.AIR);
    }

    /** Ce qu'il y a dans un bloc : ses cases s'il en a, sinon ce que montre la capacite d'objets. */
    private static String inside(BlockPos pos) {
        StringBuilder text = new StringBuilder(world().getBlockState(pos).getBlock().toString()).append(" : ");
        if (world().getBlockEntity(pos) instanceof Container container) {
            for (int slot = 0; slot < container.getContainerSize(); slot++) {
                if (!container.getItem(slot).isEmpty()) {
                    text.append(slot).append('=').append(container.getItem(slot)).append(' ');
                }
            }
            return text.toString();
        }
        var handler = world().getCapability(Capabilities.Item.BLOCK, pos, null);
        for (net.minecraft.core.Direction side : net.minecraft.core.Direction.values()) {
            if (handler == null) {
                handler = world().getCapability(Capabilities.Item.BLOCK, pos, side);
            }
        }
        if (handler == null) {
            return text.append("(pas de capacite)").toString();
        }
        for (int index = 0; index < handler.size(); index++) {
            if (!handler.getResource(index).isEmpty()) {
                text.append(index).append('=').append(handler.getAmountAsInt(index)).append(' ')
                        .append(handler.getResource(index).getItem()).append(' ');
            }
        }
        return text.toString();
    }

    private static int has(BlockPos pos, Item item) {
        int count = 0;
        if (world().getBlockEntity(pos) instanceof Container container) {
            for (int slot = 0; slot < container.getContainerSize(); slot++) {
                if (container.getItem(slot).is(item)) {
                    count += container.getItem(slot).getCount();
                }
            }
            return count;
        }
        var handler = world().getCapability(Capabilities.Item.BLOCK, pos, null);
        for (net.minecraft.core.Direction side : net.minecraft.core.Direction.values()) {
            if (handler == null) {
                handler = world().getCapability(Capabilities.Item.BLOCK, pos, side);
            }
        }
        if (handler != null) {
            for (int index = 0; index < handler.size(); index++) {
                if (handler.getResource(index).is(item)) {
                    count += handler.getAmountAsInt(index);
                }
            }
        }
        return count;
    }

    private static int bagged(Item item) {
        BotPlayer bot = bot();
        int count = 0;
        if (bot != null) {
            for (int slot = 0; slot < 36; slot++) {
                if (bot.getInventory().getItem(slot).is(item)) {
                    count += bot.getInventory().getItem(slot).getCount();
                }
            }
        }
        return count;
    }

    private static int owned(Item item) {
        ServerPlayer host = host();
        int count = 0;
        for (int slot = 0; host != null && slot < 36; slot++) {
            if (host.getInventory().getItem(slot).is(item)) {
                count += host.getInventory().getItem(slot).getCount();
            }
        }
        return count;
    }

    /** Une phrase dans le chat, puis on attend que ce soit fait (ou le delai). */
    private static ShotHarness.Shot ask(String name, String text, int cap, BooleanSupplier done) {
        return client(name, 50, () -> {
            LOG.info("dohy-shots: dit > {}", text);
            Minecraft.getInstance().player.connection.sendChat(text);
            if (done != null) {
                until(cap, done);
            }
        });
    }

    private static ShotHarness.Shot look(String name, BlockPos pos) {
        return server(name, 10, player -> aim(player, Vec3.atCenterOf(pos)));
    }

    private static ShotHarness.Shot state(String name, BlockPos... blocks) {
        return server(name, 5, player -> {
            for (BlockPos pos : blocks) {
                LOG.info("dohy-shots: {} : {}", name, inside(pos));
            }
            bag(name);
        });
    }

    static void register() {
        ShotHarness.SHOTS.add(server("b00_spawn", 300, player -> {
            command(player, "time set noon");
            command(player, "weather clear");
            player.setGameMode(GameType.SURVIVAL);
            SpawnApi.enter(player);
            Ariane.skip(player);
            ShotHarness.until = () -> Minecraft.getInstance().level != null
                    && Minecraft.getInstance().level.dimension() == DoHySpawn.DIMENSION;
        }));
        ShotHarness.SHOTS.add(server("b00_monde", 120, player -> {
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.setScreen(null));
            Ariane.skip(player);
            teleport(player, 0.5d, -60.0d, 0.5d, 0.0f, 10.0f);
        }));
        ShotHarness.SHOTS.add(server("t00_decor", 200, player -> {
            command(player, "time set noon");
            command(player, "gamerule minecraft:advance_time false");
            command(player, "weather clear");
            command(player, "difficulty peaceful");
            command(player, "gamerule minecraft:spawn_mobs false");
            teleport(player, 500.5d, -60.0d, 495.5d, 0.0f, 10.0f);
        }));
        // un enclos (un portillon devant), quatre vaches, quatre moutons ; un petit enclos SANS portillon
        // (deux cochons) ; deux poules entre quatre murs ; un coffre
        ShotHarness.SHOTS.add(server("t00b_enclos", 60, player -> {
            command(player, "fill 495 -60 499 505 -60 499 minecraft:oak_fence");
            command(player, "fill 495 -60 507 505 -60 507 minecraft:oak_fence");
            command(player, "fill 495 -60 500 495 -60 506 minecraft:oak_fence");
            command(player, "fill 505 -60 500 505 -60 506 minecraft:oak_fence");
            command(player, "setblock 500 -60 499 minecraft:oak_fence_gate[facing=north]");
            for (int index = 0; index < 4; index++) {
                command(player, "summon minecraft:cow " + (497 + index * 2) + " -60 502");
                command(player, "summon minecraft:sheep " + (497 + index * 2) + " -60 505");
            }
            command(player, "fill 509 -60 501 513 -60 501 minecraft:oak_fence");
            command(player, "fill 509 -60 505 513 -60 505 minecraft:oak_fence");
            command(player, "fill 509 -60 502 509 -60 504 minecraft:oak_fence");
            command(player, "fill 513 -60 502 513 -60 504 minecraft:oak_fence");
            command(player, "summon minecraft:pig 511 -60 503");
            command(player, "summon minecraft:pig 511 -60 503");
            command(player, "fill 487 -60 501 491 -59 501 minecraft:cobblestone");
            command(player, "fill 487 -60 505 491 -59 505 minecraft:cobblestone");
            command(player, "fill 487 -60 502 487 -59 504 minecraft:cobblestone");
            command(player, "fill 491 -60 502 491 -59 504 minecraft:cobblestone");
            command(player, "summon minecraft:chicken 489 -60 503");
            command(player, "summon minecraft:chicken 489 -60 503");
            // une cabane fermee par une porte en bois
            command(player, "fill 479 -60 489 483 -59 489 minecraft:cobblestone");
            command(player, "fill 479 -60 493 483 -59 493 minecraft:cobblestone");
            command(player, "fill 479 -60 490 479 -59 492 minecraft:cobblestone");
            command(player, "fill 483 -60 490 483 -59 492 minecraft:cobblestone");
            command(player, "setblock 481 -59 489 minecraft:air");
            command(player, "setblock 481 -60 489 minecraft:oak_door[half=lower,facing=north] strict");
            command(player, "setblock 481 -59 489 minecraft:oak_door[half=upper,facing=north] strict");
            command(player, "setblock 492 -60 497 minecraft:chest[facing=east]");
            command(player, "item replace block 492 -60 497 container.0 with minecraft:wheat 16");
            command(player, "item replace block 492 -60 497 container.1 with minecraft:shears 1");
            command(player, "item replace block 492 -60 497 container.2 with minecraft:bucket 3");
            command(player, "item replace block 492 -60 497 container.3 with minecraft:carrot 8");
            command(player, "item replace block 492 -60 497 container.4 with minecraft:wheat_seeds 8");
            as(player, "bot invoquer Gaston");
        }));
        ShotHarness.SHOTS.add(server("t01_depart", 100, player -> {
            command(player, "tp Gaston 501.5 -60 494.5");
            teleport(player, 500.5d, -60.0d, 495.5d, 0.0f, 10.0f);
            herd("depart");
        }));
        // nourrir : le ble au coffre, le portillon, puis deux par deux
        ShotHarness.SHOTS.add(ask("t02_nourris", "Gaston, nourris les vaches", 1800, () -> cows() >= 6));
        ShotHarness.SHOTS.add(server("t03_nourris", 20, player -> {
            herd("nourries");
            LOG.info("dohy-shots: coffre : {}", inside(STORE));
        }));
        ShotHarness.SHOTS.add(ask("t04_encore", "Gaston, nourris les vaches", 0, null));
        // tondre : les cisailles au coffre, la laine ramassee
        ShotHarness.SHOTS.add(ask("t05_tonds", "Gaston, tonds les moutons", 1800, () -> shorn() >= 4 && wool() >= 4));
        ShotHarness.SHOTS.add(server("t06_tonds", 20, player -> {
            herd("tondus");
            leftovers("tondus");
        }));
        // traire : deux seaux
        ShotHarness.SHOTS.add(ask("t07_trais", "Gaston, trais 2 vaches", 1200, () -> bagged(Items.MILK_BUCKET) >= 2));
        ShotHarness.SHOTS.add(server("t08_trais", 60, player -> {
            herd("traites");
            command(player, "summon minecraft:item 508.5 -60 488.5 {Item:{id:\"minecraft:egg\",count:3}}");
        }));
        // ramasser
        ShotHarness.SHOTS.add(ask("t09_oeufs", "Gaston, ramasse les oeufs", 900, () -> bagged(Items.EGG) >= 3));
        ShotHarness.SHOTS.add(server("t10_oeufs", 60, player -> herd("oeufs")));
        // la suite : la laine, de toutes les couleurs, au coffre ; puis reprise
        ShotHarness.SHOTS.add(ask("t11_range", "Gaston, mets la laine dans le coffre", 900, () -> wool() == 0));
        ShotHarness.SHOTS.add(server("t12_range", 20, player -> LOG.info("dohy-shots: coffre : {}", inside(STORE))));
        ShotHarness.SHOTS.add(ask("t12b_reprend", "Gaston, prends la laine dans le coffre", 900, () -> wool() >= 4));
        ShotHarness.SHOTS.add(server("t12c_reprend", 20, player -> {
            LOG.info("dohy-shots: coffre : {}", inside(STORE));
            herd("laine reprise");
        }));
        // l'IA : traire encore un seau
        ShotHarness.SHOTS.add(server("t13_ia", 0, player -> {
            answer(player, "Gaston, il me faudrait encore un seau de lait", "J'y vais. [trais: 1]");
            ShotHarness.until = () -> bagged(Items.MILK_BUCKET) >= 3;
        }));
        ShotHarness.SHOTS.add(server("t14_ia", 60, player -> herd("ia")));
        // un enclos sans portillon : par-dessus la barriere, il leur montre les carottes
        ShotHarness.SHOTS.add(ask("t15_cochons", "Gaston, nourris les cochons", 1800, () -> pigs() >= 3));
        ShotHarness.SHOTS.add(server("t16_cochons", 60, player -> herd("cochons")));
        // entre quatre murs : pas de chemin, il le dit
        ShotHarness.SHOTS.add(ask("t17_poules", "Gaston, nourris les poules", 1000, () -> chickens() >= 3));
        ShotHarness.SHOTS.add(server("t18_poules", 20, player -> herd("poules")));
        ShotHarness.SHOTS.add(ask("t19_champ", "Gaston, occupe-toi du champ", 0, null));
        ShotHarness.SHOTS.add(server("t20_champ", 10, player -> herd("champ")));
        // une porte en bois : il l'ouvre, passe, la referme ; pareil pour ressortir
        ShotHarness.SHOTS.add(ask("t21_cabane", "Gaston, va en 481 -60 491", 900, () -> indoors() && !open(DOOR)));
        ShotHarness.SHOTS.add(server("t22_cabane", 40, player -> herd("dans la cabane")));
        ShotHarness.SHOTS.add(ask("t23_sorti", "Gaston, suis-moi", 900, () -> {
            BotPlayer bot = bot();
            ServerPlayer host = host();
            return bot != null && host != null && bot.distanceToSqr(host) < 25.0d && !open(DOOR);
        }));
        ShotHarness.SHOTS.add(server("t24_sorti", 40, player -> herd("fin")));
    }
}

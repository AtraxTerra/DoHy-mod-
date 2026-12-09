package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.guide.ariane.Ariane;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;

/** Temporaire : le cache des motifs de banniere sur plusieurs fils (2026-12-09). */
public final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();

    private static final int X0 = 6400;
    private static final int Z0 = 6400;
    private static final int G = -60;
    private static final int THREADS = 8;
    private static final int ROUNDS = 400;
    private static final List<String> VERDICTS = new CopyOnWriteArrayList<>();

    private ShotSamples() {
    }

    private static ShotHarness.Shot server(String name, int extra, Consumer<ServerPlayer> action) {
        return new ShotHarness.Shot(name, () -> {
            ShotHarness.extraWait = extra;
            IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
            server.execute(() -> {
                try {
                    action.accept(server.getPlayerList().getPlayers().get(0));
                } catch (Throwable t) {
                    LOG.error("dohy-shots: ECHEC serveur " + name, t);
                    VERDICTS.add(name + " EXCEPTION");
                }
            });
            return null;
        });
    }

    /** Une etape sur le fil du client (celui du rendu). */
    private static ShotHarness.Shot client(String name, int extra, Runnable action) {
        return new ShotHarness.Shot(name, () -> {
            ShotHarness.extraWait = extra;
            try {
                action.run();
            } catch (Throwable t) {
                LOG.error("dohy-shots: ECHEC client " + name, t);
                VERDICTS.add(name + " EXCEPTION");
            }
            return null;
        });
    }

    private static void command(ServerPlayer player, String command) {
        MinecraftServer server = player.level().getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    private static void verdict(String name, boolean ok, String detail) {
        LOG.info("dohy-shots: BANNIERES {} {} -> {}", name, detail, ok ? "OK" : "ECHEC");
        VERDICTS.add(name + " " + (ok ? "OK" : "ECHEC"));
    }

    private static void look(ServerPlayer player, double ex, double ey, double ez, double tx, double ty, double tz) {
        double dx = tx - ex;
        double dy = ty - ey;
        double dz = tz - ez;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        command(player, String.format(Locale.ROOT, "tp %s %.3f %.3f %.3f %.2f %.2f", player.getName().getString(),
                ex, ey - 1.62d, ez, yaw, pitch));
    }

    private static void clear(ServerLevel level, int x0, int x1, int z0, int z1) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                for (int y = G; y < G + 12; y++) {
                    level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
                level.setBlock(new BlockPos(x, G - 1, z), Blocks.SMOOTH_STONE.defaultBlockState(),
                        Block.UPDATE_CLIENTS);
            }
        }
    }

    private static void hud(boolean hide) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            try {
                Field f = mc.options.getClass().getField("hideGui");
                f.setBoolean(mc.options, hide);
            } catch (ReflectiveOperationException error) {
                LOG.warn("dohy-shots: hideGui", error);
            }
        });
    }

    private static Field sheets(String name) throws ReflectiveOperationException {
        Field f = Sheets.class.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static List<Holder.Reference<BannerPattern>> patterns() {
        return Minecraft.getInstance().level.registryAccess().lookupOrThrow(Registries.BANNER_PATTERN)
                .listElements().toList();
    }

    /**
     * La course : {@code THREADS} fils demandent tous les motifs, chacun dans son ordre, au meme instant,
     * le cache vide a chaque tour. Rend les exceptions, les tours au mauvais compte et les fils bloques.
     */
    private static String race(Map<?, ?> cache, boolean shield, List<Holder.Reference<BannerPattern>> patterns)
            throws InterruptedException {
        AtomicInteger failures = new AtomicInteger();
        AtomicInteger wrong = new AtomicInteger();
        AtomicReference<String> first = new AtomicReference<>();
        long expected = patterns.stream().map(p -> p.value().assetId()).distinct().count();
        CyclicBarrier start = new CyclicBarrier(THREADS, cache::clear);
        CyclicBarrier end = new CyclicBarrier(THREADS, () -> {
            if (cache.size() != expected) {
                wrong.incrementAndGet();
            }
        });
        List<Thread> workers = new ArrayList<>();
        for (int t = 0; t < THREADS; t++) {
            List<Holder.Reference<BannerPattern>> order = new ArrayList<>(patterns);
            Collections.shuffle(order, new Random(t * 7919L + 13L));
            Thread worker = new Thread(() -> {
                for (int round = 0; round < ROUNDS; round++) {
                    try {
                        start.await(5, TimeUnit.SECONDS);
                    } catch (Exception broken) {
                        return;
                    }
                    for (Holder<BannerPattern> pattern : order) {
                        try {
                            if (shield) {
                                Sheets.getShieldSprite(pattern);
                            } else {
                                Sheets.getBannerSprite(pattern);
                            }
                        } catch (RuntimeException error) {
                            failures.incrementAndGet();
                            first.compareAndSet(null, error.getClass().getSimpleName());
                        }
                    }
                    try {
                        end.await(5, TimeUnit.SECONDS);
                    } catch (Exception broken) {
                        return;
                    }
                }
            }, "dohy-course-" + t);
            worker.setDaemon(true);
            workers.add(worker);
        }
        long t0 = System.nanoTime();
        workers.forEach(Thread::start);
        for (Thread worker : workers) {
            worker.join(30_000L);
        }
        long stuck = workers.stream().filter(Thread::isAlive).count();
        return String.format(Locale.ROOT, "%d %d %d %s %d ms %d motifs", failures.get(), wrong.get(), stuck,
                first.get(), (System.nanoTime() - t0) / 1_000_000L, expected);
    }

    private static boolean clean(String result) {
        return result.startsWith("0 0 0 ");
    }

    private static String flywheel() {
        StringBuilder out = new StringBuilder("vanillate=").append(ModList.get().isLoaded("vanillate"))
                .append(" crankshaft=").append(ModList.get().isLoaded("crankshaft"));
        try {
            Class<?> manager = Class.forName("dev.engine_room.flywheel.api.backend.BackendManager");
            for (Method method : manager.getMethods()) {
                if (method.getParameterCount() == 0 && (method.getName().equals("isBackendOn")
                        || method.getName().equals("currentBackend"))) {
                    out.append(' ').append(method.getName()).append('=').append(method.invoke(null));
                }
            }
        } catch (ReflectiveOperationException | LinkageError error) {
            out.append(" flywheel ? ").append(error);
        }
        return out.toString();
    }

    private static ItemStack banner(List<Holder.Reference<BannerPattern>> all, int i, DyeColor base) {
        ItemStack stack = new ItemStack(Items.BANNER.pick(base));
        BannerPatternLayers.Builder layers = new BannerPatternLayers.Builder();
        for (int k = 0; k < 3; k++) {
            layers.add(all.get((i * 3 + k) % all.size()), DyeColor.values()[(i + k * 5 + 1) % 16]);
        }
        stack.set(DataComponents.BANNER_PATTERNS, layers.build());
        return stack;
    }

    static void register() {
        ShotHarness.SHOTS.add(server("c_depart", 60, player -> {
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.setScreen(null));
            Ariane.skip(player);
            command(player, "time set noon");
            command(player, "weather clear");
            command(player, "difficulty easy");
            command(player, "gamerule advance_time false");
            command(player, "gamerule spawn_mobs false");
            player.getInventory().clearContent();
            player.setGameMode(GameType.CREATIVE);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            hud(true);
            clear((ServerLevel) player.level(), X0 - 9, X0 + 9, Z0 - 6, Z0 + 14);
            look(player, X0 + 0.5d, G + 2.6d, Z0 - 2.5d, X0 + 0.5d, G + 1.2d, Z0 + 7.0d);
        }));
        // Les deux caches de Sheets sont-ils devenus surs entre fils ?
        ShotHarness.SHOTS.add(client("c_caches", 10, () -> {
            try {
                Object banner = sheets("BANNER_SPRITES").get(null);
                Object shield = sheets("SHIELD_SPRITES").get(null);
                verdict("caches", banner instanceof ConcurrentHashMap && shield instanceof ConcurrentHashMap,
                        banner.getClass().getSimpleName() + " / " + shield.getClass().getSimpleName());
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException(error);
            }
        }));
        // Le temoin : la meme course sur une HashMap comme celle du jeu, puis la vraie, sure
        ShotHarness.SHOTS.add(client("c_course", 10, () -> {
            try {
                List<Holder.Reference<BannerPattern>> all = patterns();
                Field banner = sheets("BANNER_SPRITES");
                Object safe = banner.get(null);
                String control;
                try {
                    banner.set(null, new HashMap<>());
                    control = race((Map<?, ?>) banner.get(null), false, all);
                } finally {
                    banner.set(null, safe);
                }
                verdict("temoin", !clean(control), "HashMap du jeu : " + control);
                String banners = race((Map<?, ?>) banner.get(null), false, all);
                String shields = race((Map<?, ?>) sheets("SHIELD_SPRITES").get(null), true, all);
                verdict("course", clean(banners) && clean(shields),
                        "bannieres : " + banners + " ; boucliers : " + shields);
            } catch (ReflectiveOperationException | InterruptedException error) {
                throw new IllegalStateException(error);
            }
        }));
        // Les caches vides, puis seize husks qui tiennent une banniere et un bouclier a motifs
        ShotHarness.SHOTS.add(client("c_vide", 5, () -> {
            try {
                ((Map<?, ?>) sheets("BANNER_SPRITES").get(null)).clear();
                ((Map<?, ?>) sheets("SHIELD_SPRITES").get(null)).clear();
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException(error);
            }
            LOG.info("dohy-shots: BANNIERES {}", flywheel());
        }));
        ShotHarness.SHOTS.add(server("c_porteurs", 100, player -> {
            ServerLevel level = (ServerLevel) player.level();
            List<Holder.Reference<BannerPattern>> all = level.registryAccess()
                    .lookupOrThrow(Registries.BANNER_PATTERN).listElements().toList();
            int placed = 0;
            for (int i = 0; i < 16; i++) {
                Mob mob = EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
                if (mob == null) {
                    continue;
                }
                mob.setNoAi(true);
                mob.setSilent(true);
                mob.setPersistenceRequired();
                mob.setItemSlot(EquipmentSlot.MAINHAND, banner(all, i, DyeColor.values()[i % 16]));
                ItemStack shield = new ItemStack(Items.SHIELD);
                shield.set(DataComponents.BANNER_PATTERNS, banner(all, i + 7, DyeColor.WHITE)
                        .get(DataComponents.BANNER_PATTERNS));
                shield.set(DataComponents.BASE_COLOR, DyeColor.values()[(i + 3) % 16]);
                mob.setItemSlot(EquipmentSlot.OFFHAND, shield);
                double x = X0 - 3.0d + (i % 4) * 2.2d;
                double z = Z0 + 3.0d + (i / 4) * 2.4d;
                mob.snapTo(x, G, z, 180.0f, 0.0f);
                mob.setYHeadRot(180.0f);
                mob.setYBodyRot(180.0f);
                placed += level.addFreshEntity(mob) ? 1 : 0;
            }
            verdict("porteurs", placed == 16, placed + " husks, " + all.size() + " motifs");
        }));
        ShotHarness.SHOTS.add(server("p_porteurs", 120, player -> {
        }));
        ShotHarness.SHOTS.add(client("c_fin", 20, () -> {
            try {
                int banners = ((Map<?, ?>) sheets("BANNER_SPRITES").get(null)).size();
                int shields = ((Map<?, ?>) sheets("SHIELD_SPRITES").get(null)).size();
                verdict("rendu", banners > 0 && shields > 0, "le client tient ; motifs ranges au rendu : "
                        + banners + " de banniere, " + shields + " de bouclier ; " + flywheel());
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException(error);
            }
            hud(false);
            LOG.info("dohy-shots: VERDICTS {}", String.join(" | ", VERDICTS));
        }));
    }
}

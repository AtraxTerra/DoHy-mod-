package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.client.ui.screen.MenuScreen;
import fr.atraxterra.dohy.economy.Economy;
import fr.atraxterra.dohy.faction.FactionApi;
import fr.atraxterra.dohy.faction.enterprise.Enterprises;
import fr.atraxterra.dohy.faction.enterprise.Holdings;
import fr.atraxterra.dohy.faction.enterprise.Law;
import fr.atraxterra.dohy.faction.market.WorldMarket;
import fr.atraxterra.dohy.faction.market.WorldMarketMenu;
import fr.atraxterra.dohy.palamod.PalaBlocks;
import fr.atraxterra.dohy.palamod.PalaItems;
import fr.atraxterra.dohy.palamod.defense.DefenseGate;
import fr.atraxterra.dohy.palamod.pillage.DynamiteEntity;
import fr.atraxterra.dohy.palamod.pillage.PalaPillage;
import fr.atraxterra.dohy.palamod.smeltery.GrinderModifier;
import fr.atraxterra.dohy.palamod.smeltery.PalaSmeltery;
import fr.atraxterra.dohy.palamod.smeltery.ToolModifiers;
import fr.atraxterra.dohy.underground.DoHyUnderground;
import fr.atraxterra.dohy.world.PlacedBlocks;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.slf4j.Logger;

/** Temporaire : la Fortune du marteau, la dynamite sans palier, les caisses au marche international. */
final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();
    private static final int TRIALS = 400;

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
                }
            });
            return null;
        });
    }

    /** Un menu ouvert par le serveur ; la capture attend l'ecran, puis defile de {@code scroll}. */
    private static ShotHarness.Shot serverMenu(String name, int extra, double scroll, Consumer<ServerPlayer> action) {
        ShotHarness.Shot base = server(name, extra, action);
        return new ShotHarness.Shot(name, () -> {
            net.minecraft.client.gui.screens.Screen opened = base.screen().get();
            int[] parked = {0};
            ShotHarness.until = () -> {
                if (Minecraft.getInstance().gui.screen() instanceof MenuScreen) {
                    cursor(4, 4);
                    if (++parked[0] == 3 && scroll != 0) {
                        scroll(scroll);
                    }
                    return parked[0] >= 10;
                }
                return false;
            };
            return opened;
        });
    }

    private static void command(ServerPlayer player, String command) {
        MinecraftServer server = player.level().getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    private static void cursor(double x, double y) {
        var handler = Minecraft.getInstance().mouseHandler;
        try {
            var xpos = handler.getClass().getDeclaredField("xpos");
            var ypos = handler.getClass().getDeclaredField("ypos");
            xpos.setAccessible(true);
            ypos.setAccessible(true);
            xpos.setDouble(handler, x);
            ypos.setDouble(handler, y);
        } catch (ReflectiveOperationException e) {
            LOG.warn("dohy-shots: souris non deplacee", e);
        }
    }

    private static void scroll(double amount) {
        try {
            var screen = Minecraft.getInstance().gui.screen();
            var field = screen.getClass().getDeclaredField("content");
            field.setAccessible(true);
            Object content = field.get(screen);
            var method = content.getClass().getMethod("mouseScrolled", double.class, double.class, double.class);
            method.setAccessible(true);
            method.invoke(content, 0.0, 0.0, amount);
        } catch (Throwable t) {
            LOG.error("dohy-shots: ECHEC defilement", t);
        }
    }

    // -- La Fortune du marteau ----------------------------------------------------------------

    private static ItemStack enchanted(ServerLevel level, ItemStack stack, net.minecraft.resources.ResourceKey<
            net.minecraft.world.item.enchantment.Enchantment> key, int value) {
        level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(key)
                .ifPresent(holder -> stack.enchant(holder, value));
        return stack;
    }

    private static ItemStack modified(ItemStack stack, GrinderModifier... modifiers) {
        stack.set(PalaSmeltery.MODIFIERS.get(), new ToolModifiers(3, List.of(modifiers)));
        return stack;
    }

    /** Casse {@link #TRIALS} fois ce bloc avec cet outil, par la chute des objets ; rend les objets tombes. */
    private static Map<String, Integer> breakMany(ServerPlayer player, BlockPos pos, BlockState state, ItemStack tool,
                                                  boolean placed) {
        ServerLevel level = player.level();
        Map<String, Integer> drops = new TreeMap<>();
        AABB box = new AABB(pos).inflate(3.0d);
        for (int trial = 0; trial < TRIALS; trial++) {
            level.setBlock(pos, state, 3);
            if (placed) {
                PlacedBlocks.mark(level, pos);
            }
            Block.dropResources(state, level, pos, null, player, tool);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, box)) {
                ItemStack stack = item.getItem();
                drops.merge(BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath(), stack.getCount(), Integer::sum);
                item.discard();
            }
        }
        return drops;
    }

    private static void fortune(ServerPlayer player, String label, BlockPos pos, BlockState state, ItemStack tool,
                                boolean placed) {
        Map<String, Integer> drops = breakMany(player, pos, state, tool, placed);
        StringBuilder text = new StringBuilder();
        for (Map.Entry<String, Integer> entry : drops.entrySet()) {
            text.append(entry.getKey()).append(' ').append(entry.getValue()).append(" (")
                    .append(String.format(java.util.Locale.ROOT, "%.2f", entry.getValue() / (double) TRIALS))
                    .append(" par bloc) ");
        }
        LOG.info("dohy-shots: FORTUNE {} : {} casses -> {}", label, TRIALS, text);
    }

    // -- Les caisses --------------------------------------------------------------------------

    private static void stockCrates(ServerPlayer player, long amount) {
        try {
            Method add = Holdings.class.getDeclaredMethod("add", String.class, long.class);
            add.setAccessible(true);
            add.invoke(Enterprises.of(player), Enterprises.CRATES, amount);
        } catch (ReflectiveOperationException e) {
            LOG.error("dohy-shots: stock", e);
        }
    }

    private static void legalArms(ServerPlayer player) {
        try {
            Field field = Holdings.class.getDeclaredField("justice");
            field.setAccessible(true);
            Object justice = field.get(Enterprises.of(player));
            Method set = justice.getClass().getDeclaredMethod("set", Law.Topic.class, Law.Status.class, long.class);
            set.setAccessible(true);
            set.invoke(justice, Law.Topic.ARMES, Law.Status.LEGAL, System.currentTimeMillis());
        } catch (ReflectiveOperationException e) {
            LOG.error("dohy-shots: loi", e);
        }
    }

    private static void market(ServerPlayer player, String when) {
        MinecraftServer server = player.level().getServer();
        Holdings holdings = Enterprises.of(player);
        LOG.info("dohy-shots: CAISSES {} : sur soi {}, en stock {}, total {}, cours {} ({}), stock mondial {}, vente "
                        + "unitaire {} $, devis pour tout {} $, argent sale {}, solde {}, armes legales {}", when,
                WorldMarket.count(player, DoHyUnderground.SEALED_CRATE.get()), holdings.stock(Enterprises.CRATES),
                WorldMarket.crates(player), String.format(java.util.Locale.ROOT, "%.3f",
                        WorldMarket.factor(server, WorldMarket.CRATE)),
                WorldMarket.percent(WorldMarket.factor(server, WorldMarket.CRATE)),
                Math.round(WorldMarket.stock(server, WorldMarket.CRATE)), WorldMarket.sellUnit(player, WorldMarket.CRATE),
                WorldMarket.sellQuote(player, WorldMarket.CRATE, (int) Math.min(WorldMarket.crates(player),
                        WorldMarket.room(server, WorldMarket.CRATE))), holdings.dirty(), Economy.balance(player),
                Enterprises.armsLegal(player));
    }

    static void register() {
        ShotHarness.SHOTS.add(server("t0_fortune", 40, player -> {
            command(player, "time set noon");
            command(player, "weather clear");
            command(player, "gamerule doDaylightCycle false");
            command(player, "gamemode survival @a");
            ServerLevel level = player.level();
            BlockPos pos = player.blockPosition().offset(6, 0, 0);
            BlockState paladium = PalaBlocks.PALADIUM_ORE.get().defaultBlockState();
            BlockState titane = PalaBlocks.TITANE_ORE.get().defaultBlockState();
            BlockState iron = Blocks.IRON_ORE.defaultBlockState();
            // A : le marteau du grinder, fusion et fortune III (enchantement pose comme par le grinder)
            ItemStack smeltFortune = enchanted(level, modified(new ItemStack(PalaSmeltery.PALADIUM_HAMMER.get()),
                    GrinderModifier.MORE, GrinderModifier.SMELT, GrinderModifier.FORTUNE, GrinderModifier.FORTUNE,
                    GrinderModifier.FORTUNE), Enchantments.FORTUNE, 3);
            fortune(player, "A fusion+fortune III, minerai de paladium naturel", pos, paladium, smeltFortune, false);
            fortune(player, "A' fusion+fortune III, minerai de paladium pose", pos, paladium, smeltFortune, true);
            // B : fortune III par le modificateur seul, sans l'enchantement, sans fusion
            ItemStack fortuneOnly = modified(new ItemStack(PalaSmeltery.PALADIUM_HAMMER.get()), GrinderModifier.FORTUNE,
                    GrinderModifier.FORTUNE, GrinderModifier.FORTUNE);
            fortune(player, "B fortune III (modificateur seul), paladium naturel", pos, paladium, fortuneOnly, false);
            fortune(player, "C fortune III sans fusion, paladium pose", pos, paladium, fortuneOnly, true);
            // D : le fer garde sa fortune vanilla, fondu par la fusion (pas de double bonus)
            fortune(player, "D fusion+fortune III, minerai de fer", pos, iron, smeltFortune, false);
            // E : le marteau en amethyste, Fortune III de la table
            ItemStack amethyst = enchanted(level, new ItemStack(PalaSmeltery.AMETHYST_HAMMER.get()),
                    Enchantments.FORTUNE, 3);
            fortune(player, "E marteau en amethyste fortune III, titane naturel", pos, titane, amethyst, false);
            // F : Fortune I et II
            ItemStack one = modified(new ItemStack(PalaSmeltery.PALADIUM_HAMMER.get()), GrinderModifier.FORTUNE);
            fortune(player, "F fortune I, paladium naturel", pos, paladium, one, false);
            ItemStack two = modified(new ItemStack(PalaSmeltery.PALADIUM_HAMMER.get()), GrinderModifier.FORTUNE,
                    GrinderModifier.FORTUNE);
            fortune(player, "F' fortune II, paladium naturel", pos, paladium, two, false);
            // G : toucher de soie, marteau sans fortune, pioche en diamant fortune III
            ItemStack silk = enchanted(level, modified(new ItemStack(PalaSmeltery.PALADIUM_HAMMER.get()),
                    GrinderModifier.FORTUNE, GrinderModifier.FORTUNE, GrinderModifier.FORTUNE), Enchantments.SILK_TOUCH, 1);
            fortune(player, "G toucher de soie + fortune III, paladium", pos, paladium, silk, false);
            fortune(player, "G' marteau sans fortune, paladium", pos, paladium,
                    new ItemStack(PalaSmeltery.PALADIUM_HAMMER.get()), false);
            fortune(player, "G'' pioche en diamant fortune III, paladium", pos, paladium,
                    enchanted(level, new ItemStack(Items.DIAMOND_PICKAXE), Enchantments.FORTUNE, 3), false);
            player.getInventory().add(smeltFortune.copy());
        }));
        ShotHarness.SHOTS.add(server("t1_dynamite", 40, player -> {
            ServerLevel level = player.level();
            LOG.info("dohy-shots: DYNAMITE verrous : dynamite {}, ninja {}, big {} ; nation {}",
                    DefenseGate.key(PalaPillage.DYNAMITE.get()), DefenseGate.key(PalaPillage.NINJA_DYNAMITE.get()),
                    DefenseGate.key(PalaPillage.BIG_DYNAMITE.get()), FactionApi.has(player));
            player.setXRot(-70.0f);
            for (var item : List.of(PalaPillage.DYNAMITE, PalaPillage.NINJA_DYNAMITE, PalaPillage.BIG_DYNAMITE)) {
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item.get(), 4));
                var result = item.get().use(level, player, InteractionHand.MAIN_HAND);
                List<DynamiteEntity> thrown = level.getEntitiesOfClass(DynamiteEntity.class,
                        player.getBoundingBox().inflate(8.0d));
                LOG.info("dohy-shots: DYNAMITE {} : {} ; en main {} ; lancees {}", BuiltInRegistries.ITEM.getKey(item.get()).getPath(), result,
                        player.getMainHandItem().getCount(), thrown.size());
                thrown.forEach(DynamiteEntity::discard);
            }
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(PalaPillage.DYNAMITE.get(), 3));
        }));
        ShotHarness.SHOTS.add(server("t2_nation", 40, player -> {
            player.getInventory().add(new ItemStack(PalaItems.PALADIUM_INGOT.get(), 64));
            player.getInventory().add(new ItemStack(PalaItems.PALADIUM_INGOT.get(), 64));
            LOG.info("dohy-shots: NATION fondee : refus = {}", FactionApi.create(player, "Testeurs", "", List.of(), 3));
            player.getInventory().add(new ItemStack(DoHyUnderground.SEALED_CRATE.get(), 10));
            stockCrates(player, 50L);
            market(player, "avant la vente");
        }));
        ShotHarness.SHOTS.add(serverMenu("t3_marche", 30, -4000, player -> WorldMarketMenu.INSTANCE.open(player)));
        ShotHarness.SHOTS.add(serverMenu("t4_vente", 40, -4000, player -> {
            LOG.info("dohy-shots: CAISSES vente : refus = {}", WorldMarket.sell(player, WorldMarket.CRATE,
                    Integer.MAX_VALUE));
            market(player, "apres la vente (armes interdites)");
            LOG.info("dohy-shots: CAISSES revente immediate : refus = {}", WorldMarket.sell(player, WorldMarket.CRATE,
                    Integer.MAX_VALUE));
            LOG.info("dohy-shots: CAISSES achat : refus = {}", WorldMarket.buy(player, WorldMarket.CRATE, 16));
            List<String> journal = Enterprises.of(player).journal();
            LOG.info("dohy-shots: CAISSES journal : {}", journal.isEmpty() ? "vide" : journal.getLast());
            WorldMarketMenu.INSTANCE.open(player);
        }));
        ShotHarness.SHOTS.add(server("t5_legal", 40, player -> {
            legalArms(player);
            player.getInventory().add(new ItemStack(DoHyUnderground.SEALED_CRATE.get(), 5));
            market(player, "armes legales, 5 caisses");
            LOG.info("dohy-shots: CAISSES vente legale : refus = {}", WorldMarket.sell(player, WorldMarket.CRATE,
                    Integer.MAX_VALUE));
            market(player, "apres la vente legale");
        }));
        ShotHarness.SHOTS.add(serverMenu("t6_lot", 40, -4000, player -> {
            MinecraftServer server = player.level().getServer();
            Random first = new Random(7L) {
                private int calls;

                @Override
                public int nextInt(int bound) {
                    return calls++ == 0 ? bound - 1 : super.nextInt(bound);
                }
            };
            LOG.info("dohy-shots: CAISSES ressources cotees {}, la derniere {}", WorldMarket.goods().size(),
                    WorldMarket.goods().getLast());
            LOG.info("dohy-shots: CAISSES lot d'une nation : {}", WorldMarket.move(server, first));
            market(player, "apres le lot");
            for (int index = 0; index < 50; index++) {
                ItemStack lot = WorldMarket.lot(new Random(index), 30_000L);
                if (lot.is(DoHyUnderground.SEALED_CRATE.get())) {
                    LOG.warn("dohy-shots: CAISSES une caisse dans un lot de recompense !");
                }
            }
            LOG.info("dohy-shots: CAISSES 50 lots de recompense tires");
            WorldMarketMenu.INSTANCE.open(player);
        }));
    }
}

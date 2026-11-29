package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.client.ui.UiScreen;
import fr.atraxterra.dohy.client.ui.screen.MenuScreen;
import fr.atraxterra.dohy.contract.ContractApi;
import fr.atraxterra.dohy.contract.ContractType;
import fr.atraxterra.dohy.economy.Economy;
import fr.atraxterra.dohy.job.Job;
import fr.atraxterra.dohy.job.JobApi;
import fr.atraxterra.dohy.job.JobsMenu;
import fr.atraxterra.dohy.job.quest.JobQuestConfig;
import fr.atraxterra.dohy.job.quest.JobQuestData;
import fr.atraxterra.dohy.job.quest.JobQuests;
import fr.atraxterra.dohy.job.quest.JobTokens;
import fr.atraxterra.dohy.palamod.jobquest.JobQuestRegistry;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.ArrowLooseEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.slf4j.Logger;

/** Temporaire : les quetes du jour et les jetons de metier (PalaJobs). */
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
                    action.accept(server.getPlayerList().getPlayers().get(0));
                } catch (Throwable t) {
                    LOG.error("dohy-shots: ECHEC serveur " + name, t);
                }
            });
            return null;
        });
    }

    /** La page Metiers ouverte par le serveur ; la souris va ou on le dit (maquette), une fois l'ecran ouvert. */
    private static ShotHarness.Shot serverMenu(String name, int extra, double designX, double designY, int settle,
                                               Consumer<ServerPlayer> action) {
        ShotHarness.Shot base = server(name, extra, action);
        return new ShotHarness.Shot(name, () -> {
            net.minecraft.client.gui.screens.Screen opened = base.screen().get();
            int[] parked = {0};
            ShotHarness.until = () -> {
                if (Minecraft.getInstance().gui.screen() instanceof MenuScreen) {
                    design(designX, designY);
                    return ++parked[0] >= settle;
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

    /** Place la souris, en pixels de la fenetre. */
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

    /** La souris sur un point de la maquette de l'ecran ouvert ; negatif : dans le coin, hors de tout. */
    private static void design(double designX, double designY) {
        if (designX < 0 || !(Minecraft.getInstance().gui.screen() instanceof UiScreen screen)) {
            cursor(4, 4);
            return;
        }
        try {
            float scale = field(UiScreen.class, "scale").getFloat(screen);
            float originX = field(UiScreen.class, "originX").getFloat(screen);
            float originY = field(UiScreen.class, "originY").getFloat(screen);
            int gui = Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
            cursor((originX + designX * scale) * gui, (originY + designY * scale) * gui);
        } catch (ReflectiveOperationException e) {
            LOG.warn("dohy-shots: maquette illisible", e);
        }
    }

    private static Field field(Class<?> type, String name) throws ReflectiveOperationException {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static int count(ServerPlayer player, String id) {
        var item = BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
        int count = 0;
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.is(item)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    // -- Les quetes ---------------------------------------------------------------------------------------

    private static JobQuestData data(ServerPlayer player) {
        return JobQuests.data(player);
    }

    /** Un tirage choisi (draw est reserve au paquet) : des captures qui disent toujours la meme chose. */
    private static void draw(ServerPlayer player, String... ids) {
        try {
            Method draw = JobQuestData.class.getDeclaredMethod("draw", long.class, List.class);
            draw.setAccessible(true);
            draw.invoke(data(player), ContractApi.today(), List.of(ids));
        } catch (ReflectiveOperationException e) {
            LOG.error("dohy-shots: tirage", e);
        }
        state(player, "tirage");
    }

    private static void setDay(ServerPlayer player, long day) {
        try {
            field(JobQuestData.class, "day").setLong(data(player), day);
        } catch (ReflectiveOperationException e) {
            LOG.error("dohy-shots: jour", e);
        }
    }

    private static void setStreak(ServerPlayer player, double streak) {
        try {
            field(JobQuestData.class, "streak").setDouble(data(player), streak);
        } catch (ReflectiveOperationException e) {
            LOG.error("dohy-shots: assiduite", e);
        }
    }

    private static void addToken(ServerPlayer player, String job, int level) {
        try {
            Method add = JobQuestData.class.getDeclaredMethod("addToken", JobQuestData.Token.class);
            add.setAccessible(true);
            add.invoke(data(player), new JobQuestData.Token(job, level, "", List.of()));
        } catch (ReflectiveOperationException e) {
            LOG.error("dohy-shots: jeton", e);
        }
    }

    private static void state(ServerPlayer player, String when) {
        JobQuestData data = data(player);
        StringBuilder quests = new StringBuilder();
        for (JobQuestData.QuestState quest : data.quests()) {
            JobQuestConfig.Quest config = JobQuestConfig.quest(quest.id());
            quests.append(quest.id()).append(' ').append(quest.progress()).append('/')
                    .append(config == null ? "?" : config.amount()).append(quest.done() ? " FAITE" : "").append(" ; ");
        }
        LOG.info("dohy-shots: {} : jour {}, quetes [{}], assiduite {} (bonus {}), jetons {}", when, data.day(),
                quests, data.streak(), JobQuests.xpBonus(player), data.tokens());
    }

    private static void xp(ServerPlayer player, String when) {
        LOG.info("dohy-shots: {} : XP mineur {}, fermier {}, chasseur {}, alchimiste {}, solde {}", when,
                JobApi.xp(player, Job.MINER), JobApi.xp(player, Job.FARMER), JobApi.xp(player, Job.HUNTER),
                JobApi.xp(player, Job.ALCHEMIST), Economy.balance(player));
    }

    private static void menu(ServerPlayer player, Job job) {
        JobsMenu.INSTANCE.open(player, job);
    }

    static void register() {
        ShotHarness.SHOTS.add(server("q0_depart", 60, player -> {
            command(player, "time set noon");
            command(player, "weather clear");
            command(player, "gamerule doDaylightCycle false");
            command(player, "gamemode survival @a");
            LOG.info("dohy-shots: fichier : {} quetes, {} par jour, assiduite {}, niveaux des jetons {}, {} "
                            + "recompenses", JobQuestConfig.quests().size(), JobQuestConfig.config().daily(),
                    JobQuestConfig.config().streak(), JobQuestConfig.config().tokens().levels(),
                    JobQuestConfig.config().tokens().rewards().size());
            state(player, "a la connexion");
            // Les jetons a la montee : 55 niveaux de mineur, des jetons aux 10, 20, 30, 40, 50 et 55.
            player.setData(JobQuestRegistry.DATA.get(), new JobQuestData());
            JobApi.grantLevels(player, Job.MINER, 55);
            JobApi.grantLevels(player, Job.FARMER, 12);
            state(player, "apres 55 niveaux de mineur et 12 de fermier");
            // Les jetons d'avant : une sauvegarde neuve, les niveaux deja la.
            player.setData(JobQuestRegistry.DATA.get(), new JobQuestData());
            JobTokens.giveMissed(player);
            state(player, "jetons des niveaux deja passes");
            JobTokens.giveMissed(player);
            state(player, "seconde connexion (rien de plus)");
            command(player, "clear @a");
        }));
        ShotHarness.SHOTS.add(serverMenu("q1_page", 30, -1, -1, 8, player -> {
            draw(player, "itemgive.wheatseed", "blockbreak.stone", "itemuse.cookies");
            command(player, "give @a minecraft:wheat_seeds 300");
            JobQuests.contract(player, ContractType.MINE_BLOCK,
                    target -> target.equals("#minecraft:base_stone_overworld"), 1200);
            for (int bite = 0; bite < 4; bite++) {
                NeoForge.EVENT_BUS.post(new LivingEntityUseItemEvent.Finish(player, new ItemStack(Items.COOKIE), 0,
                        ItemStack.EMPTY));
            }
            state(player, "page");
            menu(player, Job.MINER);
        }));
        ShotHarness.SHOTS.add(serverMenu("q2_donne", 30, -1, -1, 8, player -> {
            xp(player, "avant de donner");
            LOG.info("dohy-shots: donner : refus = {}", JobQuests.give(player, 0, "itemgive.wheatseed"));
            LOG.info("dohy-shots: donner encore : refus = {}", JobQuests.give(player, 0, "itemgive.wheatseed"));
            LOG.info("dohy-shots: mauvais indice : refus = {}", JobQuests.give(player, 1, "itemgive.wheatseed"));
            LOG.info("dohy-shots: graines restantes {}", count(player, "minecraft:wheat_seeds"));
            xp(player, "apres avoir donne");
            state(player, "donne");
            menu(player, Job.MINER);
        }));
        ShotHarness.SHOTS.add(serverMenu("q3_jeton", 30, -1, -1, 8, player -> {
            List<JobQuestData.Token> tokens = data(player).tokens();
            LOG.info("dohy-shots: ouvrir le premier jeton : refus = {}", JobTokens.open(player, 0,
                    tokens.get(0).job(), tokens.get(0).level()));
            LOG.info("dohy-shots: ouvrir avec un faux niveau : refus = {}", JobTokens.open(player, 1, "miner", 99));
            state(player, "jeton ouvert");
            menu(player, Job.MINER);
        }));
        ShotHarness.SHOTS.add(serverMenu("q4_choisi", 30, -1, -1, 8, player -> {
            JobQuestData.Token token = data(player).tokens().get(0);
            xp(player, "avant le choix");
            String reward = token.offers().get(0);
            LOG.info("dohy-shots: choix {} ({}) : refus = {}", reward, JobQuestConfig.reward(reward),
                    JobTokens.pick(player, 0, reward));
            LOG.info("dohy-shots: choisir encore : refus = {}", JobTokens.pick(player, 0, reward));
            xp(player, "apres le choix");
            // La part de chaque rarete, sur 400 jetons du mineur au niveau 50 (ouverts puis retires).
            java.util.Map<String, Integer> rolls = new java.util.TreeMap<>();
            for (int roll = 0; roll < 400; roll++) {
                addToken(player, "miner", 50);
                int last = data(player).tokens().size() - 1;
                JobTokens.open(player, last, "miner", 50);
                JobQuestData.Token opened = data(player).tokens().get(last);
                rolls.merge(opened.rarity() + " x" + opened.offers().size(), 1, Integer::sum);
                try {
                    Method remove = JobQuestData.class.getDeclaredMethod("removeToken", int.class);
                    remove.setAccessible(true);
                    remove.invoke(data(player), last);
                } catch (ReflectiveOperationException e) {
                    LOG.error("dohy-shots: retrait", e);
                }
            }
            LOG.info("dohy-shots: raretes sur 400 jetons du niveau 50 : {}", rolls);
            state(player, "apres le choix");
            menu(player, Job.MINER);
        }));
        ShotHarness.SHOTS.add(server("q5_fini", 80, player -> {
            player.closeContainer();
            for (int bite = 0; bite < 6; bite++) {
                NeoForge.EVENT_BUS.post(new LivingEntityUseItemEvent.Finish(player, new ItemStack(Items.COOKIE), 0,
                        ItemStack.EMPTY));
            }
            JobQuests.contract(player, ContractType.MINE_BLOCK,
                    target -> target.equals("#minecraft:base_stone_overworld"), 3800);
            state(player, "toutes faites");
            xp(player, "toutes faites");
        }));
        ShotHarness.SHOTS.add(serverMenu("q6_page_finie", 30, -1, -1, 8, player -> menu(player, Job.FARMER)));
        ShotHarness.SHOTS.add(server("q7_autres_gestes", 60, player -> {
            player.closeContainer();
            draw(player, "feed.cow", "craft.paper", "blockbreak.ironore");
            // Nourrir : la vache entre en amour ; c'est vu a la fin du tick.
            Animal cow = (Animal) EntityTypes.COW.create(player.level(), EntitySpawnReason.COMMAND);
            cow.setPos(player.getX() + 2, player.getY(), player.getZ());
            player.level().addFreshEntity(cow);
            NeoForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(player, InteractionHand.MAIN_HAND, cow,
                    cow.position()));
            cow.setInLove(player);
            // Fabriquer : trois papiers par fournee.
            NeoForge.EVENT_BUS.post(new PlayerEvent.ItemCraftedEvent(player, new ItemStack(Items.PAPER, 3),
                    new SimpleContainer(9)));
            // Cuire : la fonte passe par les contrats ; l'or ne compte pas pour le fer.
            ContractApi.progress(player, ContractType.SMELT, JobQuests.itemTest(new ItemStack(Items.IRON_INGOT)), 5);
            ContractApi.progress(player, ContractType.SMELT, JobQuests.itemTest(new ItemStack(Items.GOLD_INGOT)), 5);
            // Tirer a l'arc : une fleche trop peu tendue ne compte pas (pas de quete d'arc ici, rien ne bouge).
            NeoForge.EVENT_BUS.post(new ArrowLooseEvent(player, new ItemStack(Items.BOW), player.level(), 2, true));
        }));
        ShotHarness.SHOTS.add(server("q8_gestes_comptes", 20, player -> {
            state(player, "nourrir, fabriquer, cuire");
            // Le lendemain : deux quetes sur trois, l'assiduite de 2 tombe a 1 ; de 0,5, elle tombe a 0.
            setStreak(player, 2.0d);
            setDay(player, ContractApi.today() - 1);
            JobQuests.refresh(player);
            state(player, "lendemain, assiduite 2 et quetes pas toutes faites");
            setStreak(player, 0.5d);
            setDay(player, ContractApi.today() - 1);
            JobQuests.refresh(player);
            state(player, "lendemain, assiduite 0,5");
        }));
        ShotHarness.SHOTS.add(serverMenu("q9_lendemain", 30, -1, -1, 8, player -> menu(player, Job.HUNTER)));
    }
}

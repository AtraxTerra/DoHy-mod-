package fr.atraxterra.dohy.job.quest;

import fr.atraxterra.dohy.economy.Economy;
import fr.atraxterra.dohy.util.MoneyFormat;
import fr.atraxterra.dohy.job.Job;
import fr.atraxterra.dohy.job.JobApi;
import fr.atraxterra.dohy.palamod.jobquest.JobQuestRegistry;
import fr.atraxterra.dohy.ui.Toasts;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Les jetons de metier de PalaJobs ({@code LvlToken}, {@code LvlTokenRegistry}). Un jeton tombe aux
 * niveaux 2, 4, 6, 8, 10 puis a chaque niveau jusqu'au 20 de PalaJobs, soit 10, 20, 30, 40, 50 puis
 * tous les cinq niveaux jusqu'au 100 chez DoHy. Ouvert, il tire une rarete (commun 70 %, rare 25 %,
 * epique 5 %) et trois recompenses de cette rarete, de son niveau et de son metier : de l'argent, de
 * l'XP du metier, ou un objet ; le joueur en choisit une. Le tirage est garde avec le jeton : le
 * rouvrir ne le refait pas.
 */
public final class JobTokens {

    private JobTokens() {
    }

    /** A chaque niveau franchi ({@code processTokenLvlCheck}). */
    public static void onLevel(ServerPlayer player, Job job, int level) {
        if (!JobQuestConfig.config().tokens().levels().contains(level)) {
            return;
        }
        JobQuests.data(player).addToken(new JobQuestData.Token(job.key(), level, "", List.of()));
        Toasts.send(player, JobQuestRegistry.token(job), "JETON DE METIER", job.display() + " niveau " + level,
                "A ouvrir dans la page Metiers", JobQuests.color(job), "job_token");
        player.sendSystemMessage(JobQuests.prefix().append(Component.literal("Un jeton de metier : ")
                        .withStyle(ChatFormatting.GREEN))
                .append(Component.literal(job.display() + " niveau " + level).withStyle(ChatFormatting.WHITE))
                .append(Component.literal(", a ouvrir dans la page Metiers").withStyle(ChatFormatting.GRAY)));
    }

    /**
     * Les jetons des niveaux deja passes, une seule fois, a la premiere connexion avec les jetons : le
     * joueur ne perd pas ceux qu'il aurait eus si les jetons avaient toujours ete la.
     */
    public static void giveMissed(ServerPlayer player) {
        JobQuestData data = JobQuests.data(player);
        List<Integer> levels = JobQuestConfig.config().tokens().levels();
        if (data.tokensGiven() || levels.isEmpty()) {
            return;
        }
        int given = 0;
        for (Job job : Job.values()) {
            int reached = JobApi.progressLevel(player, job);
            for (int level : levels) {
                if (level <= reached) {
                    data.addToken(new JobQuestData.Token(job.key(), level, "", List.of()));
                    given++;
                }
            }
        }
        data.markTokensGiven();
        if (given > 0) {
            player.sendSystemMessage(JobQuests.prefix().append(Component.literal("Les jetons de metier arrivent : "
                            + given + " jeton" + (given > 1 ? "s" : "") + " pour les niveaux deja passes.")
                    .withStyle(ChatFormatting.GREEN)).append(Component.literal(" Page Metiers, section Jetons.")
                    .withStyle(ChatFormatting.GRAY)));
        }
    }

    /** Ouvre un jeton ({@code CSPacketUseLvlToken}) : la rarete et les trois recompenses. Rend le refus. */
    public static String open(ServerPlayer player, int index, String job, int level) {
        JobQuestData data = JobQuests.data(player);
        JobQuestData.Token token = token(data, index, job, level);
        if (token == null) {
            return "Tes jetons ont change, regarde-les de nouveau";
        }
        if (token.opened()) {
            return null;
        }
        Job type = Job.byKey(token.job());
        if (type == null) {
            return "Ce jeton n'appartient a aucun metier";
        }
        JobQuestConfig.Tokens tokens = JobQuestConfig.config().tokens();
        String rarity = rarity(player, type, token.level(), tokens);
        if (rarity == null) {
            return "Aucune recompense pour ce jeton pour l'instant";
        }
        List<JobQuestConfig.Reward> pool = new ArrayList<>(JobQuestConfig.pool(type, token.level(), rarity));
        Collections.shuffle(pool, new java.util.Random(player.getRandom().nextLong()));
        List<String> offers = new ArrayList<>();
        for (JobQuestConfig.Reward reward : pool.subList(0, Math.min(tokens.offers(), pool.size()))) {
            offers.add(reward.id());
        }
        data.setToken(index, new JobQuestData.Token(token.job(), token.level(), rarity, offers));
        JobQuestConfig.Rarity shown = JobQuestConfig.rarity(rarity);
        player.level().playSound(null, player.blockPosition(), switch (rarity) {
            case "epic" -> SoundEvents.UI_TOAST_CHALLENGE_COMPLETE;
            case "rare" -> SoundEvents.PLAYER_LEVELUP;
            default -> SoundEvents.EXPERIENCE_ORB_PICKUP;
        }, SoundSource.MASTER, 0.6f, 1.0f);
        player.sendSystemMessage(JobQuests.prefix().append(Component.literal("Jeton " + rarityWord(shown) + " : ")
                        .withStyle(style -> style.withColor(TextColor.fromRgb(shown.color() & 0xFFFFFF))))
                .append(Component.literal("choisis ta recompense").withStyle(ChatFormatting.WHITE)));
        return null;
    }

    /**
     * La rarete ({@code generateRarity}) : au poids de chacune, parmi celles qui ont assez de
     * recompenses pour remplir les trois cartes.
     */
    private static String rarity(ServerPlayer player, Job job, int level, JobQuestConfig.Tokens tokens) {
        List<JobQuestConfig.Rarity> possible = new ArrayList<>();
        int total = 0;
        for (JobQuestConfig.Rarity rarity : tokens.rarities()) {
            if (rarity.weight() > 0 && JobQuestConfig.pool(job, level, rarity.id()).size() >= tokens.offers()) {
                possible.add(rarity);
                total += rarity.weight();
            }
        }
        if (possible.isEmpty()) {
            return null;
        }
        int roll = player.getRandom().nextInt(total);
        for (JobQuestConfig.Rarity rarity : possible) {
            roll -= rarity.weight();
            if (roll < 0) {
                return rarity.id();
            }
        }
        return possible.get(possible.size() - 1).id();
    }

    /** Prend une recompense ({@code CSPacketChooseLvlTokenReward}) ; le jeton est use. Rend le refus. */
    public static String pick(ServerPlayer player, int index, String rewardId) {
        JobQuestData data = JobQuests.data(player);
        List<JobQuestData.Token> tokens = data.tokens();
        if (index < 0 || index >= tokens.size() || !tokens.get(index).offers().contains(rewardId)) {
            return "Tes jetons ont change, regarde-les de nouveau";
        }
        JobQuestData.Token token = tokens.get(index);
        Job job = Job.byKey(token.job());
        JobQuestConfig.Reward reward = JobQuestConfig.reward(rewardId);
        if (job == null || reward == null) {
            return "Cette recompense n'existe plus : ouvre un autre jeton";
        }
        data.removeToken(index);
        String gained;
        if (reward.money() > 0) {
            Economy.credit(player, reward.money());
            gained = MoneyFormat.exact(reward.money()) + " $";
        } else if (reward.xp() > 0) {
            JobApi.grant(player, job, reward.xp());
            gained = "+" + MoneyFormat.exact(reward.xp()) + " XP de " + job.display();
        } else {
            ItemStack stack = reward.stack();
            gained = stack.getCount() + "x " + stack.getHoverName().getString();
            JobApi.give(player, stack);
        }
        JobQuestConfig.Rarity rarity = JobQuestConfig.rarity(token.rarity());
        player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.MASTER,
                0.6f, 1.4f);
        player.sendSystemMessage(JobQuests.prefix().append(Component.literal("Jeton " + job.display() + " niveau "
                        + token.level() + " (" + rarity.label() + ") : ").withStyle(ChatFormatting.GREEN))
                .append(Component.literal(gained).withStyle(ChatFormatting.WHITE)));
        return null;
    }

    private static JobQuestData.Token token(JobQuestData data, int index, String job, int level) {
        List<JobQuestData.Token> tokens = data.tokens();
        if (index < 0 || index >= tokens.size()) {
            return null;
        }
        JobQuestData.Token token = tokens.get(index);
        return token.job().equals(job) && token.level() == level ? token : null;
    }

    /** « commun », « rare », « epique » : le nom de la rarete en minuscules, pour une phrase. */
    static String rarityWord(JobQuestConfig.Rarity rarity) {
        return rarity.label().toLowerCase(java.util.Locale.ROOT);
    }
}

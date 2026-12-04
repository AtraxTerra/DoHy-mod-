package fr.atraxterra.dohy.teammate;

import fr.atraxterra.dohy.util.Plural;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Ses remarques : ce qu'il dit de lui-meme, sans qu'on lui parle. Ce qui se passe (un diamant dans
 * sa mine, la nuit qui tombe, la pluie, tes blessures, ta mort, un succes, un gros monstre vaincu)
 * et, s'il est bavard, ce qui lui passe par la tete quand rien ne se passe — comme un joueur qui
 * pense tout haut. Jamais deux remarques a moins d'une demi-minute, chaque sujet a son delai, et
 * jamais la meme phrase deux fois de suite (les remarques qui se repetent lassent vite).
 */
final class BotRemarks {

    /** Une demi-minute au moins entre deux remarques. */
    private static final long GAP = 600L;

    private final BotPlayer bot;
    private long quietUntil;
    private final Map<String, Long> next = new HashMap<>();
    private boolean known;
    private boolean dark;
    private boolean raining;
    private boolean thundering;
    private boolean ownerDown;
    /** Sa prochaine pensee tout haut (bavard seulement). */
    private long idleAt;

    BotRemarks(BotPlayer bot) {
        this.bot = bot;
    }

    /** Une fois par seconde : la nuit, la pluie, tes blessures, ses pensees. */
    void tick(BotBrain brain, BotRecord record, ServerPlayer owner) {
        Level level = bot.level();
        long now = level.getGameTime();
        boolean nowDark = level.dimensionType().hasSkyLight() && level.isDarkOutside();
        boolean nowRain = level.dimensionType().hasSkyLight() && level.isRaining();
        boolean nowThunder = nowRain && level.isThundering();
        boolean awake = !brain.knockedOut() && !bot.isSleeping();
        boolean near = owner != null && owner.level() == level && owner.isAlive() && !owner.isSleeping()
                && bot.distanceToSqr(owner) < 48.0d * 48.0d;
        if (known && near && awake) {
            if (nowDark && !dark) {
                remark(record, "night", 6000L, "La nuit tombe : attention aux monstres.", "Il commence a faire nuit.",
                        "Voila la nuit. Reste pres de moi.");
            }
            if (nowThunder && !thundering) {
                remark(record, "thunder", 6000L, "De l'orage ! Restons a l'abri.", "Ca gronde... un orage arrive.");
            } else if (nowRain && !raining) {
                remark(record, "rain", 6000L, "Il commence a pleuvoir.", "Tiens, la pluie.",
                        "Il pleut ! Un toit serait le bienvenu.");
            }
        }
        known = true;
        dark = nowDark;
        raining = nowRain;
        thundering = nowThunder;
        if (near && awake && !owner.isCreative() && !owner.isSpectator() && BotSenses.creeperBehind(owner) != null) {
            // un creeper dans son dos : ca ne peut pas attendre la demi-minute entre deux remarques
            urgent(record, "creeper", 300L, "Attention, un creeper derriere toi !", "Creeper derriere toi !",
                    "Retourne-toi : un creeper !");
        }
        if (near && awake && !owner.isCreative() && !owner.isSpectator() && owner.getHealth() <= 6.0f) {
            int hearts = Mth.ceil(owner.getHealth() / 2.0f);
            remark(record, "hurt", 2400L, "Attention, il ne te reste que " + Plural.of(hearts, "coeur") + " !",
                    "Tu es blesse, mange quelque chose !", "Doucement, tu n'as plus beaucoup de vie.");
        }
        if (record.mind().chatter() != BotMind.Chatter.OFTEN || !near || !awake || brain.foe() != null) {
            idleAt = 0L;
            return;
        }
        if (idleAt == 0L) {
            idleAt = now + 3600L + bot.getRandom().nextInt(3600);
        } else if (now >= idleAt && brain.talk().quietFor() > 2400L) {
            idleAt = now + 4800L + bot.getRandom().nextInt(4800);
            idle(record, owner);
        }
    }

    /** Ce qui lui passe par la tete : des pensees de joueur, selon ce qu'il voit. */
    private void idle(BotRecord record, ServerPlayer owner) {
        List<String> lines = new ArrayList<>(List.of("Je me demande s'il y a des diamants sous nos pieds.",
                "On fait une bonne equipe, tu trouves pas ?", "J'aime bien quand on explore ensemble.",
                "Si tu as besoin de quelque chose, demande-moi.", "Tu sais que je peux miner pour toi ?",
                "Belle journee pour couper du bois."));
        if (BotGear.used(bot) >= 24) {
            lines.add("Mon sac se remplit, je rangerais bien.");
        }
        if (bot.getFoodData().getFoodLevel() < 14) {
            lines.add("J'ai un petit creux.");
        }
        if (bot.level().getMaxLocalRawBrightness(bot.blockPosition()) < 8) {
            lines.add("Il fait sombre par ici...");
        }
        if (dark) {
            lines.add("Les monstres sortent, reste pres de moi.");
            lines.remove("Belle journee pour couper du bois.");
        }
        if (bot.getY() < 0) {
            lines.add("On est profond... ca sent le diamant.");
        }
        if (bot.getOffhandItem().isEmpty()) {
            lines.add("Un bouclier, ca ne serait pas de refus.");
        }
        remark(record, "idle", 0L, lines.toArray(String[]::new));
    }

    // -- Ce qui se passe ---------------------------------------------------------------------------------

    /** Il vient de casser ce bloc (sa mine, son bois). */
    void found(BotRecord record, BlockState state) {
        String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        if (path.contains("diamond_ore")) {
            remark(record, "diamond", 200L, "Un diamant !", "Diamants !", "Et un diamant pour l'equipe !");
        } else if (path.contains("emerald_ore")) {
            remark(record, "emerald", 200L, "Une emeraude !", "De l'emeraude, les villageois vont adorer.");
        } else if (path.equals("ancient_debris")) {
            remark(record, "debris", 200L, "Des debris antiques ! La netherite n'est pas loin.");
        }
    }

    /** Il vient de voir quelque chose de precieux (des filons) : il le dit tout de suite. */
    void sighted(BotRecord record, Component text) {
        if (allowed(record, "sight", 200L, true)) {
            bot.brain().say(text, true);
        }
    }

    /** Un generateur de monstres en vue : un danger, dit a part. */
    void spawner(BotRecord record, Component text) {
        if (allowed(record, "spawner", 1200L, true)) {
            bot.brain().say(text, true);
        }
    }

    /** Il vient de vaincre ce monstre : les gros (quarante points de vie et plus) valent une remarque. */
    void slain(BotRecord record, LivingEntity victim) {
        if (victim instanceof Enemy && victim.getMaxHealth() >= 40.0f) {
            remark(record, "slain", 1200L, Component.literal("Et un ").append(victim.getName())
                    .append(" de moins !"));
        }
    }

    /** Son proprietaire vient de mourir. */
    void ownerDied(BotRecord record, ServerPlayer owner) {
        ownerDown = true;
        quietUntil = 0L;
        remark(record, "death", 600L, "Oh non, " + owner.getGameProfile().name() + " ! Tes affaires sont restees la "
                + "ou tu es tombe.", "Non ! " + owner.getGameProfile().name() + ", reviens vite !");
    }

    /** Son proprietaire revient a la vie. */
    void ownerBack(BotRecord record) {
        if (ownerDown) {
            ownerDown = false;
            quietUntil = 0L;
            remark(record, "back", 0L, "Te revoila ! Va vite chercher tes affaires.", "Ouf, te revoila !");
        }
    }

    /** Son proprietaire vient de reussir un progres annonce dans le chat. */
    void advancement(BotRecord record, Component title) {
        // « [Des diamants !] » : pas un second point d'exclamation
        String said = title.getString().trim();
        boolean ends = said.endsWith("!") || said.endsWith("?") || said.endsWith(".");
        String start = bot.getRandom().nextBoolean() ? "Bravo pour [" : "Joli : [";
        remark(record, "advancement", 600L, Component.literal(start).append(title).append(ends ? "]" : "] !"));
    }

    // -- Dire --------------------------------------------------------------------------------------------

    /** Une remarque : s'il parle de lui-meme, pas trop souvent, et pas deux fois la meme phrase de suite. */
    private void remark(BotRecord record, String key, long cooldown, String... options) {
        if (allowed(record, key, cooldown)) {
            bot.brain().say(bot.brain().talk().pick("remark." + key, options), true);
        }
    }

    private void remark(BotRecord record, String key, long cooldown, Component text) {
        if (allowed(record, key, cooldown)) {
            bot.brain().say(text, true);
        }
    }

    private boolean allowed(BotRecord record, String key, long cooldown) {
        return allowed(record, key, cooldown, false);
    }

    /** Un danger tout proche : il le dit meme juste apres une autre remarque (pas s'il doit se taire). */
    private void urgent(BotRecord record, String key, long cooldown, String... options) {
        if (allowed(record, key, cooldown, true)) {
            bot.brain().say(bot.brain().talk().pick("remark." + key, options), true);
        }
    }

    private boolean allowed(BotRecord record, String key, long cooldown, boolean urgent) {
        if (record == null || !record.talk() || record.mind().chatter() == BotMind.Chatter.QUIET) {
            return false;
        }
        long now = bot.level().getGameTime();
        if (!urgent && now < quietUntil || now < next.getOrDefault(key, 0L)) {
            return false;
        }
        quietUntil = now + GAP;
        next.put(key, now + cooldown);
        return true;
    }
}

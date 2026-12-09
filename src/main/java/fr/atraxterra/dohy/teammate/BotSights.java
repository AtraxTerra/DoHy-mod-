package fr.atraxterra.dohy.teammate;

import fr.atraxterra.dohy.faction.ClaimProtection;
import fr.atraxterra.dohy.util.Plural;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ce qu'il retient de ce qu'il voit en passant : les minerais precieux a l'air libre (diamant,
 * emeraude, or, debris antiques, et tous ceux du PalaMod : paladium, titane, amethyste, trixium...)
 * et les generateurs de monstres. Toutes les cinq secondes, ce qu'il voit vraiment a dix blocs (a
 * l'air libre, et rien entre ses yeux et le bloc : il ne voit pas a travers la roche) ; il le dit en
 * le voyant (« Regarde : Minerai de diamant x3, a 8 blocs a ta gauche ! »), il s'en souvient (vingt-
 * quatre filons au plus, meme apres un redemarrage), et on peut lui demander ou c'etait, d'y aller,
 * ou de les miner pour soi.
 */
final class BotSights {

    /** Jusqu'ou il regarde, toutes les cinq secondes. */
    private static final int RADIUS = 10;
    /** Combien de filons il retient. */
    private static final int MAX = 24;
    /** Deux blocs du meme genre a moins de cinq blocs : le meme filon. */
    private static final double VEIN = 5.0d;

    /** Les mots du chat, et le genre de bloc qu'ils designent (le plus precis d'abord). */
    private static final String[][] WORDS = {
            {"paladium vert", "paladium_green"}, {"diamants?", "diamond"}, {"emeraudes?", "emerald"},
            {"debris antiques?|debris|netherite", "ancient_debris"}, {"paladium", "paladium"}, {"titane", "titane"},
            {"amethystes?", "amethyst"}, {"trixium", "trixium"}, {"findium", "findium"}, {"endium", "endium"},
            {"invoker", "invoker"}, {"generateurs?|spawners?|generateurs? de monstres", "spawner"}, {"or", "gold"},
            {"minerais?|trouvailles|tout|ce que tu as vu|ce que t'?as vu|quelque chose|des choses", "*"}};
    /** « Mine les diamants », « recupere le paladium que tu as vu », « va chercher les diamants que tu as vus ». */
    private static final Pattern MINE = Pattern.compile("^(mine|mines|miner|va miner|recolte|recolter|recupere"
            + "|recuperer|va recuperer|extrais|extraire|va extraire|va chercher|prends|ramasse|ramasser)"
            + "(?: moi| nous)? (.+)$");
    /** « Va aux diamants », « montre-moi les diamants », « emmene-moi au paladium ». */
    private static final Pattern GO = Pattern.compile("^(va|vas|aller|retourne|retourne toi|emmene moi|emmene nous"
            + "|conduis moi|conduis nous|guide moi|guide nous|montre moi|montre nous|amene moi|mene moi)"
            + "(?: (aux|au|a la|a l'|a|vers les|vers le|vers la|vers|jusqu'aux|jusqu'au|jusqu'a))? "
            + "(?!chercher|miner|extraire|recuperer|recolter)(.+)$");
    /** « Que tu as vus » : il parle de ce qu'il a vu, pas des coffres. */
    private static final Pattern SEEN = Pattern.compile("que (?:tu as|t'?as|tu avais|t'?avais) (?:vus?|vues?|trouves?"
            + "|reperes?)");
    /** « Qu'est-ce que tu as vu ? », « t'as vu des diamants ? », « tes trouvailles ». */
    private static final Pattern ASKED = Pattern.compile("(?:(?:t'?as|tu as|as tu|vous avez) (?:vu|trouve|repere"
            + "|apercu|croise) (.+)|(?:qu'?est ce que|qu est ce que) (?:tu as|t'?as) (?:vu|trouve|repere)|tes "
            + "(?:trouvailles|decouvertes))");

    private BotSights() {
    }

    // -- Voir ------------------------------------------------------------------------------------------------

    /** Le genre de ce bloc s'il est precieux (null sinon) : les deux minerais de diamant font un genre. */
    static String kind(BlockState state) {
        if (state.is(Blocks.SPAWNER)) {
            return "minecraft:spawner";
        }
        if (!state.is(Tags.Blocks.ORES)) {
            return null;
        }
        Identifier id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        String path = id.getPath();
        boolean precious = id.getNamespace().equals("palamod") || path.contains("diamond") || path.contains("emerald")
                || path.equals("ancient_debris") || path.contains("gold") && !path.contains("nether");
        return precious ? id.getNamespace() + ":" + path.replace("deepslate_", "") : null;
    }

    /** A l'air libre : une face qui donne sur de l'air ou de l'eau. */
    static boolean open(ServerLevel level, BlockPos pos) {
        for (Direction side : Direction.values()) {
            BlockPos next = pos.relative(side);
            BlockState state = level.getBlockState(next);
            if (state.isAir() || !state.getFluidState().isEmpty() && state.getCollisionShape(level, next).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** Rien entre ses yeux et le bloc. */
    private static boolean visible(ServerLevel level, BotPlayer bot, Vec3 eye, BlockPos pos) {
        BlockHitResult hit = level.clip(new ClipContext(eye, Vec3.atCenterOf(pos), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, bot));
        return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(pos);
    }

    /**
     * Toutes les cinq secondes : ce qu'il voit de precieux. Un nouveau filon, il le dit (son
     * proprietaire pres de lui) et le retient ; un filon retenu pres de lui et qu'il n'y a plus (mine
     * depuis), il l'oublie.
     */
    static void look(BotBrain brain, BotPlayer bot, BotRecord record, ServerPlayer owner) {
        ServerLevel level = bot.level();
        BlockPos center = bot.blockPosition();
        Vec3 eye = bot.getEyePosition();
        Map<String, List<BlockPos>> seen = new LinkedHashMap<>();
        Map<String, String> blocks = new LinkedHashMap<>();
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-RADIUS, -6, -RADIUS), center.offset(RADIUS, 6,
                RADIUS))) {
            if (!level.isLoaded(pos)) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            String kind = kind(state);
            if (kind == null || !open(level, pos) || !visible(level, bot, eye, pos)) {
                continue;
            }
            seen.computeIfAbsent(kind, key -> new ArrayList<>()).add(pos.immutable());
            blocks.putIfAbsent(kind, BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
        }
        List<BotMind.Sight> sights = new ArrayList<>(record.mind().sights());
        boolean changed = sights.removeIf(sight -> sight.pos().dimension().equals(level.dimension())
                && sight.pos().pos().closerThan(center, RADIUS - 2) && !left(level, sight));
        List<BotMind.Sight> ignored = brain.ignoredSights();
        long now = System.currentTimeMillis();
        List<BotMind.Sight> fresh = new ArrayList<>();
        for (Map.Entry<String, List<BlockPos>> entry : seen.entrySet()) {
            List<BlockPos> rest = new ArrayList<>(entry.getValue());
            while (!rest.isEmpty()) {
                BlockPos first = rest.removeFirst();
                List<BlockPos> vein = new ArrayList<>(List.of(first));
                rest.removeIf(pos -> pos.closerThan(first, VEIN) && vein.add(pos));
                if (known(ignored, entry.getKey(), level, vein) >= 0) {
                    // on lui a dit de l'oublier : il ne le reprend pas
                    continue;
                }
                int index = known(sights, entry.getKey(), level, vein);
                if (index >= 0) {
                    BotMind.Sight old = sights.get(index);
                    if (old.count() != vein.size()) {
                        sights.set(index, new BotMind.Sight(old.kind(), old.block(), old.pos(), vein.size(), now));
                        changed = true;
                    }
                    continue;
                }
                BotMind.Sight sight = new BotMind.Sight(entry.getKey(), blocks.get(entry.getKey()),
                        GlobalPos.of(level.dimension(), first), vein.size(), now);
                sights.add(sight);
                fresh.add(sight);
                changed = true;
            }
        }
        if (!fresh.isEmpty() && record.order() != BotOrder.MINE && owner != null && owner.level() == level
                && bot.distanceToSqr(owner) < 48.0d * 48.0d) {
            announce(brain, bot, owner, record, fresh);
        }
        if (!changed) {
            return;
        }
        while (sights.size() > MAX) {
            sights.remove(sights.stream().min(Comparator.comparingLong(BotMind.Sight::at)).orElseThrow());
        }
        PlayerBots.update(level.getServer(), bot.getUUID(), next -> next.withMind(next.mind().withSights(sights)));
        brain.refresh();
    }

    /** Le filon deja retenu de ce genre ou est ce bloc (-1 s'il est nouveau). */
    private static int known(List<BotMind.Sight> sights, String kind, ServerLevel level, List<BlockPos> vein) {
        for (int index = 0; index < sights.size(); index++) {
            BotMind.Sight sight = sights.get(index);
            if (!sight.kind().equals(kind) || !sight.pos().dimension().equals(level.dimension())) {
                continue;
            }
            for (BlockPos pos : vein) {
                if (pos.closerThan(sight.pos().pos(), VEIN)) {
                    return index;
                }
            }
        }
        return -1;
    }

    /** Il en reste a l'air libre, autour de l'endroit retenu. */
    private static boolean left(ServerLevel level, BotMind.Sight sight) {
        BlockPos center = sight.pos().pos();
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-4, -4, -4), center.offset(4, 4, 4))) {
            if (level.isLoaded(pos) && sight.kind().equals(kind(level.getBlockState(pos))) && open(level, pos)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Ce qu'il vient de voir, en une phrase : « Regarde : Minerai de diamant x2, a 6 blocs a ta gauche ;
     * Minerai de paladium, a 7 blocs devant toi ! » ; un generateur de monstres a part, comme un danger.
     */
    private static void announce(BotBrain brain, BotPlayer bot, ServerPlayer owner, BotRecord record,
                                 List<BotMind.Sight> fresh) {
        MutableComponent text = Component.literal("Regarde : ");
        int said = 0;
        for (BotMind.Sight sight : fresh) {
            String where = BotSenses.place(owner, bot, Vec3.atCenterOf(sight.pos().pos()));
            if (sight.kind().equals("minecraft:spawner")) {
                brain.remarks().spawner(record, Component.literal("Attention : un generateur de monstres, " + where
                        + "."));
                continue;
            }
            if (said == 3) {
                text.append(" et d'autres");
                said++;
                continue;
            }
            if (said > 3) {
                continue;
            }
            if (said > 0) {
                text.append(" ; ");
            }
            text.append(name(sight));
            if (sight.count() > 1) {
                text.append(" x" + sight.count());
            }
            text.append(", " + where);
            said++;
        }
        if (said > 0) {
            brain.remarks().sighted(record, text.append(" !"));
        }
    }

    /** Le nom du bloc vu, dans la langue de chacun. */
    static Component name(BotMind.Sight sight) {
        Identifier id = Identifier.tryParse(sight.block());
        return id == null ? Component.literal(sight.block()) : BuiltInRegistries.BLOCK.getOptional(id)
                .<Component>map(block -> block.getName()).orElse(Component.literal(sight.block()));
    }

    // -- Les mots --------------------------------------------------------------------------------------------

    /** Le genre que designent ces mots (« les diamants » : diamond ; « tout » : *), ou null. */
    static String family(String text) {
        for (String[] word : WORDS) {
            if (Pattern.compile("(?<![a-z])(?:" + word[0] + ")(?![a-z])").matcher(text).find()) {
                return word[1];
            }
        }
        return null;
    }

    private static boolean matches(String family, BotMind.Sight sight) {
        if (family.equals("*")) {
            return true;
        }
        if (family.equals("paladium")) {
            return sight.kind().contains("paladium") && !sight.kind().contains("green");
        }
        return sight.kind().contains(family);
    }

    /** Ce qu'il a vu de ce genre, du plus proche de son proprietaire au plus loin (sa dimension d'abord). */
    private static List<BotMind.Sight> found(BotRecord record, ServerPlayer owner, String family) {
        List<BotMind.Sight> found = new ArrayList<>();
        for (BotMind.Sight sight : record.mind().sights()) {
            if (matches(family, sight)) {
                found.add(sight);
            }
        }
        found.sort(Comparator.comparingDouble(sight -> !sight.pos().dimension().equals(owner.level().dimension())
                ? Double.MAX_VALUE : sight.pos().pos().distSqr(owner.blockPosition())));
        return found;
    }

    // -- Les questions ---------------------------------------------------------------------------------------

    /** « T'as vu des diamants ? », « qu'est-ce que tu as trouve ? » : vrai s'il a repondu. */
    static boolean answer(BotBrain brain, ServerPlayer owner, BotRecord record, String text) {
        Matcher asked = ASKED.matcher(text);
        if (!asked.find()) {
            return false;
        }
        String about = asked.group(1);
        String family = about == null ? "*" : family(about);
        if (family == null) {
            // « t'as vu des arbres ? » : ce n'est pas ce qu'il retient
            return false;
        }
        brain.say(list(brain, owner, record, family, about), true);
        return true;
    }

    /** « Ou sont les diamants ? » (apres ses lieux) : vrai s'il a repondu. */
    static boolean where(BotBrain brain, ServerPlayer owner, BotRecord record, String name) {
        String family = family(name);
        if (family == null || family.equals("*")) {
            return false;
        }
        brain.say(list(brain, owner, record, family, name), true);
        return true;
    }

    /** Ce qu'il a vu de ce genre, en une phrase (quatre filons au plus). */
    private static Component list(BotBrain brain, ServerPlayer owner, BotRecord record, String family, String asked) {
        List<BotMind.Sight> found = found(record, owner, family);
        if (found.isEmpty()) {
            return Component.literal(family.equals("*") || asked == null ? "Rien de precieux pour l'instant. Je te "
                    + "le dirai quand j'en verrai." : "Je n'en ai pas vu pour l'instant. Je te le dirai si j'en vois.");
        }
        MutableComponent text = Component.literal(found.size() == 1 ? "Oui : " : "Oui, j'ai vu : ");
        for (int index = 0; index < Math.min(4, found.size()); index++) {
            BotMind.Sight sight = found.get(index);
            if (index > 0) {
                text.append(" ; ");
            }
            text.append(name(sight));
            if (sight.count() > 1) {
                text.append(" x" + sight.count());
            }
            text.append(" (" + where(owner, sight) + ", " + ago(sight.at()) + ")");
        }
        if (found.size() > 4) {
            text.append(" et " + Plural.of(found.size() - 4, "autre filon", "autres filons"));
        }
        return text.append(". Dis-moi : mine-les, ou montre-moi.");
    }

    private static String where(ServerPlayer owner, BotMind.Sight sight) {
        BlockPos pos = sight.pos().pos();
        String at = "en " + pos.getX() + " " + pos.getY() + " " + pos.getZ();
        if (!sight.pos().dimension().equals(owner.level().dimension())) {
            return BotTalk.dimension(sight.pos().dimension()) + ", " + at;
        }
        return BotSenses.place(owner, null, Vec3.atCenterOf(pos)) + ", " + at;
    }

    private static String ago(long at) {
        long minutes = Math.max(0L, (System.currentTimeMillis() - at) / 60_000L);
        if (minutes < 1L) {
            return "a l'instant";
        }
        if (minutes < 60L) {
            return "il y a " + minutes + " min";
        }
        long hours = minutes / 60L;
        return hours < 48L ? "il y a " + hours + " h" : "il y a " + Plural.of(hours / 24L, "jour");
    }

    /** « Oublie les diamants » (apres ses lieux) : vrai s'il les a oublies. */
    static boolean forget(BotBrain brain, BotPlayer bot, BotRecord record, String name) {
        String family = family(name);
        if (family == null) {
            return false;
        }
        List<BotMind.Sight> kept = new ArrayList<>();
        for (BotMind.Sight sight : record.mind().sights()) {
            if (!matches(family, sight)) {
                kept.add(sight);
            } else {
                // jusqu'a ce qu'il se reconnecte, il ne le reprend pas en le revoyant
                brain.ignoredSights().add(sight);
            }
        }
        int forgotten = record.mind().sights().size() - kept.size();
        if (forgotten == 0) {
            return false;
        }
        PlayerBots.update(bot.level().getServer(), bot.getUUID(), next -> next.withMind(next.mind().withSights(kept)));
        brain.refresh();
        brain.say("D'accord, j'oublie " + Plural.of(forgotten, "filon") + ".", true);
        return true;
    }

    /** Pour l'IA : ce qu'il a vu de precieux, en une ligne (rien s'il n'a rien vu). */
    static String forAi(BotRecord record, ServerPlayer owner) {
        if (record.mind().sights().isEmpty()) {
            return "";
        }
        List<String> lines = new ArrayList<>();
        for (BotMind.Sight sight : found(record, owner, "*").subList(0, Math.min(6, record.mind().sights().size()))) {
            lines.add(name(sight).getString() + (sight.count() > 1 ? " x" + sight.count() : "") + " (" + where(owner,
                    sight) + ")");
        }
        return "- ce que tu as vu de precieux en passant : " + String.join(" ; ", lines) + ".\n";
    }

    // -- Les ordres ------------------------------------------------------------------------------------------

    /**
     * « Mine les diamants », « montre-moi le paladium », « va aux diamants que tu as vus » : vrai s'il
     * s'en occupe (ou dit pourquoi pas). « Va chercher des diamants » sans « que tu as vus » reste une
     * demande aux coffres.
     */
    static boolean order(ServerPlayer owner, BotPlayer bot, String text) {
        BotRecord record = bot.brain().record();
        if (record == null) {
            return false;
        }
        boolean seen = SEEN.matcher(text).find();
        Matcher mine = MINE.matcher(text);
        if (mine.matches()) {
            String verb = mine.group(1);
            String family = family(mine.group(2));
            boolean fetchLike = verb.equals("va chercher") || verb.equals("prends") || verb.startsWith("ramasse");
            if (family != null && (!fetchLike || seen)) {
                mine(owner, bot, record, family);
                return true;
            }
            return false;
        }
        Matcher go = GO.matcher(text);
        if (go.matches()) {
            String family = family(go.group(3));
            if (family == null || family.equals("*") && !seen) {
                return false;
            }
            List<BotMind.Sight> found = here(found(record, owner, family), bot);
            if (found.isEmpty()) {
                if (!seen && !hasSighting(family)) {
                    return false;
                }
                bot.brain().say("Je n'en ai pas vu par ici.", true);
                return true;
            }
            BotMind.Sight sight = found.getFirst();
            // a cote du filon, du cote de son proprietaire (pas dessus)
            BlockPos vein = sight.pos().pos();
            double dx = owner.getX() - (vein.getX() + 0.5d);
            double dz = owner.getZ() - (vein.getZ() + 0.5d);
            Direction side = Math.abs(dx) > Math.abs(dz) ? dx > 0.0d ? Direction.EAST : Direction.WEST
                    : dz > 0.0d ? Direction.SOUTH : Direction.NORTH;
            BlockPos spot = BotWork.safeNear(bot.level(), vein.relative(side), 2);
            // « aux diamants » : les diamants ; « au paladium » : le paladium
            String article = go.group(2) == null ? "" : switch (go.group(2)) {
                case "aux", "vers les", "jusqu'aux" -> "les ";
                case "au", "vers le", "jusqu'au" -> "le ";
                case "a la", "vers la" -> "la ";
                case "a l'" -> "l'";
                default -> "";
            };
            String said = article + go.group(3).replaceAll(" " + SEEN.pattern() + ".*$", "").trim();
            BotOrders.go(owner, new BotMind.Place(said, GlobalPos.of(sight.pos().dimension(),
                    spot == null ? sight.pos().pos() : spot)));
            if (go.group(1).contains("moi") || go.group(1).contains("nous")) {
                bot.brain().say("Suis-moi !", true);
            }
            return true;
        }
        return false;
    }

    /** Un mot qui designe un minerai precis (« diamants ») : on en parle meme sans « que tu as vu ». */
    private static boolean hasSighting(String family) {
        return !family.equals("*");
    }

    /** Ceux de sa dimension a lui (on n'y va pas d'un coup d'une dimension a l'autre). */
    private static List<BotMind.Sight> here(List<BotMind.Sight> found, BotPlayer bot) {
        List<BotMind.Sight> here = new ArrayList<>();
        for (BotMind.Sight sight : found) {
            if (sight.pos().dimension().equals(bot.level().dimension())) {
                here.add(sight);
            }
        }
        return here;
    }

    /** « Mine les diamants » : le filon le plus proche qu'il a vu, dans sa dimension. */
    static void mine(ServerPlayer owner, BotPlayer bot, BotRecord record, String family) {
        List<BotMind.Sight> found = here(found(record, owner, family), bot);
        found.removeIf(sight -> sight.kind().equals("minecraft:spawner"));
        if (found.isEmpty()) {
            bot.brain().say(family.equals("*") ? "Je n'ai rien vu de precieux a miner pour l'instant."
                    : "Je n'en ai pas vu pour l'instant. Dis \"mine\" et je creuse une galerie pour en trouver.", true);
            return;
        }
        bot.brain().mineSight(found.getFirst());
    }

    /**
     * La course : il va au filon, et mine un a un les blocs de ce genre a l'air libre (le suivant se
     * decouvre quand le precedent part), au bon outil, jamais un bloc qui touche la lave ni dans le
     * claim d'un autre. Ce qui tombe va dans son sac.
     */
    static final class Mine extends BotErrand {

        private final BotMind.Sight sight;
        private final BotDig dig = new BotDig();
        private final Set<BlockPos> skipped = new HashSet<>();
        private BlockPos current;
        private int mined;
        private boolean lava;

        Mine(BotPlayer bot, ServerLevel level, BotMind.Sight sight) {
            super(bot, level, 3600);
            this.sight = sight;
        }

        @Override
        Component doing() {
            return Component.literal("Je mine ").append(name(sight)).append(" que j'ai vu (" + mined + " pour "
                    + "l'instant).");
        }

        @Override
        void cancel(BotBrain brain) {
            super.cancel(brain);
            dig.reset();
        }

        @Override
        protected boolean tick(BotBrain brain) {
            if (current == null || !sight.kind().equals(kind(level.getBlockState(current)))) {
                dig.reset();
                current = next();
                if (current == null) {
                    finish(brain);
                    return false;
                }
            }
            Reach reach = approach(brain, current, 4.0d);
            if (reach == Reach.WALKING) {
                return true;
            }
            if (reach == Reach.STUCK) {
                skipped.add(current);
                current = null;
                return true;
            }
            if (!BotGear.toolFor(bot, level.getBlockState(current))) {
                brain.say(Component.literal("Il me faut une meilleure pioche pour ").append(name(sight))
                        .append(". Donne-m'en une, ou mets-en une au coffre."), true);
                return false;
            }
            BotDig.Result result = dig.tick(bot, level, current);
            if (result == BotDig.Result.WORKING) {
                return true;
            }
            if (result == BotDig.Result.DONE) {
                mined++;
            } else {
                skipped.add(current);
            }
            current = null;
            return true;
        }

        /** Le bloc suivant du filon : a l'air libre, le plus proche de lui (pas de lave a cote, pas d'autre claim). */
        private BlockPos next() {
            BlockPos center = sight.pos().pos();
            BlockPos best = null;
            double nearest = Double.MAX_VALUE;
            for (BlockPos pos : BlockPos.betweenClosed(center.offset(-4, -4, -4), center.offset(4, 4, 4))) {
                if (skipped.contains(pos) || !sight.kind().equals(kind(level.getBlockState(pos))) || !open(level, pos)) {
                    continue;
                }
                if (lava(pos)) {
                    lava = true;
                    continue;
                }
                if (!ClaimProtection.allows(bot, level, pos)) {
                    continue;
                }
                double distance = bot.distanceToSqr(Vec3.atCenterOf(pos));
                if (distance < nearest) {
                    nearest = distance;
                    best = pos.immutable();
                }
            }
            return best;
        }

        private boolean lava(BlockPos pos) {
            for (Direction side : Direction.values()) {
                if (level.getFluidState(pos.relative(side)).is(Fluids.LAVA)
                        || level.getFluidState(pos.relative(side)).is(Fluids.FLOWING_LAVA)) {
                    return true;
                }
            }
            return false;
        }

        /** Fini : il le dit, et oublie le filon s'il n'en reste plus a l'air libre. */
        private void finish(BotBrain brain) {
            BotRecord record = brain.record();
            if (record != null && !left(level, sight)) {
                List<BotMind.Sight> kept = new ArrayList<>(record.mind().sights());
                kept.removeIf(other -> other.kind().equals(sight.kind()) && other.pos().equals(sight.pos()));
                PlayerBots.update(level.getServer(), bot.getUUID(), next -> next.withMind(next.mind().withSights(kept)));
                brain.refresh();
            }
            if (mined == 0) {
                brain.say(lava ? "Il y a de la lave tout contre : je n'y touche pas." : "Je n'ai rien pu miner la-bas.",
                        true);
                return;
            }
            brain.say(Component.literal("Voila : ").append(name(sight)).append(" x" + mined + " mine" + (mined > 1
                    ? "s" : "") + ", c'est dans mon sac." + (lava ? " J'ai laisse ceux qui touchent la lave." : "")),
                    true);
        }
    }
}

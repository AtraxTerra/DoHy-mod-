package fr.atraxterra.dohy.teammate;

import fr.atraxterra.dohy.faction.ClaimProtection;
import fr.atraxterra.dohy.util.Plural;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ses mains sur ce qui l'entoure : ouvrir ou fermer une porte, un portillon, une trappe ; appuyer
 * sur un bouton, actionner un levier, sonner une cloche ; casser le bloc qu'on lui montre. Comme un
 * joueur : il y va, regarde la chose et fait un clic droit (ou la casse, le bon outil en main). On
 * lui montre la chose du regard (« ouvre ca ») ; sinon, il prend la plus proche de son proprietaire.
 * Une porte en fer s'ouvre par son bouton ou son levier ; une porte double, les deux battants. Jamais
 * dans le claim d'un autre.
 */
final class BotUse extends BotErrand {

    /** Ce qu'il fait d'un bloc. */
    enum Act {
        OPEN, CLOSE, PRESS, LEVER_ON, LEVER_OFF, LEVER_FLIP, RING, BREAK
    }

    /** Ce dont on lui parle. */
    enum Thing {
        ANY, DOOR, GATE, TRAPDOOR, BUTTON, LEVER, BELL
    }

    /**
     * Une demande comprise : quoi faire, a quoi, toutes les choses de ce genre (« ferme les portes »),
     * et seulement celle qu'il montre (« allume ca » : un levier au hasard pourrait tout declencher).
     */
    record Request(Act act, Thing thing, boolean all, boolean shownOnly) {

        Request(Act act, Thing thing, boolean all) {
            this(act, thing, all, false);
        }
    }

    private record Step(BlockPos pos, Act act) {
    }

    // -- Comprendre (le texte nettoye : minuscules, sans accents ni ponctuation) ----------------------------

    /** « ok », « stp », « tu peux », « est-ce que tu pourrais » : devant la demande. */
    static final Pattern POLITE = Pattern.compile("^(?:(?:ok|okay|bon|alors|eh|hey|et|euh|stp|svp"
            + "|s'?il te plait|please|vite|maintenant) )*(?:(?:est ce que |est ce qu')?(?:tu peux|peux tu"
            + "|tu pourrais|pourrais tu|tu veux bien|voudrais tu|tu voudrais|tu pourras|pourras tu|essaie de"
            + "|essaye de|il faut) )?");
    private static final Pattern OPEN = Pattern.compile("^(?:ouvre|ouvres|ouvrir|rouvre|rouvrir)(?: (?:moi|nous))?"
            + "(?: (.*))?$");
    private static final Pattern CLOSE = Pattern.compile("^(?:ferme|fermes|fermer|referme|refermer)"
            + "(?: (?:moi|nous))?(?: (.*))?$");
    private static final Pattern PRESS = Pattern.compile("^(?:appuie|appuies|appuyer|presse|presser|pousse"
            + "|pousser|enfonce|enfoncer)(?: (.*))?$");
    private static final Pattern LEVER = Pattern.compile("^(actionne|actionner|tire|tirer|abaisse|abaisser|baisse"
            + "|baisser|bascule|basculer|active|activer|allume|allumer|desactive|desactiver|eteins|eteindre)"
            + "(?: (.*))?$");
    private static final Pattern RING = Pattern.compile("^(?:sonne|sonner|fais sonner|faire sonner|carillonne)"
            + "(?: (.*))?$");
    private static final Pattern BREAK = Pattern.compile("^(casse|casser|detruis|detruire|demolis|demolir|brise"
            + "|briser|enleve|enlever|retire|retirer|vire|virer)(?: (?:moi|nous))?(?: (.*))?$");
    /** « ca », « ce bloc », « celle-la » : la chose montree. */
    private static final Pattern THIS = Pattern.compile("(?:ca|cela|ceci|ce bloc|ce block|ce truc|ce machin"
            + "|cette chose|celui la|celui ci|celle la|celle ci|le bloc|ce bloc la|ici|la|ca la|la dessus)"
            + "(?: (?:stp|svp|s'?il te plait|merci|vite|la))*");
    /** « les portes », « toutes », « tout » : toutes celles de ce genre. */
    private static final Pattern ALL = Pattern.compile("(?:^| )(?:les|toutes|tous|tout)(?: |$)");
    private static final Pattern DOOR = words("portes?|porte d'entree");
    private static final Pattern GATE = words("portillons?|barrieres?|portails?");
    private static final Pattern TRAPDOOR = words("trappes?");
    private static final Pattern BUTTON = words("boutons?");
    private static final Pattern LEVER_WORD = words("leviers?|manettes?");
    private static final Pattern BELL = words("cloches?");
    /** Ce qui ne fait que completer la demande : « la », « vite », « stp », « derriere toi ». */
    private static final Pattern FILLER = Pattern.compile("(?:^| )(?:le|la|les|l'|un|une|de|du|des|d'|sur|a|au"
            + "|toutes|tous|tout|stp|svp|s'?il te plait|merci|vite|derriere toi|derriere nous|derriere moi|pour moi"
            + "|en passant|bien|ici|la bas|labas|ca|cela|ceci|ce|cet|cette|celui|celle|truc|machin|bloc|block"
            + "|chose|dessus|dedans|devant|moi)(?= |$)");
    /** « casse-toi », « casse pas », « casse la croute » : ce n'est pas casser un bloc. */
    private static final Pattern NOT_BREAK = Pattern.compile("(?:toi|pas|rien|la croute|la tete|les pieds"
            + "|les oreilles)(?: .*)?");

    private static Pattern words(String regex) {
        return Pattern.compile("(?<![a-z0-9'])(?:" + regex + ")(?![a-z0-9])");
    }

    /**
     * La demande dans ces mots (le texte nettoye, sans « tu peux » devant), ou null : ce n'en est pas
     * une (« ferme-la » n'ouvre ni ne ferme rien ; « ouvre ton sac » est pour plus loin).
     */
    static Request understand(String text) {
        Matcher open = OPEN.matcher(text);
        if (open.matches()) {
            return opening(Act.OPEN, rest(open.group(1)));
        }
        Matcher close = CLOSE.matcher(text);
        if (close.matches()) {
            String rest = rest(close.group(1));
            // « ferme-la », « ferme ta... » : pas une porte
            if (rest.isEmpty() || rest.equals("la") || rest.startsWith("ta ") || rest.startsWith("la toi")) {
                return null;
            }
            return opening(Act.CLOSE, rest);
        }
        Matcher press = PRESS.matcher(text);
        if (press.matches()) {
            String rest = rest(press.group(1));
            if (LEVER_WORD.matcher(rest).find()) {
                return new Request(Act.LEVER_FLIP, Thing.LEVER, false);
            }
            if (BUTTON.matcher(rest).find()) {
                return new Request(Act.PRESS, Thing.BUTTON, false);
            }
            return shown(rest) ? new Request(Act.PRESS, Thing.BUTTON, false, true) : null;
        }
        Matcher lever = LEVER.matcher(text);
        if (lever.matches()) {
            String rest = rest(lever.group(2));
            String verb = lever.group(1);
            Act act = verb.startsWith("allum") || verb.startsWith("activ") ? Act.LEVER_ON
                    : verb.startsWith("etein") || verb.startsWith("desactiv") ? Act.LEVER_OFF : Act.LEVER_FLIP;
            if (LEVER_WORD.matcher(rest).find()) {
                return new Request(act, Thing.LEVER, false);
            }
            if (BUTTON.matcher(rest).find()) {
                return new Request(Act.PRESS, Thing.BUTTON, false);
            }
            // « allume », « active ca » : seulement s'il montre un levier (sinon « allume le four »...)
            return !rest.isEmpty() && shown(rest) ? new Request(act, Thing.LEVER, false, true) : null;
        }
        Matcher ring = RING.matcher(text);
        if (ring.matches()) {
            String rest = rest(ring.group(1));
            return rest.isEmpty() || BELL.matcher(rest).find() || shown(rest) ? new Request(Act.RING, Thing.BELL,
                    false) : null;
        }
        Matcher broken = BREAK.matcher(text);
        if (broken.matches()) {
            String rest = rest(broken.group(2));
            boolean sure = broken.group(1).startsWith("cass") || broken.group(1).startsWith("detrui")
                    || broken.group(1).startsWith("demol") || broken.group(1).startsWith("bris");
            // « casse » (« casse ce coffre ») : ce qu'il montre ; « enleve », « retire » : seulement « ca »,
            // « ce bloc » (« retire ton armure » n'est pas pour lui)
            return shown(rest) || sure && !NOT_BREAK.matcher(rest).matches()
                    ? new Request(Act.BREAK, Thing.ANY, false, true) : null;
        }
        return null;
    }

    /** Ouvrir ou fermer : quoi (une porte, un portillon, une trappe, ce qu'il montre), une ou toutes. */
    private static Request opening(Act act, String rest) {
        Thing thing = DOOR.matcher(rest).find() ? Thing.DOOR : GATE.matcher(rest).find() ? Thing.GATE
                : TRAPDOOR.matcher(rest).find() ? Thing.TRAPDOOR : null;
        boolean all = ALL.matcher(" " + rest + " ").find() && (thing == null || rest.matches(".*s(?: .*)?$"))
                || rest.matches("(?:tout|toutes|tous|tout ca)");
        if (thing == null) {
            if (rest.isEmpty() || shown(rest) || rest.matches("(?:tout|toutes|tous|tout ca)")) {
                return new Request(act, Thing.ANY, all);
            }
            // « ouvre le coffre », « ouvre ton sac » : pas pour lui ici
            return null;
        }
        return new Request(act, thing, all);
    }

    private static String rest(String text) {
        return text == null ? "" : text.trim();
    }

    /** « ca », « ce bloc », « ici » : la chose montree du regard (ou rien d'autre que des petits mots). */
    private static boolean shown(String rest) {
        return THIS.matcher(rest).matches() || FILLER.matcher(rest).replaceAll(" ").isBlank();
    }

    // -- Choisir ------------------------------------------------------------------------------------------

    /** Une porte, un portillon, une trappe : ce qui s'ouvre et se ferme. */
    static boolean openable(BlockState state) {
        return (state.is(BlockTags.DOORS) || state.is(BlockTags.FENCE_GATES) || state.is(BlockTags.TRAPDOORS))
                && state.hasProperty(BlockStateProperties.OPEN);
    }

    /** Ne s'ouvre pas a la main : il faut du redstone (un bouton, un levier). */
    private static boolean iron(BlockState state) {
        return state.is(Blocks.IRON_DOOR) || state.is(Blocks.IRON_TRAPDOOR);
    }

    private static boolean kind(Thing thing, BlockState state) {
        return switch (thing) {
            case ANY -> openable(state);
            case DOOR -> state.is(BlockTags.DOORS) && openable(state);
            case GATE -> state.is(BlockTags.FENCE_GATES) && openable(state);
            case TRAPDOOR -> state.is(BlockTags.TRAPDOORS) && openable(state);
            case BUTTON -> state.is(BlockTags.BUTTONS);
            case LEVER -> state.is(Blocks.LEVER);
            case BELL -> state.is(Blocks.BELL);
        };
    }

    /**
     * La course pour cette demande, ou null (il dit pourquoi) : la chose qu'il montre du regard, sinon
     * la plus proche (pres de l'endroit montre, puis autour de lui).
     */
    static BotUse plan(BotBrain brain, BotPlayer bot, ServerLevel level, ServerPlayer owner, Request request) {
        BlockHitResult hit = owner.level() == level ? BotPoint.block(owner) : null;
        BlockPos pointed = hit == null ? null : hit.getBlockPos();
        if (request.act() == Act.BREAK) {
            return breaking(brain, bot, level, pointed);
        }
        Thing thing = switch (request.act()) {
            case PRESS -> Thing.BUTTON;
            case LEVER_ON, LEVER_OFF, LEVER_FLIP -> Thing.LEVER;
            case RING -> Thing.BELL;
            default -> request.thing();
        };
        BlockPos around = owner.level() == level ? owner.blockPosition() : bot.blockPosition();
        List<BlockPos> found = new ArrayList<>();
        boolean shown = pointed != null && kind(thing, level.getBlockState(pointed));
        if (shown) {
            found.add(lower(level, pointed));
        } else {
            Predicate<BlockPos> wanted = pos -> kind(thing, level.getBlockState(pos))
                    && pending(level, new Step(pos, request.act()));
            if (pointed != null) {
                // il regarde a cote (le mur de la porte, le bloc qui porte le bouton) : tout pres de la
                found = search(level, pointed, request.shownOnly() ? 1 : 3, request.shownOnly() ? 1 : 2, wanted);
            }
            if (found.isEmpty() && request.shownOnly()) {
                brain.say("Montre-le-moi : regarde-le, et redis-le-moi.", true);
                return null;
            }
            if (found.isEmpty()) {
                found = search(level, around, thing == Thing.BELL ? 16 : 12, 3, wanted);
            }
        }
        if (found.isEmpty()) {
            brain.say(none(request, thing, level, around), true);
            return null;
        }
        if (shown && (request.act() == Act.OPEN || request.act() == Act.CLOSE)
                && !pending(level, new Step(found.getFirst(), request.act()))) {
            brain.say(request.act() == Act.OPEN ? "C'est deja ouvert." : "C'est deja ferme.", true);
            return null;
        }
        List<Step> steps = new ArrayList<>();
        Set<BlockPos> planned = new HashSet<>();
        String note = null;
        for (BlockPos pos : request.all() && !shown ? found.subList(0, Math.min(12, found.size()))
                : found.subList(0, 1)) {
            BlockState state = level.getBlockState(pos);
            if ((request.act() == Act.OPEN || request.act() == Act.CLOSE) && iron(state)) {
                Step lever = switchFor(level, bot, pos, request.act() == Act.OPEN);
                if (lever == null) {
                    if (!request.all()) {
                        brain.say(request.act() == Act.OPEN ? "C'est en fer : ca s'ouvre avec un bouton ou un "
                                + "levier, et je n'en vois pas a cote." : "C'est en fer : ca se ferme tout seul, ou "
                                + "avec son levier, et je n'en vois pas a cote.", true);
                        return null;
                    }
                    continue;
                }
                note = lever.act() == Act.PRESS ? "J'appuie sur le bouton qui l'ouvre." : "J'actionne son levier.";
                steps.add(lever);
                continue;
            }
            if (planned.add(pos)) {
                steps.add(new Step(pos, request.act()));
            }
            if (state.is(BlockTags.DOORS)) {
                // une porte double : l'autre battant aussi
                BlockPos other = partner(level, pos);
                if (other != null && pending(level, new Step(other, request.act())) && planned.add(other)) {
                    steps.add(new Step(other, request.act()));
                }
            }
        }
        int before = steps.size();
        steps.removeIf(step -> !ClaimProtection.allows(bot, level, step.pos()));
        if (steps.isEmpty()) {
            brain.say(before > 0 ? "C'est dans le claim de quelqu'un d'autre : je n'y touche pas."
                    : "Rien a faire par ici.", true);
            return null;
        }
        if (shown && steps.stream().noneMatch(step -> pending(level, step))) {
            brain.say(switch (request.act()) {
                case OPEN -> "C'est deja ouvert.";
                case CLOSE -> "C'est deja ferme.";
                case PRESS -> "Le bouton est deja enfonce.";
                case LEVER_ON -> "Le levier est deja abaisse.";
                case LEVER_OFF -> "Le levier est deja leve.";
                default -> "C'est deja fait.";
            }, true);
            return null;
        }
        String noun = noun(level, steps);
        if (note != null) {
            brain.say(note, true);
        }
        return new BotUse(bot, level, steps, request, noun, Component.literal(noun));
    }

    /** « Casse ca » : le bloc montre, s'il se casse sans danger (ni lave a cote, ni affaires dedans). */
    private static BotUse breaking(BotBrain brain, BotPlayer bot, ServerLevel level, BlockPos pointed) {
        if (pointed == null) {
            brain.say("Montre-moi le bloc : regarde-le, et redis-le-moi.", true);
            return null;
        }
        BlockState state = level.getBlockState(pointed);
        if (state.isAir()) {
            brain.say("Il n'y a rien a casser la.", true);
            return null;
        }
        if (state.getDestroySpeed(level, pointed) < 0.0f) {
            brain.say("Ca, personne ne peut le casser.", true);
            return null;
        }
        if (!ClaimProtection.allows(bot, level, pointed)) {
            brain.say("C'est dans le claim de quelqu'un d'autre : je n'y touche pas.", true);
            return null;
        }
        if (level.getBlockEntity(pointed) instanceof Container container && !container.isEmpty()) {
            brain.say("Il y a des affaires dedans : vide-le d'abord, je ne veux rien perdre.", true);
            return null;
        }
        for (Direction side : Direction.values()) {
            if (level.getFluidState(pointed.relative(side)).is(Fluids.LAVA)
                    || level.getFluidState(pointed.relative(side)).is(Fluids.FLOWING_LAVA)) {
                brain.say("Il y a de la lave juste derriere : trop dangereux.", true);
                return null;
            }
        }
        List<Step> steps = new ArrayList<>();
        steps.add(new Step(pointed.immutable(), Act.BREAK));
        return new BotUse(bot, level, steps, new Request(Act.BREAK, Thing.ANY, false), "bloc",
                state.getBlock().getName());
    }

    /** Ce qui manque, en une phrase. */
    private static String none(Request request, Thing thing, ServerLevel level, BlockPos around) {
        String what = switch (thing) {
            case DOOR -> "de porte";
            case GATE -> "de portillon";
            case TRAPDOOR -> "de trappe";
            case BUTTON -> "de bouton";
            case LEVER -> "de levier";
            case BELL -> "de cloche";
            case ANY -> "de porte ni de portillon";
        };
        boolean exists = !search(level, around, 12, 3, pos -> kind(thing, level.getBlockState(pos))).isEmpty();
        return switch (request.act()) {
            case OPEN -> exists ? "Tout est deja ouvert par ici." : "Je ne vois pas " + what + " par ici.";
            case CLOSE -> exists ? "Tout est deja ferme par ici." : "Je ne vois pas " + what + " par ici.";
            case LEVER_ON -> exists ? "Les leviers sont deja abaisses." : "Je ne vois pas " + what + " par ici.";
            case LEVER_OFF -> exists ? "Les leviers sont deja leves." : "Je ne vois pas " + what + " par ici.";
            default -> "Je ne vois pas " + what + " par ici.";
        };
    }

    /** Les blocs de ce genre autour de ce point, du plus proche au plus loin (une porte : sa moitie du bas). */
    private static List<BlockPos> search(ServerLevel level, BlockPos center, int radius, int height,
                                         Predicate<BlockPos> wanted) {
        Set<BlockPos> found = new LinkedHashSet<>();
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -height, -radius),
                center.offset(radius, height, radius))) {
            if (level.isLoaded(pos) && wanted.test(pos)) {
                found.add(lower(level, pos.immutable()));
            }
        }
        List<BlockPos> sorted = new ArrayList<>(found);
        sorted.sort(Comparator.comparingDouble(pos -> pos.distSqr(center)));
        return sorted;
    }

    /** Une porte se manipule par sa moitie du bas (les deux bougent ensemble). */
    private static BlockPos lower(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER ? pos.below()
                : pos.immutable();
    }

    /** L'autre battant d'une porte double : a cote, tourne du meme cote (null s'il n'y en a pas). */
    private static BlockPos partner(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            return null;
        }
        Direction facing = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        for (Direction side : new Direction[]{facing.getClockWise(), facing.getCounterClockWise()}) {
            BlockPos other = pos.relative(side);
            BlockState next = level.getBlockState(other);
            if (next.is(state.getBlock()) && next.hasProperty(BlockStateProperties.HORIZONTAL_FACING)
                    && next.getValue(BlockStateProperties.HORIZONTAL_FACING) == facing) {
                return lower(level, other);
            }
        }
        return null;
    }

    /**
     * Le bouton ou le levier d'une porte en fer (a deux blocs au plus) : pour l'ouvrir, un bouton ou
     * un levier leve ; pour la fermer, un levier abaisse. Le plus proche de lui.
     */
    private static Step switchFor(ServerLevel level, BotPlayer bot, BlockPos door, boolean open) {
        Step best = null;
        double nearest = Double.MAX_VALUE;
        for (BlockPos pos : BlockPos.betweenClosed(door.offset(-2, -1, -2), door.offset(2, 2, 2))) {
            BlockState state = level.getBlockState(pos);
            Act act = null;
            if (open && state.is(BlockTags.BUTTONS)) {
                act = Act.PRESS;
            } else if (state.is(Blocks.LEVER) && state.getValue(BlockStateProperties.POWERED) != open) {
                act = open ? Act.LEVER_ON : Act.LEVER_OFF;
            }
            double distance = bot.distanceToSqr(Vec3.atCenterOf(pos));
            if (act != null && distance < nearest) {
                nearest = distance;
                best = new Step(pos.immutable(), act);
            }
        }
        return best;
    }

    /** Ce qu'il y a encore a faire a ce bloc. */
    private static boolean pending(ServerLevel level, Step step) {
        BlockState state = level.getBlockState(step.pos());
        return switch (step.act()) {
            case OPEN -> openable(state) && !state.getValue(BlockStateProperties.OPEN);
            case CLOSE -> openable(state) && state.getValue(BlockStateProperties.OPEN);
            case PRESS -> state.is(BlockTags.BUTTONS) && !state.getValue(BlockStateProperties.POWERED);
            case LEVER_ON -> state.is(Blocks.LEVER) && !state.getValue(BlockStateProperties.POWERED);
            case LEVER_OFF -> state.is(Blocks.LEVER) && state.getValue(BlockStateProperties.POWERED);
            case LEVER_FLIP -> state.is(Blocks.LEVER);
            case RING -> state.is(Blocks.BELL);
            case BREAK -> !state.isAir();
        };
    }

    /** Le nom de ce qu'il manipule : « porte », « portillon », « trappe » (« passage » si c'est melange). */
    private static String noun(ServerLevel level, List<Step> steps) {
        Set<String> nouns = new LinkedHashSet<>();
        for (Step step : steps) {
            BlockState state = level.getBlockState(step.pos());
            nouns.add(state.is(BlockTags.DOORS) ? "porte" : state.is(BlockTags.FENCE_GATES) ? "portillon"
                    : state.is(BlockTags.TRAPDOORS) ? "trappe" : state.is(BlockTags.BUTTONS) ? "bouton"
                    : state.is(Blocks.LEVER) ? "levier" : state.is(Blocks.BELL) ? "cloche" : "passage");
        }
        return nouns.size() == 1 ? nouns.iterator().next() : "passage";
    }

    // -- La course ------------------------------------------------------------------------------------------

    private final List<Step> steps;
    private final Request request;
    /** Ce qu'il manipule : « porte », « portillon », « trappe »... */
    private final String noun;
    /** Le bloc a casser, dans la langue de chacun. */
    private final Component name;
    private final BotDig dig = new BotDig();
    private int index;
    private int done;
    private int failed;
    private int stuck;
    private int pause;

    private BotUse(BotPlayer bot, ServerLevel level, List<Step> steps, Request request, String noun,
                   Component name) {
        super(bot, level, 600 + 300 * steps.size());
        this.steps = steps;
        this.request = request;
        this.noun = noun;
        this.name = name;
    }

    @Override
    Component doing() {
        String the = request.all() && steps.size() > 1 ? "les " + noun + "s"
                : (noun.equals("porte") || noun.equals("trappe") || noun.equals("cloche") ? "la " : "le ") + noun;
        return switch (request.act()) {
            case OPEN -> Component.literal("J'ouvre " + the + ".");
            case CLOSE -> Component.literal("Je ferme " + the + ".");
            case PRESS -> Component.literal("Je vais appuyer sur le bouton.");
            case LEVER_ON, LEVER_OFF, LEVER_FLIP -> Component.literal("Je vais actionner le levier.");
            case RING -> Component.literal("Je vais sonner la cloche.");
            case BREAK -> Component.literal("Je casse le bloc que tu m'as montre (").append(name).append(").");
        };
    }

    @Override
    protected boolean tick(BotBrain brain) {
        if (pause > 0) {
            pause--;
            return true;
        }
        while (index < steps.size() && !pending(level, steps.get(index))) {
            index++;
        }
        if (index >= steps.size()) {
            report(brain);
            return false;
        }
        Step step = steps.get(index);
        Reach reach = approach(brain, step.pos(), step.act() == Act.BREAK ? 4.0d : 3.0d);
        if (reach == Reach.WALKING) {
            return true;
        }
        if (reach == Reach.STUCK) {
            stuck++;
            index++;
            return true;
        }
        if (step.act() == Act.BREAK) {
            BotDig.Result result = dig.tick(bot, level, step.pos());
            if (result == BotDig.Result.WORKING) {
                return true;
            }
            if (result == BotDig.Result.DONE) {
                done++;
            } else {
                failed++;
            }
            index++;
            pause = 4;
            return true;
        }
        if (use(step)) {
            done++;
        } else {
            failed++;
        }
        index++;
        pause = 6;
        return true;
    }

    @Override
    void cancel(BotBrain brain) {
        super.cancel(brain);
        dig.reset();
    }

    /** Un clic droit sur ce bloc, depuis la face qui est de son cote ; vrai si le bloc a change. */
    private boolean use(Step step) {
        BlockPos pos = step.pos();
        BlockState before = level.getBlockState(pos);
        Vec3 middle = Vec3.atCenterOf(pos);
        bot.lookAt(EntityAnchorArgument.Anchor.EYES, middle);
        if (bot.isShiftKeyDown()) {
            bot.setShiftKeyDown(false);
        }
        bot.swing(InteractionHand.MAIN_HAND, true);
        for (Direction face : faces(middle)) {
            // une cloche ne sonne que frappee sur le bon cote, plus bas que son sommet : on essaie. La
            // main est vide pour le jeu : si le bloc ne repond pas, rien de ce qu'il tient n'est pose.
            Vec3 at = middle.add(face.getStepX() * 0.5d, step.act() == Act.RING ? -0.1d : 0.0d,
                    face.getStepZ() * 0.5d);
            InteractionResult result = bot.gameMode.useItemOn(bot, level, ItemStack.EMPTY,
                    InteractionHand.MAIN_HAND, new BlockHitResult(at, face, pos, false));
            if (step.act() == Act.RING) {
                if (result.consumesAction()) {
                    return true;
                }
                continue;
            }
            return level.getBlockState(pos) != before;
        }
        return false;
    }

    /** Les faces de cote, la plus tournee vers lui d'abord. */
    private List<Direction> faces(Vec3 middle) {
        List<Direction> faces = new ArrayList<>(List.of(Direction.NORTH, Direction.SOUTH, Direction.EAST,
                Direction.WEST));
        double dx = bot.getX() - middle.x;
        double dz = bot.getZ() - middle.z;
        faces.sort(Comparator.comparingDouble(face -> -(face.getStepX() * dx + face.getStepZ() * dz)));
        return faces;
    }

    /** Le bilan, en une phrase. */
    private void report(BotBrain brain) {
        if (done == 0) {
            brain.say(stuck > 0 ? "Je n'arrive pas jusque-la." : failed == 0 ? "C'est deja fait."
                    : switch (request.act()) {
                        case OPEN -> "Ca ne veut pas s'ouvrir.";
                        case CLOSE -> "Ca ne veut pas se fermer.";
                        case BREAK -> "Je n'arrive pas a le casser : il me faudrait le bon outil.";
                        case RING -> "Elle ne veut pas sonner.";
                        default -> "Ca ne bouge pas.";
                    }, true);
            return;
        }
        brain.say(switch (request.act()) {
            case OPEN -> request.all() && done > 1 ? "J'ai ouvert " + Plural.of(done, noun) + "." : "C'est ouvert.";
            case CLOSE -> request.all() && done > 1 ? "J'ai ferme " + Plural.of(done, noun) + "." : "C'est ferme.";
            case PRESS -> "J'ai appuye sur le bouton.";
            case LEVER_ON, LEVER_OFF, LEVER_FLIP -> "J'ai actionne le levier.";
            case RING -> brain.talk().pick("ring", "Ding, dong !", "Ca sonne !", "Dong !");
            case BREAK -> "C'est casse.";
        }, true);
    }
}

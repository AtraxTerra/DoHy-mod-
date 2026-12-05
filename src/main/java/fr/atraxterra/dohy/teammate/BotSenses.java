package fr.atraxterra.dohy.teammate;

import fr.atraxterra.dohy.faction.ClaimProtection;
import fr.atraxterra.dohy.util.Plural;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Ce qu'il voit autour de lui, comme un joueur qui regarde : les monstres (et d'ou ils viennent,
 * vus de son proprietaire : devant, derriere, a gauche), les joueurs, les animaux, les objets au
 * sol ; a huit blocs, les coffres, les fours, les lits, les portes, les cultures mures, les minerais
 * a l'air libre (jamais ceux caches dans la roche : il ne voit pas a travers), la lave et l'eau ; la
 * lumiere. De quoi repondre a « qu'est-ce que tu vois ? », « y a du danger ? », « c'est quoi ca ? »,
 * et de quoi renseigner l'IA. Les noms sont ceux du jeu : chacun les lit dans sa langue.
 */
final class BotSenses {

    /** Jusqu'ou il voit les monstres et les joueurs. */
    static final double FAR = 24.0d;
    /** Les animaux, les objets au sol. */
    private static final double NEAR = 16.0d;
    /** Les blocs remarquables autour de lui. */
    private static final int BLOCKS = 8;

    private BotSenses() {
    }

    /** Des entites du meme genre : leur nom, combien, la plus proche. */
    private record Group(Component name, int count, Entity nearest, double distance) {
    }

    /** Un bloc remarquable : son genre (pour les compter ensemble), son nom, combien. */
    private record Spotted(String kind, Component name, int count) {
    }

    // -- Ce qu'il voit ------------------------------------------------------------------------------------

    /** « Qu'est-ce que tu vois ? » : en quelques phrases, le plus important d'abord. */
    static Component around(BotPlayer bot, ServerPlayer owner) {
        ServerLevel level = bot.level();
        Vec3 from = from(bot, owner);
        MutableComponent text = Component.empty();
        List<Group> monsters = groups(level.getEntities((Entity) null, box(from, FAR),
                entity -> entity instanceof Enemy && entity.isAlive()), from);
        if (monsters.isEmpty()) {
            text.append("Pas de monstre en vue.");
        } else {
            text.append("Des monstres : ").append(list(monsters, owner, 3)).append(".");
        }
        List<Group> others = new ArrayList<>(groups(level.getEntities((Entity) null, box(from, FAR),
                entity -> entity instanceof Player player && player != bot && player != owner && !player.isSpectator()),
                from));
        others.addAll(groups(level.getEntities((Entity) null, box(from, NEAR),
                entity -> (entity instanceof Animal || entity instanceof AbstractVillager) && entity.isAlive()), from));
        if (!others.isEmpty()) {
            text.append(" Autour : ").append(list(others, null, 5)).append(".");
        }
        int drops = level.getEntities((Entity) null, box(from, BLOCKS), entity -> entity instanceof ItemEntity)
                .size();
        List<Spotted> things = blocks(level, BlockPos.containing(from));
        if (!things.isEmpty() || drops > 0) {
            text.append(" Ici : ");
            boolean first = true;
            for (Spotted thing : things.subList(0, Math.min(6, things.size()))) {
                if (!first) {
                    text.append(", ");
                }
                first = false;
                text.append(thing.name());
                if (thing.count() > 1) {
                    text.append(" x" + thing.count());
                }
            }
            if (drops > 0) {
                text.append((first ? "" : ", ") + Plural.of(drops, "objet", "objets") + " par terre");
            }
            text.append(".");
        }
        String warning = warning(level, bot, owner, from);
        if (warning != null) {
            text.append(" " + warning);
        }
        return text;
    }

    /** « Y a du danger ? » : les monstres les plus proches (d'ou ils viennent), la lave, le noir. */
    static Component danger(BotPlayer bot, ServerPlayer owner) {
        ServerLevel level = bot.level();
        Vec3 from = from(bot, owner);
        List<Entity> monsters = new ArrayList<>(level.getEntities((Entity) null, box(from, FAR),
                entity -> entity instanceof Enemy && entity.isAlive()));
        monsters.sort(Comparator.comparingDouble(entity -> entity.distanceToSqr(from)));
        MutableComponent text = Component.empty();
        if (monsters.isEmpty()) {
            text.append("Rien a signaler : pas de monstre a " + Math.round(FAR) + " blocs.");
        } else {
            Entity nearest = monsters.getFirst();
            boolean close = nearest.distanceToSqr(from) < 8.0d * 8.0d;
            text.append(close ? "Attention : " : "Oui, au loin : ");
            for (int index = 0; index < Math.min(3, monsters.size()); index++) {
                Entity monster = monsters.get(index);
                if (index > 0) {
                    text.append(", ");
                }
                text.append(monster.getName()).append(" " + place(owner, bot, monster.position()));
            }
            if (monsters.size() > 3) {
                text.append(" et " + Plural.of(monsters.size() - 3, "autre"));
            }
            text.append(".");
            if (monsters.stream().anyMatch(entity -> entity instanceof Creeper
                    && entity.distanceToSqr(from) < 10.0d * 10.0d)) {
                text.append(" Un creeper : eloigne-toi, je m'en occupe.");
            }
        }
        String warning = warning(level, bot, owner, from);
        if (warning != null) {
            text.append(" " + warning);
        }
        return text;
    }

    /** « C'est quoi ca ? » : la chose qu'il regarde, et ce qui est utile d'en savoir. */
    static Component what(BotPlayer bot, ServerPlayer owner) {
        if (owner.level() != bot.level()) {
            return Component.literal("Je ne suis pas pres de toi : je ne vois pas ce que tu regardes.");
        }
        Entity entity = BotPoint.entity(owner, found -> found instanceof LivingEntity || BotPoint.vehicle(found)
                || found instanceof ItemEntity);
        BlockHitResult hit = BotPoint.block(owner);
        if (entity != null) {
            return creature(bot, owner, entity);
        }
        if (hit == null) {
            return Component.literal("Je ne vois pas ce que tu montres : regarde la chose, de plus pres.");
        }
        return block(bot, owner, hit.getBlockPos());
    }

    /** Pour l'IA : ce qu'il voit, en quelques lignes. */
    static String forAi(BotPlayer bot, ServerPlayer owner) {
        StringBuilder text = new StringBuilder();
        text.append("- autour de toi : ").append(around(bot, owner).getString()).append('\n');
        if (owner.level() == bot.level()) {
            Component looked = what(bot, owner);
            text.append("- ce que ").append(owner.getGameProfile().name()).append(" regarde : ")
                    .append(looked.getString()).append('\n');
        }
        return text.toString();
    }

    // -- Les details ----------------------------------------------------------------------------------------

    /** D'ou il regarde : pres de son proprietaire, de chez lui (ce que son proprietaire voit aussi). */
    private static Vec3 from(BotPlayer bot, ServerPlayer owner) {
        return owner != null && owner.level() == bot.level() && bot.distanceToSqr(owner) < 32.0d * 32.0d
                ? owner.position() : bot.position();
    }

    private static AABB box(Vec3 center, double radius) {
        return new AABB(center, center).inflate(radius, radius / 2.0d, radius);
    }

    private static List<Group> groups(List<Entity> entities, Vec3 from) {
        Map<Object, Group> groups = new LinkedHashMap<>();
        for (Entity entity : entities) {
            Object key = entity instanceof Player player ? player.getUUID() : entity.getType();
            double distance = entity.distanceToSqr(from);
            Group group = groups.get(key);
            if (group == null) {
                groups.put(key, new Group(entity instanceof Player ? entity.getName()
                        : entity.getType().getDescription(), 1, entity, distance));
            } else {
                boolean nearer = distance < group.distance();
                groups.put(key, new Group(group.name(), group.count() + 1, nearer ? entity : group.nearest(),
                        nearer ? distance : group.distance()));
            }
        }
        List<Group> sorted = new ArrayList<>(groups.values());
        sorted.sort(Comparator.comparingDouble(Group::distance));
        return sorted;
    }

    /** « Zombie x2 (8 blocs devant toi), Creeper (5 blocs derriere toi) ». */
    private static Component list(List<Group> groups, ServerPlayer owner, int max) {
        MutableComponent text = Component.empty();
        for (int index = 0; index < Math.min(max, groups.size()); index++) {
            Group group = groups.get(index);
            if (index > 0) {
                text.append(", ");
            }
            text.append(group.name());
            if (group.count() > 1) {
                text.append(" x" + group.count());
            }
            if (owner != null) {
                text.append(" (" + place(owner, null, group.nearest().position()) + ")");
            }
        }
        if (groups.size() > max) {
            text.append(" et " + Plural.of(groups.size() - max, "autre chose", "autres choses"));
        }
        return text;
    }

    /**
     * Ou est ce point vu de son proprietaire : « a 8 blocs devant toi », « juste derriere toi »,
     * « a 12 blocs a ta gauche » ; vu de lui-meme, au loin : « a 30 blocs au nord ».
     */
    static String place(ServerPlayer owner, BotPlayer bot, Vec3 at) {
        if (owner == null || bot != null && owner.level() != bot.level()) {
            Vec3 from = bot == null ? at : bot.position();
            return "a " + Plural.of(Math.round(Math.sqrt(from.distanceToSqr(at))), "bloc") + " "
                    + BotTalk.direction(at.x - from.x, at.z - from.z);
        }
        double dx = at.x - owner.getX();
        double dz = at.z - owner.getZ();
        double distance = Math.sqrt(dx * dx + dz * dz + Mth.square(at.y - owner.getY()));
        float yaw = owner.getYRot() * Mth.DEG_TO_RAD;
        double ahead = dx * -Mth.sin(yaw) + dz * Mth.cos(yaw);
        double right = dx * -Mth.cos(yaw) + dz * -Mth.sin(yaw);
        String side;
        if (Math.abs(ahead) >= Math.abs(right)) {
            side = ahead >= 0.0d ? "devant toi" : "derriere toi";
        } else {
            side = right >= 0.0d ? "a ta droite" : "a ta gauche";
        }
        String height = at.y - owner.getY() > 4.0d ? ", plus haut" : owner.getY() - at.y > 4.0d ? ", plus bas" : "";
        return distance < 3.0d ? "juste " + side + height
                : "a " + Plural.of(Math.round(distance), "bloc") + " " + side + height;
    }

    /** Ce qui merite d'etre dit en plus : de la lave tout pres, le noir ou les monstres apparaissent. */
    private static String warning(ServerLevel level, BotPlayer bot, ServerPlayer owner, Vec3 from) {
        BlockPos center = BlockPos.containing(from);
        BlockPos lava = null;
        double nearest = Double.MAX_VALUE;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-6, -3, -6), center.offset(6, 3, 6))) {
            if (level.isLoaded(pos) && (level.getFluidState(pos).is(Fluids.LAVA)
                    || level.getFluidState(pos).is(Fluids.FLOWING_LAVA))) {
                double distance = pos.distSqr(center);
                if (distance < nearest) {
                    nearest = distance;
                    lava = pos.immutable();
                }
            }
        }
        if (lava != null) {
            return "De la lave " + place(owner, bot, Vec3.atCenterOf(lava)) + " : attention ou tu marches.";
        }
        if (level.getBrightness(LightLayer.BLOCK, center) == 0 && (level.getBrightness(LightLayer.SKY, center) == 0
                || level.isDarkOutside())) {
            return "Il fait noir ici : des monstres peuvent apparaitre (je peux eclairer le coin).";
        }
        return null;
    }

    /** Les blocs remarquables a huit blocs, du plus utile au plus banal (les minerais caches, non). */
    private static List<Spotted> blocks(ServerLevel level, BlockPos center) {
        Map<String, Spotted> found = new LinkedHashMap<>();
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-BLOCKS, -4, -BLOCKS),
                center.offset(BLOCKS, 4, BLOCKS))) {
            if (!level.isLoaded(pos)) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) {
                continue;
            }
            String kind = kind(level, pos, state);
            if (kind == null) {
                continue;
            }
            Spotted seen = found.get(kind);
            Component name = kind.startsWith("ripe:") ? Component.empty().append(state.getBlock().getName())
                    .append(" a recolter") : kind.startsWith("container:") || kind.startsWith("machine:")
                    ? BotStock.name(level, pos) : state.getBlock().getName();
            found.put(kind, seen == null ? new Spotted(kind, name, 1) : new Spotted(kind, seen.name(),
                    seen.count() + 1));
        }
        List<Spotted> sorted = new ArrayList<>(found.values());
        sorted.sort(Comparator.comparingInt(spotted -> rank(spotted.kind())));
        return sorted;
    }

    /** Ce qui compte dans un bloc (null : rien a en dire) ; deux blocs du meme genre se comptent ensemble. */
    private static String kind(ServerLevel level, BlockPos pos, BlockState state) {
        if (state.is(Blocks.SPAWNER)) {
            return "spawner";
        }
        if (state.is(Tags.Blocks.ORES) && exposed(level, pos)) {
            return "ore:" + state.getBlock().getDescriptionId();
        }
        if (BotWork.isRipe(level, pos)) {
            return "ripe:" + state.getBlock().getDescriptionId();
        }
        if (level.getBlockEntity(pos) instanceof AbstractFurnaceBlockEntity) {
            return "furnace:" + state.getBlock().getDescriptionId();
        }
        if (level.getBlockEntity(pos) instanceof Container) {
            return "container:" + state.getBlock().getDescriptionId();
        }
        if (level.getBlockEntity(pos) != null && BotHands.holds(level, pos)) {
            // un tiroir, une caisse, une machine d'un mod
            String kind = BotWork.storage(level, pos) ? "container:" : "machine:";
            return kind + state.getBlock().getDescriptionId();
        }
        if (state.getBlock() instanceof BedBlock && state.getValue(BlockStateProperties.BED_PART) == BedPart.HEAD) {
            return "bed";
        }
        if (state.is(Blocks.CRAFTING_TABLE)) {
            return "crafting";
        }
        if (state.is(BlockTags.DOORS) && state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER) {
            return "door:" + state.getBlock().getDescriptionId();
        }
        return null;
    }

    private static int rank(String kind) {
        return kind.equals("spawner") ? 0 : kind.startsWith("ore:") ? 1 : kind.startsWith("ripe:") ? 2
                : kind.startsWith("container:") ? 3 : kind.startsWith("furnace:") || kind.startsWith("machine:") ? 4
                : kind.equals("bed") ? 5 : kind.equals("crafting") ? 6 : 7;
    }

    /** A l'air libre : un joueur le verrait (une face qui donne sur de l'air ou de l'eau). */
    private static boolean exposed(ServerLevel level, BlockPos pos) {
        for (Direction side : Direction.values()) {
            BlockState next = level.getBlockState(pos.relative(side));
            if (next.isAir() || !next.getFluidState().isEmpty()
                    && next.getCollisionShape(level, pos.relative(side)).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** Un etre ou un objet : son nom, et ce qu'il est utile d'en savoir. */
    private static Component creature(BotPlayer bot, ServerPlayer owner, Entity entity) {
        String far = place(owner, bot, entity.position());
        MutableComponent text = Component.literal("C'est ");
        if (entity instanceof ItemEntity item) {
            ItemStack stack = item.getItem();
            return text.append("un objet par terre : ").append(stack.getHoverName())
                    .append((stack.getCount() > 1 ? " x" + stack.getCount() : "") + ", " + far + ".");
        }
        if (entity == bot) {
            return Component.literal("C'est moi !");
        }
        if (entity instanceof Player player) {
            return text.append(player.getName()).append(player instanceof BotPlayer ? ", un coequipier"
                    : ", un joueur").append(", " + far + ".");
        }
        text.append(entity.getName());
        if (entity instanceof LivingEntity living) {
            text.append(" (" + Math.round(living.getHealth()) + " points de vie sur " + Math.round(living.getMaxHealth())
                    + ")");
            if (entity instanceof Enemy) {
                text.append(entity instanceof Creeper ? " : un creeper, ne le laisse pas approcher"
                        : " : un monstre");
            }
        }
        if (BotPoint.vehicle(entity)) {
            text.append(BotPoint.free(entity) ? " : il reste de la place (dis-moi : monte avec moi)" : " : complet");
        }
        return text.append(", " + far + ".");
    }

    /** Un bloc : son nom, et ce qu'il est utile d'en savoir (mur ou pas, l'outil qu'il faut, ouvert...). */
    private static Component block(BotPlayer bot, ServerPlayer owner, BlockPos pos) {
        ServerLevel level = bot.level();
        BlockState state = level.getBlockState(pos);
        MutableComponent text = Component.literal("C'est ").append(BotHands.holds(level, pos)
                ? BotStock.name(level, pos) : state.getBlock().getName());
        if (BotWork.isRipe(level, pos)) {
            text.append(" : c'est mur, a recolter");
        } else if (state.getBlock() instanceof CropBlock) {
            text.append(" : ce n'est pas encore mur");
        } else if (state.is(Blocks.SPAWNER)) {
            text.append(" : un generateur de monstres, attention");
        } else if (BotUse.openable(state)) {
            text.append(state.getValue(BlockStateProperties.OPEN) ? " (ouvert)" : " (ferme)");
        } else if (state.is(Blocks.LEVER)) {
            text.append(state.getValue(BlockStateProperties.POWERED) ? " (abaisse)" : " (leve)");
        } else if (BotHands.holds(level, pos) && ClaimProtection.allows(bot, level, pos)) {
            // un coffre, un tiroir, une machine : ce qu'il y a dedans, s'il se laisse voir
            if (BotHands.readable(level, pos)) {
                text.append(" : ").append(BotStock.summary(level, pos));
            } else {
                text.append(" : je ne vois pas dedans d'ici").append(BotHands.gauges(level, pos));
            }
        } else if (state.requiresCorrectToolForDrops()) {
            text.append(tool(bot, state) ? " : j'ai ce qu'il faut pour le casser"
                    : " : il me faudrait un meilleur outil pour le casser");
        }
        return text.append(", " + place(owner, bot, Vec3.atCenterOf(pos)) + ".");
    }

    /** Il a dans son sac un outil qui recolte ce bloc. */
    private static boolean tool(BotPlayer bot, BlockState state) {
        for (int slot = 0; slot < bot.getInventory().getContainerSize(); slot++) {
            ItemStack stack = bot.getInventory().getItem(slot);
            if (!stack.isEmpty() && stack.isCorrectToolForDrops(state)) {
                return true;
            }
        }
        return false;
    }

    /** Le creeper le plus proche derriere son proprietaire, a moins de six blocs (null : aucun). */
    static Creeper creeperBehind(ServerPlayer owner) {
        Creeper found = null;
        double nearest = 6.0d * 6.0d;
        for (Creeper creeper : owner.level().getEntitiesOfClass(Creeper.class, owner.getBoundingBox().inflate(6.0d),
                Entity::isAlive)) {
            double distance = creeper.distanceToSqr(owner);
            if (distance < nearest && place(owner, null, creeper.position()).contains("derriere")) {
                nearest = distance;
                found = creeper;
            }
        }
        return found;
    }
}

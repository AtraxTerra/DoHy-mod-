package fr.atraxterra.dohy.teammate;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Optional;

/**
 * Un chantier du coequipier : la forme, la boite qu'elle occupe, le bloc a poser, la porte d'une
 * piece et la dimension. Il le garde en tete (il reprend apres un redemarrage, comme sa mine) ;
 * l'outil de chantier de son proprietaire en porte une copie, pour l'hologramme.
 *
 * <p>Les coins sont des blocs cliques : creuser descend a partir d'eux (eux compris), un sol les
 * remplace, les murs, la piece et le remplissage se dressent dessus. Deux coins a des hauteurs
 * differentes donnent la hauteur (ou la profondeur) sans qu'on la dise.
 *
 * @param block  le bloc a poser (son identifiant d'objet) ; vide pour creuser
 * @param door   la case du bas de la porte d'une piece (deux de haut)
 * @param column remplir en comblant : chaque colonne de la zone, du bloc clique vers le bas, jusqu'au
 *               premier bloc plein (un trou se comble sans remplir la grotte qui passe dessous)
 */
public record SiteJob(Shape shape, BlockPos min, BlockPos max, String block, Optional<BlockPos> door,
                      String dimension, boolean column) {

    /** Le plus grand cote d'une zone. */
    public static final int MAX_SIDE = 64;
    /** La plus grande profondeur a creuser (ou a remplir). */
    public static final int MAX_DEPTH = 32;
    /** Le plus haut qu'il batit : ce qu'il atteint debout sur le sol. */
    public static final int MAX_BUILD = 6;
    /** Le plus de cases d'un chantier. */
    public static final int MAX_CELLS = 32_768;

    /** Les formes. */
    public enum Shape {
        DIG("Creuser", "creuse", Items.IRON_SHOVEL),
        FLOOR("Sol", "sol", Items.OAK_PLANKS),
        WALLS("Murs", "murs", Items.STONE_BRICKS),
        FILL("Remplir", "remplis", Items.DIRT),
        ROOM("Piece creuse", "piece", Items.OAK_DOOR);

        private final String label;
        private final String word;
        private final Item icon;

        Shape(String label, String word, Item icon) {
            this.label = label;
            this.word = word;
            this.icon = icon;
        }

        public String label() {
            return label;
        }

        /** Le mot du chat (« creuse », « murs »...) : la commande et l'IA. */
        public String word() {
            return word;
        }

        public Item icon() {
            return icon;
        }

        /** Il pose des blocs (tout sauf creuser). */
        public boolean builds() {
            return this != DIG;
        }

        /** Un nom inconnu (une forme retiree) : remplir, la moins destructrice. */
        public static Shape byName(String name) {
            for (Shape shape : values()) {
                if (shape.name().equals(name)) {
                    return shape;
                }
            }
            return FILL;
        }
    }

    /** Ce qu'une case doit devenir. */
    public enum Want {
        /** Hors du chantier. */
        NONE,
        /** Vide (creuser, l'interieur d'une piece, sa porte). */
        AIR,
        /** Le bloc du chantier, quoi qu'il y ait (on remplace). */
        BLOCK,
        /** Le bloc du chantier, seulement si la case est vide (remplir). */
        FILL
    }

    /** Ou en est une case. */
    public enum Status {
        /** Hors du chantier (ou un plein que le remplissage laisse). */
        NONE,
        DONE,
        TO_DIG,
        TO_PLACE,
        /** Un autre bloc a la place du bon : a casser, puis a poser. */
        TO_REPLACE
    }

    public record Plan(SiteJob job, String refusal) {
        static Plan refuse(String refusal) {
            return new Plan(null, refusal);
        }
    }

    public static final Codec<SiteJob> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.xmap(Shape::byName, Shape::name).fieldOf("shape").forGetter(SiteJob::shape),
            BlockPos.CODEC.fieldOf("min").forGetter(SiteJob::min),
            BlockPos.CODEC.fieldOf("max").forGetter(SiteJob::max),
            Codec.STRING.optionalFieldOf("block", "").forGetter(SiteJob::block),
            BlockPos.CODEC.optionalFieldOf("door").forGetter(SiteJob::door),
            Codec.STRING.optionalFieldOf("dimension", "minecraft:overworld").forGetter(SiteJob::dimension),
            Codec.BOOL.optionalFieldOf("column", false).forGetter(SiteJob::column)
    ).apply(instance, SiteJob::new));

    public static final StreamCodec<ByteBuf, SiteJob> STREAM_CODEC = StreamCodec.of(SiteJob::write, SiteJob::read);

    private static void write(ByteBuf buffer, SiteJob job) {
        ByteBufCodecs.VAR_INT.encode(buffer, job.shape().ordinal());
        BlockPos.STREAM_CODEC.encode(buffer, job.min());
        BlockPos.STREAM_CODEC.encode(buffer, job.max());
        ByteBufCodecs.STRING_UTF8.encode(buffer, job.block());
        ByteBufCodecs.optional(BlockPos.STREAM_CODEC).encode(buffer, job.door());
        ByteBufCodecs.STRING_UTF8.encode(buffer, job.dimension());
        ByteBufCodecs.BOOL.encode(buffer, job.column());
    }

    private static SiteJob read(ByteBuf buffer) {
        int ordinal = ByteBufCodecs.VAR_INT.decode(buffer);
        Shape shape = ordinal >= 0 && ordinal < Shape.values().length ? Shape.values()[ordinal] : Shape.FILL;
        BlockPos min = BlockPos.STREAM_CODEC.decode(buffer);
        BlockPos max = BlockPos.STREAM_CODEC.decode(buffer);
        String block = ByteBufCodecs.STRING_UTF8.decode(buffer);
        Optional<BlockPos> door = ByteBufCodecs.optional(BlockPos.STREAM_CODEC).decode(buffer);
        String dimension = ByteBufCodecs.STRING_UTF8.decode(buffer);
        boolean column = ByteBufCodecs.BOOL.decode(buffer);
        return new SiteJob(shape, min, max, block, door, dimension, column);
    }

    // -- La boite ---------------------------------------------------------------------------------------

    public int width() {
        return max.getX() - min.getX() + 1;
    }

    public int length() {
        return max.getZ() - min.getZ() + 1;
    }

    public int height() {
        return max.getY() - min.getY() + 1;
    }

    public boolean contains(BlockPos pos) {
        return pos.getX() >= min.getX() && pos.getX() <= max.getX() && pos.getY() >= min.getY()
                && pos.getY() <= max.getY() && pos.getZ() >= min.getZ() && pos.getZ() <= max.getZ();
    }

    /** Dans l'emprise au sol (les colonnes de la zone), a n'importe quelle hauteur. */
    public boolean over(BlockPos pos) {
        return pos.getX() >= min.getX() && pos.getX() <= max.getX() && pos.getZ() >= min.getZ()
                && pos.getZ() <= max.getZ();
    }

    /** Le milieu de la zone, au niveau du haut. */
    public BlockPos center() {
        return new BlockPos((min.getX() + max.getX()) / 2, max.getY(), (min.getZ() + max.getZ()) / 2);
    }

    /** Le tour de la zone. */
    public boolean edge(BlockPos pos) {
        return pos.getX() == min.getX() || pos.getX() == max.getX() || pos.getZ() == min.getZ()
                || pos.getZ() == max.getZ();
    }

    /** La porte d'une piece (ses deux cases). */
    public boolean doorway(BlockPos pos) {
        return door.isPresent() && (pos.equals(door.get()) || pos.equals(door.get().above()));
    }

    // -- Le bloc ----------------------------------------------------------------------------------------

    public Item item() {
        Identifier id = block.isEmpty() ? null : Identifier.tryParse(block);
        return id == null ? Items.AIR : BuiltInRegistries.ITEM.getOptional(id).orElse(Items.AIR);
    }

    public Block target() {
        return item() instanceof BlockItem blockItem ? blockItem.getBlock() : Blocks.AIR;
    }

    /** Ce chantier casse-t-il des blocs (creuser, vider une piece, remplacer un sol ou un mur) ? */
    public boolean digs() {
        return shape != Shape.FILL;
    }

    // -- Les cases --------------------------------------------------------------------------------------

    public Want want(BlockPos pos) {
        if (!contains(pos)) {
            return Want.NONE;
        }
        return switch (shape) {
            case DIG -> Want.AIR;
            case FLOOR -> pos.getY() == min.getY() ? Want.BLOCK : Want.NONE;
            case WALLS -> edge(pos) ? Want.BLOCK : Want.NONE;
            case FILL -> Want.FILL;
            case ROOM -> doorway(pos) ? Want.AIR
                    : pos.getY() == min.getY() || pos.getY() == max.getY() || edge(pos) ? Want.BLOCK : Want.AIR;
        };
    }

    /** Une case ou poser sans rien casser : vide, ou une plante, de la neige, un liquide. */
    public static boolean open(BlockState state) {
        return state.isAir() || state.canBeReplaced();
    }

    /** Ou en est cette case, d'apres le monde. */
    public Status status(BlockGetter level, BlockPos pos) {
        Want want = want(pos);
        if (want == Want.NONE) {
            return Status.NONE;
        }
        BlockState state = level.getBlockState(pos);
        return switch (want) {
            case AIR -> state.isAir() || state.getBlock() instanceof LiquidBlock ? Status.DONE : Status.TO_DIG;
            case BLOCK -> state.is(target()) ? Status.DONE : open(state) ? Status.TO_PLACE : Status.TO_REPLACE;
            case FILL -> {
                // un plein qui n'est pas le bloc du chantier reste tel quel ; en comblant, seulement ce
                // qui s'ouvre jusqu'au bloc clique
                boolean filled = state.is(target());
                if (!filled && !open(state) || column && !openAbove(level, pos)) {
                    yield Status.NONE;
                }
                yield filled ? Status.DONE : Status.TO_PLACE;
            }
            case NONE -> Status.NONE;
        };
    }

    /** En comblant : rien de plein entre cette case et le bloc clique (sauf ce qu'il a deja pose). */
    private boolean openAbove(BlockGetter level, BlockPos pos) {
        Block target = target();
        BlockPos.MutableBlockPos at = pos.mutable();
        for (int y = pos.getY() + 1; y <= max.getY(); y++) {
            at.setY(y);
            BlockState state = level.getBlockState(at);
            if (!open(state) && !state.is(target)) {
                return false;
            }
        }
        return true;
    }

    // -- Le plan ----------------------------------------------------------------------------------------

    /**
     * Le chantier de cette forme dans la zone de l'outil. {@code height} : la hauteur (ou la
     * profondeur) dite, 0 pour celle des coins ; {@code down} : « sur 3 de profondeur » pour remplir ;
     * {@code owner} : ou se tient son proprietaire (la porte d'une piece est de son cote).
     */
    public static Plan plan(SiteMark mark, Shape shape, int height, boolean down, String block, BlockPos owner,
                            int bottom, int roof) {
        if (!mark.complete()) {
            return Plan.refuse("Montre-moi la zone : clic droit sur deux coins avec l'outil de chantier.");
        }
        BlockPos a = mark.first().orElseThrow();
        BlockPos b = mark.second().orElseThrow();
        int minX = Math.min(a.getX(), b.getX());
        int maxX = Math.max(a.getX(), b.getX());
        int minZ = Math.min(a.getZ(), b.getZ());
        int maxZ = Math.max(a.getZ(), b.getZ());
        int ground = Math.min(a.getY(), b.getY());
        int top = Math.max(a.getY(), b.getY());
        int span = top - ground;
        int width = maxX - minX + 1;
        int length = maxZ - minZ + 1;
        if (width > MAX_SIDE || length > MAX_SIDE) {
            return Plan.refuse("Trop grand : " + width + " x " + length + " (" + MAX_SIDE + " x " + MAX_SIDE
                    + " au plus).");
        }
        int y0;
        int y1;
        boolean column = false;
        Optional<BlockPos> door = Optional.empty();
        switch (shape) {
            case DIG -> {
                int depth = height > 0 ? height : span + 1;
                if (depth > MAX_DEPTH) {
                    return Plan.refuse("Trop profond : " + MAX_DEPTH + " blocs au plus.");
                }
                y1 = top;
                y0 = top - depth + 1;
            }
            case FLOOR -> {
                y0 = ground;
                y1 = ground;
            }
            case WALLS -> {
                int rise = height > 0 ? height : span > 0 ? span : 3;
                if (rise > MAX_BUILD) {
                    return Plan.refuse("Plus haut que " + MAX_BUILD + " blocs, je ne l'atteins pas depuis le sol.");
                }
                y0 = ground + 1;
                y1 = ground + rise;
            }
            case FILL -> {
                if (height > MAX_DEPTH) {
                    return Plan.refuse("Trop haut : " + MAX_DEPTH + " blocs au plus.");
                }
                if (height > 0 && down) {
                    y1 = ground;
                    y0 = ground - height + 1;
                } else if (height > 0) {
                    y0 = ground + 1;
                    y1 = ground + height;
                } else if (span > 0) {
                    y0 = ground;
                    y1 = top;
                } else {
                    column = true;
                    y1 = ground;
                    y0 = ground - MAX_DEPTH + 1;
                }
            }
            case ROOM -> {
                int rise = height > 0 ? height : span >= 3 ? span : 4;
                if (rise < 3) {
                    return Plan.refuse("Une piece se fait sur 3 de haut au moins : deux pour passer, et le plafond.");
                }
                if (rise > MAX_BUILD) {
                    return Plan.refuse("Plus haut que " + MAX_BUILD + " blocs, je ne l'atteins pas depuis le sol.");
                }
                if (width < 3 || length < 3) {
                    return Plan.refuse("Trop etroit pour une piece : 3 x 3 au moins.");
                }
                y0 = ground;
                y1 = ground + rise;
                door = Optional.of(doorCell(minX, maxX, minZ, maxZ, ground + 1, owner));
            }
            default -> throw new IllegalStateException();
        }
        y0 = Math.max(y0, bottom);
        y1 = Math.min(y1, roof - 1);
        if (y1 < y0) {
            return Plan.refuse("La zone sort du monde (trop haut ou trop bas).");
        }
        long cells = (long) width * length * (y1 - y0 + 1);
        if (cells > MAX_CELLS && !column) {
            return Plan.refuse("Trop de blocs : " + cells + " (" + MAX_CELLS + " au plus). Prends une zone plus "
                    + "petite.");
        }
        return new Plan(new SiteJob(shape, new BlockPos(minX, y0, minZ), new BlockPos(maxX, y1, maxZ),
                shape.builds() ? block : "", door, mark.dimension(), column), null);
    }

    /** La porte : au milieu du mur tourne vers son proprietaire. */
    private static BlockPos doorCell(int minX, int maxX, int minZ, int maxZ, int y, BlockPos owner) {
        double halfX = (maxX - minX + 1) / 2.0d;
        double halfZ = (maxZ - minZ + 1) / 2.0d;
        double dx = owner.getX() + 0.5d - (minX + halfX);
        double dz = owner.getZ() + 0.5d - (minZ + halfZ);
        if (Math.abs(dx) / halfX >= Math.abs(dz) / halfZ) {
            return new BlockPos(dx >= 0 ? maxX : minX, y, (minZ + maxZ) / 2);
        }
        return new BlockPos((minX + maxX) / 2, y, dz >= 0 ? maxZ : minZ);
    }

    // -- En mots ----------------------------------------------------------------------------------------

    /** « 12 x 8 sur 3 de profondeur », « 3 de haut »... */
    public String size() {
        String flat = width() + " x " + length();
        return switch (shape) {
            case DIG -> flat + (height() > 1 ? " sur " + height() + " de profondeur" : ", une couche");
            case FLOOR -> flat;
            case WALLS -> flat + ", " + height() + " de haut";
            case FILL -> column ? flat + ", jusqu'au fond" : flat + ", " + height() + " de haut";
            case ROOM -> flat + ", " + (height() - 1) + " de haut";
        };
    }
}

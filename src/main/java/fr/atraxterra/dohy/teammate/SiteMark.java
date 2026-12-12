package fr.atraxterra.dohy.teammate;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.Optional;

/**
 * Ce que porte l'outil de chantier : les deux coins cliques (et leur dimension), la hauteur choisie
 * dans son menu (0 : celle des coins), le bloc choisi pour batir, et la copie du chantier en cours de
 * son coequipier (pour l'hologramme ; c'est lui qui le garde en tete).
 */
public record SiteMark(Optional<BlockPos> first, Optional<BlockPos> second, String dimension, int height,
                       String block, Optional<SiteJob> job) {

    public static final SiteMark EMPTY = new SiteMark(Optional.empty(), Optional.empty(), "", 0, "",
            Optional.empty());

    public static final Codec<SiteMark> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            BlockPos.CODEC.optionalFieldOf("first").forGetter(SiteMark::first),
            BlockPos.CODEC.optionalFieldOf("second").forGetter(SiteMark::second),
            Codec.STRING.optionalFieldOf("dimension", "").forGetter(SiteMark::dimension),
            Codec.INT.optionalFieldOf("height", 0).forGetter(SiteMark::height),
            Codec.STRING.optionalFieldOf("block", "").forGetter(SiteMark::block),
            SiteJob.CODEC.optionalFieldOf("job").forGetter(SiteMark::job)
    ).apply(instance, SiteMark::new));

    public static final StreamCodec<ByteBuf, SiteMark> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.optional(BlockPos.STREAM_CODEC), SiteMark::first,
            ByteBufCodecs.optional(BlockPos.STREAM_CODEC), SiteMark::second,
            ByteBufCodecs.STRING_UTF8, SiteMark::dimension,
            ByteBufCodecs.VAR_INT, SiteMark::height,
            ByteBufCodecs.STRING_UTF8, SiteMark::block,
            ByteBufCodecs.optional(SiteJob.STREAM_CODEC), SiteMark::job,
            SiteMark::new);

    /** Les deux coins sont poses. */
    public boolean complete() {
        return first.isPresent() && second.isPresent();
    }

    /** Un premier coin (on recommence : le second s'efface). */
    public SiteMark withFirst(BlockPos pos, String where) {
        return new SiteMark(Optional.of(pos.immutable()), Optional.empty(), where, height, block, job);
    }

    public SiteMark withSecond(BlockPos pos) {
        return new SiteMark(first, Optional.of(pos.immutable()), dimension, height, block, job);
    }

    public SiteMark withHeight(int value) {
        return new SiteMark(first, second, dimension, Math.max(0, Math.min(SiteJob.MAX_DEPTH, value)), block, job);
    }

    public SiteMark withBlock(String value) {
        return new SiteMark(first, second, dimension, height, value, job);
    }

    public SiteMark withJob(Optional<SiteJob> value) {
        return new SiteMark(first, second, dimension, height, block, value);
    }

    /** Les coins effaces (la hauteur, le bloc et le chantier en cours restent). */
    public SiteMark cleared() {
        return new SiteMark(Optional.empty(), Optional.empty(), "", height, block, job);
    }

    /** « 12 x 8 » (« x 3 » si les coins ne sont pas a la meme hauteur) ; « - » sans zone. */
    public String size() {
        if (!complete()) {
            return first.isPresent() ? "1 coin" : "-";
        }
        BlockPos a = first.get();
        BlockPos b = second.get();
        int width = Math.abs(a.getX() - b.getX()) + 1;
        int length = Math.abs(a.getZ() - b.getZ()) + 1;
        int high = Math.abs(a.getY() - b.getY()) + 1;
        return width + " x " + length + (high > 1 ? " x " + high : "");
    }
}

package fr.atraxterra.dohy.mine;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** La plateforme d'arrivee des Landes pour une tranche, gardee sur la dimension. */
public record LandesArrival(long period, long pos) {

    public static final LandesArrival NONE = new LandesArrival(Long.MIN_VALUE, 0L);

    public static final MapCodec<LandesArrival> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.LONG.optionalFieldOf("period", Long.MIN_VALUE).forGetter(LandesArrival::period),
            Codec.LONG.optionalFieldOf("pos", 0L).forGetter(LandesArrival::pos)
    ).apply(instance, LandesArrival::new));
}

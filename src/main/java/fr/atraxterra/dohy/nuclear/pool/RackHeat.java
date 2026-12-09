package fr.atraxterra.dohy.nuclear.pool;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Ce qu'un ratelier de piscine garde de la chaleur de sa piscine ({@link PoolHeat}), avec son entite
 * de bloc : la temperature de l'eau (degres), l'energie deja passee a faire bouillir la couche du haut
 * (TU, l'unite de chaleur de NTM) et, a sec, depuis combien de secondes son combustible chauffe sans
 * eau.
 */
public record RackHeat(double temperature, double boil, int dry) {

    /** Un ratelier froid, a la temperature ambiante. */
    public static final RackHeat AMBIENT = new RackHeat(PoolHeat.AMBIENT, 0.0d, 0);

    public static final MapCodec<RackHeat> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.DOUBLE.optionalFieldOf("temperature", PoolHeat.AMBIENT).forGetter(RackHeat::temperature),
            Codec.DOUBLE.optionalFieldOf("boil", 0.0d).forGetter(RackHeat::boil),
            Codec.INT.optionalFieldOf("dry", 0).forGetter(RackHeat::dry)
    ).apply(instance, RackHeat::new));

    /** Rien a garder : l'eau a la temperature ambiante, rien ne bout, rien ne chauffe a sec. */
    public boolean idle() {
        return Math.abs(temperature - PoolHeat.AMBIENT) < 0.05d && boil <= 0.0d && dry <= 0;
    }

    public RackHeat withTemperature(double value, double boiled) {
        return new RackHeat(value, boiled, dry);
    }

    public RackHeat withDry(int seconds) {
        return new RackHeat(temperature, boil, seconds);
    }
}

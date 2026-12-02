package fr.atraxterra.dohy.fallendor;

import fr.atraxterra.dohy.palamod.dungeon.Dungeon;
import fr.atraxterra.dohy.palamod.dungeon.MobKind;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;

/**
 * Une creature des Grottes de Fallendor : un monstre de Paladium, celui d'un donjon pour un type
 * (« Guerrier de Nimbria »). Il porte le modele de Paladium, ses animations et ses sons
 * ({@link fr.atraxterra.dohy.palamod.dungeon.RpgSkins}), dans ses couleurs d'origine ; dessous, le
 * monstre vanilla que le donjon donne a ce type ({@link Dungeon#mob}) : son IA, ses attaques, son
 * butin.
 */
public record Creature(Dungeon dungeon, MobKind kind) {

    /** Le monstre vanilla sous le modele. */
    public EntityType<? extends Mob> type() {
        return dungeon.mob(kind);
    }

    /** Son nom, celui des donjons : « Guerrier de Nimbria ». */
    public String name() {
        return dungeon.mobName(kind);
    }
}

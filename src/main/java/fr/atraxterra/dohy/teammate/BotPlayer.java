package fr.atraxterra.dohy.teammate;

import com.mojang.authlib.GameProfile;
import fr.atraxterra.dohy.DoHy;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;

import java.util.UUID;

/**
 * Le coequipier : un vrai joueur cote serveur (la liste TAB, le chat, les chunks qu'il charge,
 * les monstres qui apparaissent autour de lui), sans client au bout. Personne ne lui envoie de
 * mouvements : c'est son cerveau ({@link BotBrain}) qui pousse ses touches avant chaque tick, et
 * le serveur simule sa marche comme celle d'un joueur.
 *
 * <p>Il ne meurt pas : a zero point de vie, il est mis KO, se releve ailleurs et garde tout ce
 * qu'il porte. Il ne prend pas les portails (il rejoint son proprietaire d'une autre facon).
 */
public final class BotPlayer extends ServerPlayer {

    private final UUID owner;
    private final BotBrain brain;
    /** Une erreur du cerveau ne doit jamais faire tomber le serveur : on la journalise une fois. */
    private boolean failed;

    public BotPlayer(MinecraftServer server, ServerLevel level, GameProfile profile, ClientInformation information,
                     UUID owner) {
        super(server, level, profile, information);
        this.owner = owner;
        this.brain = new BotBrain(this);
    }

    public UUID owner() {
        return owner;
    }

    BotBrain brain() {
        return brain;
    }

    /**
     * Un tick de joueur complet : celui du monde ({@code tick}), puis celui que la connexion d'un
     * vrai joueur declenche ({@code doTick}) et qui fait bouger, manger, ramasser.
     */
    @Override
    public void tick() {
        if (isChangingDimension()) {
            hasChangedDimension();
        }
        think(true);
        super.tick();
        doTick();
        think(false);
        if (tickCount % 5 == 0) {
            connection.resetPosition();
            level().getChunkSource().move(this);
        }
    }

    private void think(boolean before) {
        try {
            if (before) {
                brain.beforeTick();
            } else {
                brain.afterTick();
            }
        } catch (RuntimeException error) {
            if (!failed) {
                failed = true;
                DoHy.LOGGER.error("Coequipier {} : erreur de comportement", getGameProfile().name(), error);
            }
        }
    }

    /** A zero point de vie : KO, pas la mort. Ni objets au sol, ni ecran de mort. */
    @Override
    public void die(DamageSource source) {
        brain.knockOut(source);
    }

    @Override
    public boolean canUsePortal(boolean allowPassengers) {
        return false;
    }

    /** Son proprietaire ne le blesse pas, meme d'un coup d'epee qui balaie. */
    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        Entity attacker = source.getEntity();
        if (attacker != null && attacker.getUUID().equals(owner)) {
            return false;
        }
        return super.hurtServer(level, source, amount);
    }
}

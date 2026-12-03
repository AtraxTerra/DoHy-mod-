package fr.atraxterra.dohy.teammate;

import com.mojang.authlib.GameProfile;
import fr.atraxterra.dohy.DoHy;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.ContainerOpenersCounter;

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
    /**
     * Le coffre devant lequel il se sert : son couvercle reste leve tant qu'il y est (le jeu
     * demande regulierement a chacun s'il a encore le coffre ouvert), et retombe quand il s'en va.
     */
    private BlockPos using;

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

    /** Il se sert dans ce coffre (null : il a fini). */
    void use(BlockPos pos) {
        using = pos == null ? null : pos.immutable();
    }

    /** Un joueur a un coffre ouvert tant qu'il le regarde dans son ecran ; lui, tant qu'il s'y sert. */
    @Override
    public boolean hasContainerOpen(ContainerOpenersCounter counter, BlockPos pos) {
        return pos.equals(using) || super.hasContainerOpen(counter, pos);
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
        double x = getX();
        double y = getY();
        double z = getZ();
        doTick();
        fall(getX() - x, getY() - y, getZ() - z);
        think(false);
        if (tickCount % 5 == 0) {
            connection.resetPosition();
            level().getChunkSource().move(this);
        }
    }

    /**
     * Sa chute. Le serveur ne simule pas celle d'un joueur : il la compte d'apres les mouvements que
     * son client lui envoie. Lui n'a pas de client : on la compte de ses mouvements du tick, de la
     * meme facon. Sans elle, pas de coup critique (il faut tomber) ni de degats de chute.
     */
    private void fall(double dx, double dy, double dz) {
        if (Math.abs(dy) > 8.0d || dx * dx + dz * dz > 64.0d) {
            // un saut d'un coup (une teleportation) n'est pas une chute
            resetFallDistance();
            return;
        }
        doCheckFallDamage(dx, dy, dz, onGround());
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

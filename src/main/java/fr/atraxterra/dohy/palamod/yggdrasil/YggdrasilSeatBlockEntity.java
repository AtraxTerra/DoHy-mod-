package fr.atraxterra.dohy.palamod.yggdrasil;

import fr.atraxterra.dohy.palamod.machine.ServerTicking;
import fr.atraxterra.dohy.ui.view.UiNet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.UUID;
import java.util.function.Consumer;

/**
 * L'atelier et le joueur qui s'en sert : son nom (pour le refus des autres), et depuis quand (le
 * modele joue l'ouverture, puis tourne). Le joueur le lache en fermant l'arbre, en s'eloignant ou en
 * se deconnectant. Rien ne se sauvegarde : un monde recharge trouve l'atelier libre.
 */
public class YggdrasilSeatBlockEntity extends BlockEntity implements ServerTicking {

    /** L'ouverture du modele ({@code open}, 2,4 s), puis sa boucle de travail ({@code active}). */
    public static final float OPEN_SECONDS = 2.4f;

    /**
     * Cote client, a chaque tick : le son de l'atelier en marche. Pose par le client a son demarrage ;
     * sur un serveur dedie, il ne fait rien.
     */
    public static Consumer<YggdrasilSeatBlockEntity> clientTick = seat -> {
    };

    private UUID user;
    private String userName = "";
    private long since;
    /** La derniere maitrise debloquee ici : un eclat de lumiere sur le modele. */
    private long pulse;
    /** Cote client : le son qui joue (un son du client, garde ici sans en nommer la classe). */
    public Object loopSound;

    public YggdrasilSeatBlockEntity(BlockPos pos, BlockState state) {
        super(PalaYggdrasil.SEAT_TYPE.get(), pos, state);
    }

    public UUID user() {
        return user;
    }

    public String userName() {
        return userName;
    }

    public boolean inUse() {
        return user != null;
    }

    public long since() {
        return since;
    }

    public long pulseTick() {
        return pulse;
    }

    /** Occupe par un autre joueur, toujours la. */
    boolean busyFor(ServerPlayer player) {
        return user != null && !user.equals(player.getUUID());
    }

    /** Le joueur s'installe : l'ouverture du modele, son son. */
    void take(ServerPlayer player) {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        boolean fresh = !player.getUUID().equals(user);
        user = player.getUUID();
        userName = player.getGameProfile().name();
        if (fresh) {
            since = server.getGameTime();
            server.playSound(null, worldPosition, PalaYggdrasil.SEAT_OPEN.get(), SoundSource.BLOCKS, 0.8f, 1.0f);
        }
        sync(server);
    }

    /** Une maitrise vient d'etre debloquee ici. */
    void pulse() {
        if (level instanceof ServerLevel server) {
            pulse = server.getGameTime();
            sync(server);
        }
    }

    private void release(ServerLevel server) {
        ServerPlayer player = user == null ? null : server.getServer().getPlayerList().getPlayer(user);
        user = null;
        userName = "";
        since = 0L;
        sync(server);
        if (player != null) {
            Mastery.released(player, worldPosition);
        }
    }

    /** Une fois par seconde : le joueur est-il toujours la, l'arbre ouvert, assez pres ? */
    @Override
    public void serverTick() {
        if (user == null || !(level instanceof ServerLevel server) || server.getGameTime() % 20L != 3L) {
            return;
        }
        ServerPlayer player = server.getServer().getPlayerList().getPlayer(user);
        if (player == null || player.level() != server || !UiNet.isOpen(player, MasteryView.ID)
                || player.distanceToSqr(worldPosition.getX() + 0.5d, worldPosition.getY() + 0.5d,
                worldPosition.getZ() + 0.5d) > Mastery.SEAT_REACH * Mastery.SEAT_REACH) {
            release(server);
        }
    }

    private void sync(ServerLevel server) {
        setChanged();
        BlockState state = getBlockState();
        server.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
    }

    // -- Envoi au client ---------------------------------------------------------------------------

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putString("user", user == null ? "" : user.toString());
        tag.putString("user_name", userName);
        tag.putLong("since", since);
        tag.putLong("pulse", pulse);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** Le client lit l'etat envoye ; le monde, lui, ne garde rien (voir la classe). */
    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        String raw = input.getStringOr("user", "");
        try {
            user = raw.isEmpty() ? null : UUID.fromString(raw);
        } catch (IllegalArgumentException ignored) {
            user = null;
        }
        userName = input.getStringOr("user_name", "");
        since = input.getLongOr("since", 0L);
        pulse = input.getLongOr("pulse", 0L);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
    }
}

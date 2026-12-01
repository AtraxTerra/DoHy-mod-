package fr.atraxterra.dohy.palamod.loyalty;

import fr.atraxterra.dohy.economy.Economy;
import fr.atraxterra.dohy.palamod.machine.ServerTicking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.UUID;
import java.util.function.Consumer;

/**
 * Le Gashapon qui tourne ({@code TileEntityBlockGashapon}) : trois secondes d'animation, celle de la
 * rarete du gain ({@code open_green}, {@code open_blue}, {@code open_purple}, {@code open_gold}),
 * puis le gain annonce. Au repos, il joue son animation d'attente et sa musique ({@code idle}).
 *
 * <p>Le gain est donne des le debut (rien n'est perdu si le joueur part avant la fin) ; l'annonce,
 * elle, attend la fin de l'animation. Un gain legendaire est annonce a tous les joueurs, comme
 * PalaLoyalty le faisait d'un serveur a l'autre.
 */
public class GashaponBlockEntity extends BlockEntity implements ServerTicking {

    /** La duree d'un tour ({@code ANIMATION_DURATION}, 3 000 ms). */
    public static final int DURATION = 60;

    /**
     * Cote client, a chaque tick : la musique d'attente. Posee par le client a son demarrage ; sur un
     * serveur dedie, elle ne fait rien (et aucune classe du client n'est chargee).
     */
    public static Consumer<GashaponBlockEntity> clientTick = gashapon -> {
    };

    private UUID player;
    private String playerName = "";
    /** La rarete du gain en cours ; {@code null} au repos. */
    private LoyaltyRarity rarity;
    /** Le gain, pour l'annonce (le temps d'un tour : il ne se sauvegarde pas). */
    private Component prize = Component.empty();
    private long startTick;
    /** Cote client : la musique d'attente qui joue (un son du client, garde ici sans en nommer la classe). */
    public Object idleSound;

    public GashaponBlockEntity(BlockPos pos, BlockState state) {
        super(PalaLoyalty.GASHAPON_TYPE.get(), pos, state);
    }

    public boolean spinning() {
        return rarity != null;
    }

    public LoyaltyRarity rarity() {
        return rarity;
    }

    public long startTick() {
        return startTick;
    }

    /** Une piece doree glissee : le gain est donne, l'animation de sa rarete commence. */
    void start(ServerPlayer owner, LoyaltyConfig.Prize won) {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        if (won.money() > 0) {
            Economy.credit(owner, won.money());
        }
        for (ItemStack stack : LoyaltyConfig.stacks(won.items())) {
            if (!owner.getInventory().add(stack) && !stack.isEmpty()) {
                owner.drop(stack, false);
            }
        }
        player = owner.getUUID();
        playerName = owner.getGameProfile().name();
        rarity = won.rarity();
        prize = LoyaltyConfig.describe(won.money(), won.items());
        startTick = server.getGameTime();
        server.playSound(null, worldPosition, rarity.sound(), SoundSource.BLOCKS, 1.0f, 1.0f);
        sync(server);
    }

    @Override
    public void serverTick() {
        if (rarity == null || !(level instanceof ServerLevel server)) {
            return;
        }
        if (server.getGameTime() - startTick < DURATION) {
            return;
        }
        announce(server);
        player = null;
        playerName = "";
        rarity = null;
        prize = Component.empty();
        sync(server);
    }

    private void announce(ServerLevel server) {
        double x = worldPosition.getX() + 0.5d;
        double y = worldPosition.getY() + 1.6d;
        double z = worldPosition.getZ() + 0.5d;
        server.sendParticles(rarity == LoyaltyRarity.LEGENDARY ? ParticleTypes.TOTEM_OF_UNDYING
                : ParticleTypes.HAPPY_VILLAGER, x, y, z, rarity == LoyaltyRarity.LEGENDARY ? 40 : 14, 0.35d, 0.4d,
                0.35d, 0.15d);
        ServerPlayer owner = player == null ? null : server.getServer().getPlayerList().getPlayer(player);
        if (owner != null) {
            owner.sendSystemMessage(Component.literal("[Gashapon] ").withStyle(ChatFormatting.GOLD)
                    .append(Component.literal(rarity.label() + " : ").append(prize).withStyle(rarity.format())));
        }
        if (rarity != LoyaltyRarity.LEGENDARY) {
            return;
        }
        if (owner != null) {
            owner.connection.send(new ClientboundSetTitlesAnimationPacket(10, 50, 15));
            owner.connection.send(new ClientboundSetTitleTextPacket(Component.literal("JACKPOT !")
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)));
            owner.connection.send(new ClientboundSetSubtitleTextPacket(prize.copy().withStyle(ChatFormatting.YELLOW)));
        }
        // « Le joueur X a gagne un objet legendaire dans un Gashapon » (RBPacketGashaponReward).
        Component broadcast = Component.literal("[Gashapon] ").withStyle(ChatFormatting.GOLD)
                .append(Component.literal("Le joueur ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(playerName).withStyle(ChatFormatting.WHITE))
                .append(Component.literal(" a gagne un objet legendaire dans un ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal("Gashapon").withStyle(ChatFormatting.WHITE))
                .append(Component.literal(".").withStyle(ChatFormatting.GRAY));
        for (ServerPlayer other : server.getServer().getPlayerList().getPlayers()) {
            if (other != owner) {
                other.sendSystemMessage(broadcast);
            }
        }
    }

    private void sync(ServerLevel server) {
        setChanged();
        BlockState state = getBlockState();
        server.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
    }

    // -- Sauvegarde et envoi -------------------------------------------------------------------

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        String raw = input.getStringOr("player", "");
        try {
            player = raw.isEmpty() ? null : UUID.fromString(raw);
        } catch (IllegalArgumentException ignored) {
            player = null;
        }
        playerName = input.getStringOr("player_name", "");
        rarity = LoyaltyRarity.byOrdinal(input.getIntOr("rarity", -1));
        startTick = input.getLongOr("start", 0L);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putString("player", player == null ? "" : player.toString());
        output.putString("player_name", playerName);
        output.putInt("rarity", rarity == null ? -1 : rarity.ordinal());
        output.putLong("start", startTick);
    }
}

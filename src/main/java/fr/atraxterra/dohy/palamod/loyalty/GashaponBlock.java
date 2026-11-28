package fr.atraxterra.dohy.palamod.loyalty;

import com.mojang.serialization.MapCodec;
import fr.atraxterra.dohy.palamod.botanist.TallMachineBlock;
import fr.atraxterra.dohy.palamod.machine.ServerTicking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Le Gashapon ({@code BlockGashapon}) : une piece doree en main, un clic droit, et il tourne. Pose
 * sur deux blocs de haut, comme les machines du botaniste ; tout est dans la moitie basse.
 *
 * <p>Les refus sont ceux du jar, dans la barre d'action : « Il te faut une piece doree pour utiliser
 * ce gashapon », « Ce gashapon est deja utilise », « Aucun gain disponible pour ce gashapon ».
 */
public class GashaponBlock extends TallMachineBlock {

    public static final MapCodec<GashaponBlock> CODEC = simpleCodec(GashaponBlock::new);

    private static final VoxelShape LOWER = Block.box(1, 0, 1, 15, 16, 15);
    private static final VoxelShape UPPER = Block.box(1, 0, 1, 15, 14, 15);

    public GashaponBlock(Properties properties) {
        super(properties, LOWER, UPPER);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected BlockEntity machine(BlockPos pos, BlockState state) {
        return new GashaponBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                          Player player, InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(PalaLoyalty.GOLD_TOKEN.get())) {
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }
        if (player instanceof ServerPlayer server && level.getBlockEntity(base(pos, state))
                instanceof GashaponBlockEntity gashapon) {
            if (gashapon.spinning()) {
                refuse(server, "Ce gashapon est deja utilise");
            } else {
                LoyaltyConfig.Prize prize = LoyaltyConfig.pick(level.getRandom());
                if (prize == null) {
                    refuse(server, "Aucun gain disponible pour ce gashapon");
                } else {
                    if (!server.isCreative()) {
                        stack.shrink(1);
                    }
                    gashapon.start(server, prize);
                }
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (player instanceof ServerPlayer server && level.getBlockEntity(base(pos, state))
                instanceof GashaponBlockEntity gashapon) {
            refuse(server, gashapon.spinning() ? "Ce gashapon est deja utilise"
                    : "Il te faut une piece doree pour utiliser ce gashapon");
        }
        return InteractionResult.SUCCESS;
    }

    private static void refuse(ServerPlayer player, String message) {
        player.connection.send(new ClientboundSetActionBarTextPacket(Component.literal(message)
                .withStyle(ChatFormatting.RED)));
    }

    /** Le serveur fait tourner le Gashapon ; le client joue sa musique d'attente. */
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        if (state.getValue(HALF) != DoubleBlockHalf.LOWER) {
            return null;
        }
        if (level.isClientSide()) {
            return (tickLevel, pos, tickState, entity) -> {
                if (entity instanceof GashaponBlockEntity gashapon) {
                    GashaponBlockEntity.clientTick.accept(gashapon);
                }
            };
        }
        return (tickLevel, pos, tickState, entity) -> {
            if (entity instanceof ServerTicking machine) {
                machine.serverTick();
            }
        };
    }
}

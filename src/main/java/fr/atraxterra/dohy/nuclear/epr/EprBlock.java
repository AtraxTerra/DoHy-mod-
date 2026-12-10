package fr.atraxterra.dohy.nuclear.epr;

import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Le reacteur EPR : le bloc qu'on pose, la porte du sas au pied de la face avant. Il se
 * deploie en 5 x 5 x 15 ({@link Epr}) : la cuve du reacteur, ronde et lisse, sur son puits de
 * beton (la porte entre les deux hublots du recuperateur de corium), ses quatre colonnes, ses
 * huit tubulures (l'eau par les bleues, la vapeur par les rouges), ses brides et leurs goujons,
 * son couvercle et la foret des mecanismes de grappes, un par grappe du coeur.
 *
 * <p>Ce bloc est la commande : il porte le coeur ({@link EprBlockEntity}) et les parties lui
 * renvoient les clics. Le casser, ou casser n'importe quelle partie, rend le reacteur entier
 * en objet, et ce qu'il contient avec ; le coeur fondu, il ne rend rien et laisse son corium
 * ({@link EprAccident}). Les voyants de la porte ({@link #ETAT}) disent s'il est a l'arret, en
 * marche ou en alarme ; les hublots du radier luisent quand le corium est dans le recuperateur
 * ({@link #CORIUM}).
 *
 * <p>A la main : un clic ouvre la salle de commande ({@link EprMenu}) ; accroupi, l'etat du
 * reacteur s'ecrit dans le chat ; un assemblage ou du bore en main, il le prend.
 */
public class EprBlock extends BaseEntityBlock {

    public static final MapCodec<EprBlock> CODEC = simpleCodec(EprBlock::new);
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final EnumProperty<Etat> ETAT = EnumProperty.create("etat", Etat.class);
    /** Le corium est dans le recuperateur : il luit derriere les hublots du radier. */
    public static final BooleanProperty CORIUM = BooleanProperty.create("corium");

    /** Les voyants de la porte. */
    public enum Etat implements StringRepresentable {
        ARRET,
        MARCHE,
        ALARME;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public EprBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(ETAT, Etat.ARRET)
                .setValue(CORIUM, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, ETAT, CORIUM);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Epr.shape(state.getValue(FACING), Epr.CONTROLLER_X, Epr.CONTROLLER_Y, Epr.CONTROLLER_Z);
    }

    /** Tourne vers le joueur ; refuse la pose (et dit pourquoi) si la place manque. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = context.getHorizontalDirection().getOpposite();
        if (!Epr.fits(context.getLevel(), context.getClickedPos(), facing)) {
            if (!context.getLevel().isClientSide() && context.getPlayer() instanceof ServerPlayer player) {
                player.sendSystemMessage(Epr.noRoom(), true);
            }
            return null;
        }
        return defaultBlockState().setValue(FACING, facing);
    }

    /** Pose : les parties le rejoignent. Si une case s'est remplie entre-temps, la pose est annulee. */
    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (level.isClientSide() || oldState.is(state.getBlock())) {
            return;
        }
        Direction facing = state.getValue(FACING);
        if (Epr.fits(level, pos, facing)) {
            Epr.placeParts(level, pos, facing);
        } else {
            level.destroyBlock(pos, true);
        }
    }

    /**
     * La commande est partie : ses parties aussi, sans rien faire tomber. Si le coeur etait abime,
     * son corium et son radon restent la.
     */
    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos,
                                               boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        Epr.removeParts(level, pos, state.getValue(FACING));
        EprAccident.afterRemoval(level, pos);
    }

    /** Le reacteur casse rend son objet (table de butin), sauf le coeur fondu : il est perdu. */
    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof EprBlockEntity reactor
                && reactor.core().melt() != EprCore.Melt.NONE) {
            return List.of();
        }
        return super.getDrops(state, params);
    }

    /** Un assemblage neuf ou du bore en main : le reacteur le prend. */
    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                          Player player, InteractionHand hand, BlockHitResult hit) {
        boolean wanted = EprBlockEntity.fuelOf(stack) != null || EprBlockEntity.boronValue(stack) > 0.0d;
        if (!wanted) {
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof EprBlockEntity reactor
                && player instanceof ServerPlayer server) {
            int moved = reactor.insert(player, stack);
            server.sendSystemMessage(Component.literal(moved > 0 ? "Le reacteur prend " + moved + " objet(s)."
                    : "La case est pleine.").withStyle(moved > 0 ? ChatFormatting.GRAY : ChatFormatting.RED), true);
        }
        return InteractionResult.SUCCESS;
    }

    /** Main vide : la salle de commande ; accroupi, l'etat du reacteur dans le chat. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof EprBlockEntity reactor
                && player instanceof ServerPlayer server) {
            if (player.isShiftKeyDown()) {
                EprReports.status(reactor).forEach(server::sendSystemMessage);
            } else {
                server.openMenu(new SimpleMenuProvider((id, inventory, who) -> new EprMenu(id, inventory, reactor),
                        Component.translatable("block.dohy.epr")));
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new EprBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        if (level.isClientSide()) {
            return null;
        }
        return (tickLevel, pos, tickState, entity) -> {
            if (entity instanceof EprBlockEntity reactor) {
                reactor.serverTick();
            }
        };
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }
}

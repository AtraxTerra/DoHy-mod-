package fr.atraxterra.dohy.nuclear.epr;

import com.mojang.serialization.MapCodec;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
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
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Le pupitre de conduite de l'EPR : le bloc qu'on pose, le module du milieu, celui de l'arret
 * d'urgence. Il se deploie en 5 x 3 x 2 ({@link EprConsole}) : un pupitre incline devant un mur
 * d'ecrans, a la maniere du pupitre du RBMK de NTM.
 *
 * <p>Pose, il se lie au reacteur EPR le plus proche (48 blocs) ; il se relie depuis son ecran, ou
 * avec l'outil de liaison du RBMK de NTM ({@link EprLink}). Un clic, main vide, sur n'importe quelle
 * partie ouvre le pupitre ({@link EprConsoleMenu}) : la carte du coeur, les grappes une par une, les
 * groupes de couleur, l'arret d'urgence. Accroupi, il dit a quel reacteur il est lie.
 */
public class EprConsoleBlock extends BaseEntityBlock {

    public static final MapCodec<EprConsoleBlock> CODEC = simpleCodec(EprConsoleBlock::new);
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;

    /** Les ecrans du mur : eteints sans reacteur, puis comme la porte du reacteur. */
    public enum Etat implements StringRepresentable {
        ETEINT,
        ARRET,
        MARCHE,
        ALARME;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public EprConsoleBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return EprConsole.shape(state.getValue(FACING), EprConsole.CONTROLLER_X, EprConsole.CONTROLLER_Y,
                EprConsole.CONTROLLER_Z);
    }

    /** Tourne vers le joueur ; refuse la pose (et dit pourquoi) si la place manque. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = context.getHorizontalDirection().getOpposite();
        if (!EprConsole.fits(context.getLevel(), context.getClickedPos(), facing)) {
            if (!context.getLevel().isClientSide() && context.getPlayer() instanceof ServerPlayer player) {
                player.sendSystemMessage(EprConsole.noRoom(), true);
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
        if (EprConsole.fits(level, pos, facing)) {
            EprConsole.placeParts(level, pos, facing, Etat.ETEINT);
        } else {
            level.destroyBlock(pos, true);
        }
    }

    /** La commande est partie : ses parties aussi, sans rien faire tomber. */
    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos,
                                               boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        EprConsole.removeParts(level, pos, state.getValue(FACING));
    }

    /** Main vide : le pupitre ; accroupi, le reacteur auquel il est lie. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof EprConsoleBlockEntity console
                && player instanceof ServerPlayer server) {
            if (console.reactor() == null) {
                console.linkNearest();
            }
            if (player.isShiftKeyDown()) {
                server.sendSystemMessage(console.status());
            } else if (console.reactor() == null) {
                server.sendSystemMessage(Component.literal("Le pupitre n'a pas de reacteur : aucun EPR a moins de "
                        + EprConsoleBlockEntity.RANGE + " blocs.").withStyle(ChatFormatting.RED), true);
            } else {
                server.openMenu(new SimpleMenuProvider((id, inventory, who) ->
                        new EprConsoleMenu(id, inventory, console), Component.translatable("block.dohy.epr_console")));
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new EprConsoleBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        if (level.isClientSide()) {
            return null;
        }
        return (tickLevel, pos, tickState, entity) -> {
            if (entity instanceof EprConsoleBlockEntity console) {
                console.serverTick();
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

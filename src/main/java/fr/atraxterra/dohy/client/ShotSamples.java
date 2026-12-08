package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.guide.ariane.Ariane;
import fr.atraxterra.dohy.nuclear.epr.DoHyEpr;
import fr.atraxterra.dohy.nuclear.epr.Epr;
import fr.atraxterra.dohy.nuclear.epr.EprBlock;
import fr.atraxterra.dohy.nuclear.epr.EprPartBlock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.slf4j.Logger;

/** Temporaire : le reacteur EPR, structure et modele (2026-12-09). */
public final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();

    private static final int X0 = 6200;
    private static final int Z0 = 6200;
    private static final int G = -60;
    private static final BlockPos MAIN = new BlockPos(X0, G, Z0);
    private static final BlockPos BREAK = new BlockPos(X0 + 70, G, Z0);
    private static final BlockPos BLOCKED = new BlockPos(X0 + 90, G, Z0);
    private static final Direction[] FACINGS = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    private static final List<String> VERDICTS = new ArrayList<>();

    private ShotSamples() {
    }

    private static ShotHarness.Shot server(String name, int extra, Consumer<ServerPlayer> action) {
        return new ShotHarness.Shot(name, () -> {
            ShotHarness.extraWait = extra;
            IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
            server.execute(() -> {
                try {
                    action.accept(server.getPlayerList().getPlayers().get(0));
                } catch (Throwable t) {
                    LOG.error("dohy-shots: ECHEC serveur " + name, t);
                    VERDICTS.add(name + " EXCEPTION");
                }
            });
            return null;
        });
    }

    private static void command(ServerPlayer player, String command) {
        MinecraftServer server = player.level().getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    private static void verdict(String name, boolean ok, String detail) {
        LOG.info("dohy-shots: EPR {} {} -> {}", name, detail, ok ? "OK" : "ECHEC");
        VERDICTS.add(name + " " + (ok ? "OK" : "ECHEC"));
    }

    private static void look(ServerPlayer player, double ex, double ey, double ez, double tx, double ty, double tz) {
        double dx = tx - ex;
        double dy = ty - ey;
        double dz = tz - ez;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        command(player, String.format(Locale.ROOT, "tp %s %.3f %.3f %.3f %.2f %.2f", player.getName().getString(),
                ex, ey - 1.62d, ez, yaw, pitch));
    }

    private static void clear(ServerLevel level, int x0, int x1, int z0, int z1) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                for (int y = G; y < G + 20; y++) {
                    level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
                level.setBlock(new BlockPos(x, G - 1, z), Blocks.SMOOTH_STONE.defaultBlockState(),
                        Block.UPDATE_CLIENTS);
            }
        }
    }

    private static BlockState epr(Direction facing) {
        return DoHyEpr.EPR.get().defaultBlockState().setValue(EprBlock.FACING, facing);
    }

    /** Les cases du reacteur : combien sont des parties bien rangees (x, y, z, facing). */
    private static int parts(ServerLevel level, BlockPos controller, Direction facing) {
        int found = 0;
        for (int x = 0; x < Epr.WIDTH; x++) {
            for (int y = 0; y < Epr.HEIGHT; y++) {
                for (int z = 0; z < Epr.DEPTH; z++) {
                    if (Epr.isController(x, y, z)) {
                        continue;
                    }
                    BlockState state = level.getBlockState(Epr.toWorld(controller, facing, x, y, z));
                    if (state.is(DoHyEpr.PART.get()) && state.getValue(EprPartBlock.FACING) == facing
                            && state.getValue(EprPartBlock.X) == x && state.getValue(EprPartBlock.Y) == y
                            && state.getValue(EprPartBlock.Z) == z) {
                        found++;
                    }
                }
            }
        }
        return found;
    }

    private static int air(ServerLevel level, BlockPos controller, Direction facing) {
        int found = 0;
        for (int x = 0; x < Epr.WIDTH; x++) {
            for (int y = 0; y < Epr.HEIGHT; y++) {
                for (int z = 0; z < Epr.DEPTH; z++) {
                    if (level.getBlockState(Epr.toWorld(controller, facing, x, y, z)).isAir()) {
                        found++;
                    }
                }
            }
        }
        return found;
    }

    static void register() {
        ShotHarness.SHOTS.add(server("c_depart", 40, player -> {
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.setScreen(null));
            Ariane.skip(player);
            command(player, "time set noon");
            command(player, "weather clear");
            command(player, "difficulty peaceful");
            command(player, "gamerule advance_time false");
            command(player, "gamerule spawn_mobs false");
            player.getInventory().clearContent();
            player.setGameMode(GameType.SPECTATOR);
            look(player, X0 + 0.5d, G + 8.0d, Z0 + 18.5d, X0 + 0.5d, G + 7.0d, Z0 - 2.0d);
        }));
        ShotHarness.SHOTS.add(server("c_construire", 120, player -> {
            ServerLevel level = (ServerLevel) player.level();
            clear(level, X0 - 12, X0 + 100, Z0 - 12, Z0 + 12);
            // le reacteur principal, la porte vers le sud (vers la camera)
            level.setBlock(MAIN, epr(Direction.SOUTH), Block.UPDATE_ALL);
            int main = parts(level, MAIN, Direction.SOUTH);
            verdict("pose", main == Epr.WIDTH * Epr.HEIGHT * Epr.DEPTH - 1
                    && level.getBlockState(MAIN).is(DoHyEpr.EPR.get()), main + " parties");
            // les quatre orientations, cote a cote
            boolean turned = true;
            for (int i = 0; i < 4; i++) {
                BlockPos at = new BlockPos(X0 + 20 + 8 * i, G, Z0);
                level.setBlock(at, epr(FACINGS[i]), Block.UPDATE_ALL);
                int n = parts(level, at, FACINGS[i]);
                BlockPos corner = Epr.toWorld(at, FACINGS[i], 0, 14, 4);
                BlockState top = level.getBlockState(corner);
                boolean ok = n == 374 && top.is(DoHyEpr.PART.get()) && top.getValue(EprPartBlock.X) == 0
                        && top.getValue(EprPartBlock.Z) == 4;
                LOG.info("dohy-shots: EPR orientation {} : {} parties, coin {} -> {}", FACINGS[i], n, corner, ok);
                turned &= ok;
            }
            verdict("orientations", turned, "4 x 374 parties");
            // la place manque : un bloc dans le volume, la pose est refusee
            level.setBlock(BLOCKED.offset(1, 9, -3), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            boolean fits = Epr.fits(level, BLOCKED, Direction.SOUTH);
            player.setGameMode(GameType.CREATIVE);
            ItemStack stack = new ItemStack(DoHyEpr.EPR_ITEM.get());
            BlockPlaceContext context = new BlockPlaceContext(level, player, InteractionHand.MAIN_HAND, stack,
                    new BlockHitResult(Vec3.atCenterOf(BLOCKED.below()), Direction.UP, BLOCKED.below(), false));
            BlockState placed = DoHyEpr.EPR.get().getStateForPlacement(context);
            player.setGameMode(GameType.SPECTATOR);
            verdict("refus", !fits && placed == null, "fits=" + fits + " etat=" + placed);
            // le reacteur a casser
            level.setBlock(BREAK, epr(Direction.SOUTH), Block.UPDATE_ALL);
        }));
        ShotHarness.SHOTS.add(server("c_verifs", 20, player -> {
            ServerLevel level = (ServerLevel) player.level();
            // les formes : le pied plein, une case du haut vide, une case de la cuve
            VoxelShape door = level.getBlockState(MAIN).getCollisionShape(level, MAIN);
            BlockPos emptyCell = Epr.toWorld(MAIN, Direction.SOUTH, 2, 13, 1);
            VoxelShape empty = level.getBlockState(emptyCell).getCollisionShape(level, emptyCell);
            BlockPos vesselCell = Epr.toWorld(MAIN, Direction.SOUTH, 2, 6, 2);
            VoxelShape vessel = level.getBlockState(vesselCell).getCollisionShape(level, vesselCell);
            boolean shapes = !door.isEmpty() && door.bounds().getXsize() > 0.99d && empty.isEmpty()
                    && !vessel.isEmpty();
            verdict("formes", shapes, "porte=" + door.bounds() + " vide=" + empty.isEmpty()
                    + " cuve=" + (vessel.isEmpty() ? "vide" : vessel.bounds()));
            // un clic sur une partie va a la commande
            BlockPos far = Epr.toWorld(MAIN, Direction.SOUTH, 4, 9, 4);
            InteractionResult click = level.getBlockState(far).useWithoutItem(level, player,
                    new BlockHitResult(Vec3.atCenterOf(far), Direction.SOUTH, far, false));
            verdict("clic", click.consumesAction(), "partie (4, 9, 4) -> " + click);
            // casser une partie : tout part, le reacteur tombe en objet
            BlockPos part = Epr.toWorld(BREAK, Direction.SOUTH, 4, 7, 4);
            level.destroyBlock(part, true);
            int cleared = air(level, BREAK, Direction.SOUTH);
            List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class,
                    new AABB(BREAK).inflate(8, 16, 8), e -> e.getItem().is(DoHyEpr.EPR_ITEM.get()));
            verdict("casse", cleared == 375 && drops.size() == 1, cleared + " cases vides, " + drops.size()
                    + " objet(s)");
            // la recette (NTM NEXT est la)
            boolean recipe = level.getServer().getRecipeManager().recipeMap().byType(RecipeType.CRAFTING).stream()
                    .anyMatch(r -> r.id().identifier().equals(Identifier.parse("dohy:epr")));
            verdict("recette", recipe, "dohy:epr");
            BlockState sample = BuiltInRegistries.BLOCK.getValue(Identifier.parse("dohy:epr_part")).defaultBlockState();
            verdict("etats", DoHyEpr.PART.get().getStateDefinition().getPossibleStates().size() == 1500,
                    DoHyEpr.PART.get().getStateDefinition().getPossibleStates().size() + " etats, " + sample);
        }));
        ShotHarness.SHOTS.add(server("p_face", 40, player -> look(player, X0 + 0.5d, G + 8.0d, Z0 + 19.0d,
                X0 + 0.5d, G + 7.2d, Z0 - 2.0d)));
        ShotHarness.SHOTS.add(server("p_trois_quarts", 40, player -> look(player, X0 + 12.5d, G + 11.0d, Z0 + 14.5d,
                X0 + 0.5d, G + 6.5d, Z0 - 2.0d)));
        ShotHarness.SHOTS.add(server("p_arriere", 40, player -> look(player, X0 - 11.5d, G + 12.0d, Z0 - 17.5d,
                X0 + 0.5d, G + 6.5d, Z0 - 2.0d)));
        ShotHarness.SHOTS.add(server("p_dessus", 40, player -> look(player, X0 + 6.5d, G + 26.0d, Z0 + 6.5d,
                X0 + 0.5d, G + 12.0d, Z0 - 2.0d)));
        ShotHarness.SHOTS.add(server("p_pied", 40, player -> look(player, X0 + 0.5d, G + 2.2d, Z0 + 5.5d,
                X0 + 0.5d, G + 1.2d, Z0)));
        ShotHarness.SHOTS.add(server("p_coeur", 40, player -> look(player, X0 + 5.6d, G + 9.6d, Z0 + 4.6d,
                X0 + 0.5d, G + 7.5d, Z0 - 2.0d)));
        ShotHarness.SHOTS.add(server("p_boucles", 40, player -> look(player, X0 + 4.2d, G + 7.0d, Z0 + 3.2d,
                X0 + 0.5d, G + 5.8d, Z0 - 2.0d)));
        ShotHarness.SHOTS.add(server("p_rotations", 40, player -> look(player, X0 + 32.5d, G + 16.0d, Z0 + 30.0d,
                X0 + 32.5d, G + 6.0d, Z0)));
        ShotHarness.SHOTS.add(server("p_objet", 40, player -> {
            player.setGameMode(GameType.CREATIVE);
            int slot = player.getInventory().getSelectedSlot();
            player.getInventory().setItem(slot, new ItemStack(DoHyEpr.EPR_ITEM.get()));
            look(player, X0 + 0.5d, G + 8.0d, Z0 + 19.0d, X0 + 0.5d, G + 7.2d, Z0 - 2.0d);
        }));
        ShotHarness.SHOTS.add(server("p_nuit", 60, player -> {
            command(player, "time set midnight");
            player.setGameMode(GameType.SPECTATOR);
            look(player, X0 + 12.5d, G + 11.0d, Z0 + 14.5d, X0 + 0.5d, G + 6.5d, Z0 - 2.0d);
        }));
        ShotHarness.SHOTS.add(server("c_fin", 20, player -> {
            command(player, "time set noon");
            player.setGameMode(GameType.CREATIVE);
            LOG.info("dohy-shots: VERDICTS {}", String.join(" | ", VERDICTS));
        }));
    }
}

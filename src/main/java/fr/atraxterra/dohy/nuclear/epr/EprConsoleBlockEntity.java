package fr.atraxterra.dohy.nuclear.epr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Ce que le pupitre de conduite retient : le reacteur auquel il est lie, et ses six ecrans de
 * mesure (ce que chacun affiche, pour quels assemblages), a la maniere du pupitre du RBMK de NTM.
 *
 * <p>Il ne porte aucune physique : tout est au reacteur ({@link EprBlockEntity}), que le pupitre
 * commande tant qu'il est charge et a moins de {@link #RANGE} blocs. Une fois par seconde, il met
 * les ecrans de son mur a l'etat du reacteur : eteints sans reacteur, puis arret, marche ou alarme.
 */
public class EprConsoleBlockEntity extends BlockEntity {

    /** Jusqu'ou un pupitre commande un reacteur (blocs). */
    public static final int RANGE = 48;
    public static final int SCREENS = EprConsoleState.SCREENS;
    /** Ce qu'un ecran affiche, pour les assemblages qu'on lui a donnes ({@link EprConsoleState}). */
    public static final int KIND_OFF = EprConsoleState.KIND_OFF;
    public static final int KIND_POWER = EprConsoleState.KIND_POWER;
    public static final int KIND_BURNUP = EprConsoleState.KIND_BURNUP;
    public static final int KIND_XENON = EprConsoleState.KIND_XENON;
    public static final int KIND_FUEL = EprConsoleState.KIND_FUEL;
    public static final int KIND_RODS = EprConsoleState.KIND_RODS;
    public static final int KINDS = EprConsoleState.KINDS;
    /** Les ecrans du pupitre se lisent jusqu'a 32 blocs : au-dela, leur etat n'est plus envoye. */
    public static final int WATCH = 32;
    private static final int WORDS = (EprCore.CORE + 31) / 32;

    private BlockPos link;
    private final int[] kinds = {KIND_POWER, KIND_RODS, KIND_BURNUP, KIND_XENON, KIND_FUEL, KIND_OFF};
    private final boolean[][] cells = new boolean[SCREENS][EprCore.CORE];
    private long ticks;
    private boolean searched;
    /** Ce que les ecrans du mur montrent : envoye aux joueurs proches, garde par le client. */
    private byte[] sent = new byte[0];
    private EprConsoleState live = new EprConsoleState();
    private int liveVersion;
    private long liveTime = Long.MIN_VALUE;

    public EprConsoleBlockEntity(BlockPos pos, BlockState state) {
        super(DoHyEpr.CONSOLE_TYPE.get(), pos, state);
        for (boolean[] row : cells) {
            Arrays.fill(row, true);
        }
    }

    /** La commande du reacteur lie, ou {@code null}. */
    public BlockPos link() {
        return link;
    }

    /** Le reacteur lie, s'il est charge et a portee ; sinon {@code null}. */
    public EprBlockEntity reactor() {
        if (link == null || level == null || !level.isLoaded(link) || !inRange(link)) {
            return null;
        }
        return level.getBlockEntity(link) instanceof EprBlockEntity reactor && !reactor.isRemoved() ? reactor : null;
    }

    private boolean inRange(BlockPos pos) {
        return pos.distSqr(worldPosition) <= (double) RANGE * RANGE;
    }

    /** Lie le pupitre au reacteur dont la commande est la : rend faux s'il n'y en a pas, ou trop loin. */
    public boolean link(BlockPos pos) {
        if (level == null || pos == null || !inRange(pos) || !level.isLoaded(pos)
                || !(level.getBlockEntity(pos) instanceof EprBlockEntity)) {
            return false;
        }
        link = pos.immutable();
        setChanged();
        refresh();
        return true;
    }

    /** Lie le pupitre au reacteur le plus proche. */
    public boolean linkNearest() {
        if (level == null) {
            return false;
        }
        List<BlockPos> near = EprBlockEntity.near(level, worldPosition, RANGE);
        return !near.isEmpty() && link(near.get(0));
    }

    /** Passe au reacteur suivant, du plus proche au plus lointain, et revient au premier. */
    public boolean linkNext() {
        if (level == null) {
            return false;
        }
        List<BlockPos> near = EprBlockEntity.near(level, worldPosition, RANGE);
        if (near.isEmpty()) {
            return false;
        }
        int at = link == null ? -1 : near.indexOf(link);
        return link(near.get((at + 1) % near.size()));
    }

    /** A quel reacteur le pupitre est lie, en clair. */
    public Component status() {
        EprBlockEntity reactor = reactor();
        if (reactor == null) {
            return Component.literal(link == null ? "Pupitre : aucun reacteur EPR a moins de " + RANGE + " blocs."
                    : "Pupitre : le reacteur lie (" + link.toShortString() + ") n'est plus la, ou trop loin.")
                    .withStyle(ChatFormatting.RED);
        }
        EprCore core = reactor.core();
        return Component.literal(String.format(java.util.Locale.FRANCE,
                "Pupitre : reacteur EPR en %s, a %.0f blocs ; puissance %.1f %%, pilotage %s.",
                link.toShortString(), Math.sqrt(link.distSqr(worldPosition)), core.power() * 100.0d,
                core.manual() ? "manuel" : "automatique")).withStyle(ChatFormatting.AQUA);
    }

    public void serverTick() {
        ticks++;
        if (!searched) {
            searched = true;
            if (link == null) {
                linkNearest();
            }
        }
        if (ticks % 20L == 0L) {
            refresh();
            broadcast(ticks % 100L == 0L);
        }
    }

    // -- Les ecrans dans le monde -------------------------------------------------------------------

    /** L'etat du pupitre, pour son ecran et pour les ecrans de son mur. */
    public EprConsoleState snapshot() {
        EprConsoleState state = new EprConsoleState();
        for (int s = 0; s < SCREENS; s++) {
            state.writeScreen(s, kinds[s], cells[s]);
        }
        EprBlockEntity reactor = reactor();
        if (reactor == null) {
            return state;
        }
        state.write(reactor.core());
        for (int i = 0; i < EprConsoleState.HISTORY; i++) {
            state.put(EprConsoleState.AT_HISTORY + i, EprConsoleState.scaled(
                    reactor.history(i) / (double) EprConsoleState.HISTORY_STEP, 255));
        }
        state.put(EprConsoleState.AT_DISTANCE, EprConsoleState.scaled(Math.sqrt(link.distSqr(worldPosition)), 255));
        return state;
    }

    /**
     * Envoie l'etat aux joueurs proches, s'il a change (ou de toute facon, pour qui vient d'arriver).
     * Personne a portee : rien n'est calcule.
     */
    private void broadcast(boolean always) {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        List<ServerPlayer> near = new ArrayList<>();
        for (ServerPlayer player : server.players()) {
            if (player.distanceToSqr(worldPosition.getX() + 0.5d, worldPosition.getY() + 0.5d,
                    worldPosition.getZ() + 0.5d) <= (double) WATCH * WATCH) {
                near.add(player);
            }
        }
        if (near.isEmpty()) {
            sent = new byte[0];
            return;
        }
        byte[] now = snapshot().bytes();
        if (!always && Arrays.equals(now, sent)) {
            return;
        }
        sent = now;
        EprConsoleNet.Live payload = new EprConsoleNet.Live(worldPosition, now);
        for (ServerPlayer player : near) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }

    /** Cote client : l'etat recu du serveur. */
    public void acceptLive(byte[] data) {
        live = new EprConsoleState(data);
        liveVersion++;
        liveTime = level == null ? 0L : level.getGameTime();
    }

    /**
     * Cote client : l'etat est-il frais ? Le serveur le renvoie au moins toutes les cinq secondes aux
     * joueurs proches ; dix secondes sans nouvelles, et les ecrans du mur reviennent a leur peinture.
     */
    public boolean liveFresh() {
        return level != null && liveTime != Long.MIN_VALUE && level.getGameTime() - liveTime < 200L;
    }

    /** Cote client : ce que les ecrans du mur montrent, et son numero (il change a chaque etat recu). */
    public EprConsoleState live() {
        return live;
    }

    public int liveVersion() {
        return liveVersion;
    }

    /** L'etat des ecrans du mur : celui du reacteur. */
    public EprConsoleBlock.Etat etat() {
        EprBlockEntity reactor = reactor();
        if (reactor == null) {
            return EprConsoleBlock.Etat.ETEINT;
        }
        EprCore core = reactor.core();
        return switch (core.mode()) {
            case MARCHE -> core.waitingForBoron() ? EprConsoleBlock.Etat.ALARME : EprConsoleBlock.Etat.MARCHE;
            case AU -> EprConsoleBlock.Etat.ALARME;
            default -> core.damage() > 0.0d || core.melt() != EprCore.Melt.NONE ? EprConsoleBlock.Etat.ALARME
                    : EprConsoleBlock.Etat.ARRET;
        };
    }

    private void refresh() {
        BlockState state = getBlockState();
        if (level != null && !level.isClientSide() && state.hasProperty(EprConsoleBlock.FACING)) {
            EprConsole.setEtat(level, worldPosition, state.getValue(EprConsoleBlock.FACING), etat());
        }
    }

    // -- Les six ecrans de mesure -------------------------------------------------------------------

    public int kind(int screen) {
        return kinds[screen];
    }

    /** L'assemblage est-il de ceux que l'ecran mesure ? */
    public boolean cell(int screen, int assembly) {
        return cells[screen][assembly];
    }

    /** L'ecran passe a la mesure suivante. */
    public void cycle(int screen) {
        if (screen >= 0 && screen < SCREENS) {
            kinds[screen] = (kinds[screen] + 1) % KINDS;
            setChanged();
        }
    }

    /** L'ecran mesure desormais ces assemblages (rien de choisi : tout le coeur). */
    public void assign(int screen, boolean[] selection) {
        if (screen < 0 || screen >= SCREENS) {
            return;
        }
        boolean any = false;
        for (boolean b : selection) {
            any |= b;
        }
        for (int i = 0; i < EprCore.CORE; i++) {
            cells[screen][i] = !any || selection[i];
        }
        setChanged();
    }

    // -- La sauvegarde -----------------------------------------------------------------------------

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putInt("linked", link == null ? 0 : 1);
        if (link != null) {
            output.putInt("link_x", link.getX());
            output.putInt("link_y", link.getY());
            output.putInt("link_z", link.getZ());
        }
        output.putIntArray("kinds", kinds.clone());
        int[] packed = new int[SCREENS * WORDS];
        for (int s = 0; s < SCREENS; s++) {
            for (int i = 0; i < EprCore.CORE; i++) {
                if (cells[s][i]) {
                    packed[s * WORDS + i / 32] |= 1 << (i % 32);
                }
            }
        }
        output.putIntArray("cells", packed);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        link = input.getIntOr("linked", 0) == 0 ? null : new BlockPos(input.getIntOr("link_x", 0),
                input.getIntOr("link_y", 0), input.getIntOr("link_z", 0));
        searched = link != null;
        int[] savedKinds = input.getIntArray("kinds").orElse(null);
        for (int s = 0; savedKinds != null && s < Math.min(SCREENS, savedKinds.length); s++) {
            kinds[s] = Math.floorMod(savedKinds[s], KINDS);
        }
        int[] packed = input.getIntArray("cells").orElse(null);
        if (packed != null && packed.length >= SCREENS * WORDS) {
            for (int s = 0; s < SCREENS; s++) {
                for (int i = 0; i < EprCore.CORE; i++) {
                    cells[s][i] = (packed[s * WORDS + i / 32] & (1 << (i % 32))) != 0;
                }
            }
        }
    }
}

package fr.atraxterra.dohy.nuclear.epr;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Le pupitre de conduite, cote menu : aucune case, que des mesures et des commandes.
 *
 * <p>Les mesures du reacteur lie sont celles de sa salle de commande ({@link EprMenu}, les memes
 * entiers de 16 bits). Le reste, propre au pupitre, part deux fois par seconde dans un paquet
 * ({@link EprConsoleNet.State}, un {@link EprConsoleState}) : la position, la demande et le groupe de
 * chaque grappe, la puissance de chaque assemblage, la courbe de puissance, les six ecrans de mesure.
 *
 * <p>Les boutons du reacteur (marche, arret d'urgence, consigne) passent par
 * {@link #clickMenuButton} ; ceux du pupitre, qui portent un choix d'assemblages, par
 * {@link EprConsoleNet.Command}. Le choix lui-meme reste a l'ecran du joueur, comme sur le pupitre du
 * RBMK de NTM.
 */
public class EprConsoleMenu extends AbstractContainerMenu {

    /** Les commandes du pupitre ({@link EprConsoleNet.Command}). */
    public static final int OP_EXTRACT = 0;
    public static final int OP_GROUP = 1;
    public static final int OP_MANUAL = 2;
    public static final int OP_BORON = 3;
    public static final int OP_SCREEN_KIND = 4;
    public static final int OP_SCREEN_ASSIGN = 5;
    public static final int OP_LINK = 6;

    private final EprConsoleBlockEntity console;
    private final ServerPlayer viewer;
    private final ContainerData data;
    private EprBlockEntity reactor;
    private ContainerData source;
    private EprConsoleState state = new EprConsoleState();
    private boolean dirty = true;
    private int sinceSync;

    /** Cote serveur : le pupitre lui-meme. */
    public EprConsoleMenu(int containerId, Inventory inventory, EprConsoleBlockEntity console) {
        super(DoHyEpr.CONSOLE_MENU.get(), containerId);
        this.console = console;
        this.viewer = inventory.player instanceof ServerPlayer server ? server : null;
        this.data = new ContainerData() {
            @Override
            public int get(int index) {
                return source == null ? 0 : source.get(index);
            }

            @Override
            public void set(int index, int value) {
            }

            @Override
            public int getCount() {
                return EprMenu.DATA_SIZE;
            }
        };
        follow();
        addDataSlots(data);
    }

    /** Cote client : tout est vide, la synchronisation suit. */
    public EprConsoleMenu(int containerId, Inventory inventory) {
        super(DoHyEpr.CONSOLE_MENU.get(), containerId);
        this.console = null;
        this.viewer = null;
        this.data = new SimpleContainerData(EprMenu.DATA_SIZE);
        addDataSlots(data);
    }

    /** Le reacteur du moment : le pupitre peut en changer, le reacteur disparaitre. */
    private void follow() {
        EprBlockEntity now = console == null ? null : console.reactor();
        if (now != reactor) {
            reactor = now;
            source = now == null ? null : now.data();
            dirty = true;
        }
    }

    // -- Les mesures -------------------------------------------------------------------------------

    public int get(int index) {
        return data.get(index);
    }

    public int unsigned(int index) {
        return data.get(index) & 0xFFFF;
    }

    /** L'etat du pupitre : cote client, le dernier recu. */
    public EprConsoleState state() {
        return state;
    }

    public boolean linked() {
        return state.linked();
    }

    /** Cote client : l'etat recu du serveur. */
    public void accept(byte[] received) {
        if (received != null && received.length == EprConsoleState.SIZE) {
            state = new EprConsoleState(received);
        }
    }

    // -- Le serveur --------------------------------------------------------------------------------

    @Override
    public void broadcastChanges() {
        follow();
        super.broadcastChanges();
        if (viewer != null && console != null && (dirty || ++sinceSync >= 10)) {
            dirty = false;
            sinceSync = 0;
            PacketDistributor.sendToPlayer(viewer, new EprConsoleNet.State(containerId, console.snapshot().bytes()));
        }
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        follow();
        if (reactor == null) {
            return false;
        }
        dirty = true;
        return reactor.button(id, player);
    }

    /** Une commande du pupitre, venue de l'ecran du joueur. */
    public void command(Player player, int op, int value, byte[] bits) {
        if (console == null || !stillValid(player)) {
            return;
        }
        follow();
        boolean[] selection = EprConsoleState.unpack(bits);
        switch (op) {
            case OP_SCREEN_KIND -> console.cycle(value);
            case OP_SCREEN_ASSIGN -> console.assign(value, selection);
            case OP_LINK -> console.linkNext();
            case OP_EXTRACT -> {
                if (reactor != null) {
                    reactor.extract(selection, value);
                }
            }
            case OP_GROUP -> {
                if (reactor != null) {
                    reactor.assign(selection, value);
                }
            }
            case OP_MANUAL -> {
                if (reactor != null) {
                    reactor.setManual(value != 0);
                }
            }
            case OP_BORON -> {
                if (reactor != null) {
                    reactor.boronTarget(value);
                }
            }
            default -> {
            }
        }
        follow();
        dirty = true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    /** Le pupitre reste ouvert a huit blocs de sa commande. */
    @Override
    public boolean stillValid(Player player) {
        if (console == null) {
            return true;
        }
        return !console.isRemoved() && player.distanceToSqr(console.getBlockPos().getX() + 0.5d,
                console.getBlockPos().getY() + 0.5d, console.getBlockPos().getZ() + 0.5d) <= 64.0d;
    }
}

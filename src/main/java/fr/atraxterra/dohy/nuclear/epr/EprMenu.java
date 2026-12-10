package fr.atraxterra.dohy.nuclear.epr;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * La salle de commande de l'EPR : ses trois cases (assemblages neufs, bore, assemblages sortis),
 * l'inventaire du joueur, et les mesures du reacteur.
 *
 * <p>Les mesures passent par {@link ContainerData}, que le jeu synchronise seul a chaque changement,
 * mais en entiers de 16 bits : chacune y est mise a l'echelle (dixiemes de degre, de bar, de pour
 * cent...). La carte du coeur suit : un octet par assemblage (le type en haut, l'epuisement en seize
 * crans en bas), deux par entier.
 *
 * <p>Les boutons de l'ecran arrivent ici par {@link #clickMenuButton} (le paquet du jeu, sans reseau a
 * ecrire) : marche-arret, arret d'urgence, consigne, dechargement, trains de sauvegarde.
 */
public class EprMenu extends AbstractContainerMenu {

    public static final int MODE = 0;
    public static final int TRIP = 1;
    public static final int POWER = 2;
    public static final int SETPOINT = 3;
    public static final int TARGET = 4;
    public static final int CEILING = 5;
    public static final int T_AVG = 6;
    public static final int T_HOT = 7;
    public static final int T_COLD = 8;
    public static final int PRESSURE = 9;
    public static final int T_FUEL = 10;
    public static final int STOP = 11;
    public static final int PILOT = 12;
    public static final int BORON = 13;
    public static final int RESERVE = 14;
    public static final int XENON = 15;
    public static final int RHO = 16;
    public static final int PERIOD = 17;
    public static final int HEAT = 18;
    public static final int DECAY = 19;
    public static final int SG_LEVEL = 20;
    public static final int STEAM_RATE = 21;
    public static final int VENTED = 22;
    public static final int STEAM_TANK = 23;
    public static final int WATER = 24;
    public static final int LOADED = 25;
    public static final int SPENT = 26;
    public static final int BURNUP = 27;
    public static final int HOTTEST = 28;
    public static final int FLAGS = 29;
    /** La surete : les baches ASG des quatre trains (pour mille). */
    public static final int ASG_1 = 30;
    public static final int ASG_2 = 31;
    public static final int ASG_3 = 32;
    public static final int ASG_4 = 33;
    /** Les trains en service, les ASG qui versent, l'injection, les soupapes ({@link #SAFETY_INJECTING}...). */
    public static final int SAFETY = 34;
    public static final int IRWST = 35;
    public static final int INVENTORY = 36;
    public static final int INJECTED = 37;
    public static final int T_CORE = 38;
    public static final int DAMAGE = 39;
    public static final int MELT = 40;
    public static final int EROSION = 41;
    public static final int MELT_TIME = 42;
    /** Le rayonnement a la porte, en dixiemes de RAD/s a un bloc. */
    public static final int DOSE = 43;
    /** Le dernier demarrage refuse, quelques secondes : un {@code REFUSED_*}, 0 sinon. */
    public static final int REFUSAL = 44;
    public static final int MAP = 45;
    public static final int MAP_SIZE = (EprCore.CORE + 1) / 2;
    public static final int DATA_SIZE = MAP + MAP_SIZE;

    /** Les bits de {@link #FLAGS}. */
    public static final int FLAG_BORON = 1;
    public static final int FLAG_REFUEL = 2;
    public static final int FLAG_UNLOAD = 4;
    /** Le pilotage manuel (le pupitre) ; des grappes desalignees de leur famille. */
    public static final int FLAG_MANUAL = 8;
    public static final int FLAG_SKEWED = 16;

    /** Les bits de {@link #SAFETY} au-dela des trains (0 a 3) et de leurs ASG (4 a 7). */
    public static final int SAFETY_INJECTING = 1 << 8;
    public static final int SAFETY_RELIEF = 1 << 9;

    /** Pourquoi le demarrage est refuse. */
    public static final int REFUSED_MELTED = 1;
    public static final int REFUSED_DAMAGED = 2;
    public static final int REFUSED_WATER = 3;
    public static final int REFUSED_TRAINS = 4;
    public static final int REFUSED_EMPTY = 5;

    public static final int BUTTON_TOGGLE = 0;
    public static final int BUTTON_SCRAM = 1;
    public static final int BUTTON_MINUS_10 = 2;
    public static final int BUTTON_MINUS_1 = 3;
    public static final int BUTTON_PLUS_1 = 4;
    public static final int BUTTON_PLUS_10 = 5;
    public static final int BUTTON_UNLOAD = 6;
    /** Isoler ou remettre en service un train de sauvegarde. */
    public static final int BUTTON_TRAIN_1 = 7;
    public static final int BUTTON_TRAIN_2 = 8;
    public static final int BUTTON_TRAIN_3 = 9;
    public static final int BUTTON_TRAIN_4 = 10;

    /** Les cases du reacteur et du joueur, dans le panneau de l'ecran (320 x 250). */
    public static final int FUEL_X = 12;
    public static final int FUEL_Y = 166;
    public static final int BORON_X = 34;
    public static final int SPENT_X = 56;
    public static final int PLAYER_X = 80;
    public static final int PLAYER_Y = 166;
    public static final int HOTBAR_Y = 224;

    private final Container container;
    private final ContainerData data;
    private final EprBlockEntity reactor;

    /** Cote serveur : le reacteur lui-meme. */
    public EprMenu(int containerId, Inventory inventory, EprBlockEntity reactor) {
        this(containerId, inventory, reactor, reactor.data(), reactor);
    }

    /** Cote client : tout est vide, la synchronisation suit. */
    public EprMenu(int containerId, Inventory inventory) {
        this(containerId, inventory, new SimpleContainer(3), new SimpleContainerData(DATA_SIZE), null);
    }

    private EprMenu(int containerId, Inventory inventory, Container container, ContainerData data,
                    EprBlockEntity reactor) {
        super(DoHyEpr.MENU.get(), containerId);
        this.container = container;
        this.data = data;
        this.reactor = reactor;
        checkContainerSize(container, 3);
        checkContainerDataCount(data, DATA_SIZE);
        container.startOpen(inventory.player);
        addSlot(new Slot(container, EprBlockEntity.SLOT_FUEL, FUEL_X, FUEL_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return EprBlockEntity.fuelOf(stack) != null;
            }
        });
        addSlot(new Slot(container, EprBlockEntity.SLOT_BORON, BORON_X, FUEL_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return EprBlockEntity.boronValue(stack) > 0.0d;
            }
        });
        addSlot(new Slot(container, EprBlockEntity.SLOT_SPENT, SPENT_X, FUEL_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }
        });
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, col + row * 9 + 9, PLAYER_X + col * 18, PLAYER_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, PLAYER_X + col * 18, HOTBAR_Y));
        }
        addDataSlots(data);
    }

    public int get(int index) {
        return data.get(index);
    }

    /** Une valeur synchronisee lue comme un entier de 16 bits sans signe. */
    public int unsigned(int index) {
        return data.get(index) & 0xFFFF;
    }

    /** Un assemblage de la carte : le type (-1 vide) et l'epuisement (0 a 15). */
    public int mapType(int assembly) {
        int packed = unsigned(MAP + assembly / 2);
        int b = assembly % 2 == 0 ? packed >> 8 : packed & 0xFF;
        int type = b >> 4;
        return type == 15 ? -1 : type;
    }

    public int mapBurnup(int assembly) {
        int packed = unsigned(MAP + assembly / 2);
        int b = assembly % 2 == 0 ? packed >> 8 : packed & 0xFF;
        return b & 0xF;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (reactor == null) {
            return false;
        }
        return reactor.button(id, player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        if (index < 3) {
            if (!moveItemStackTo(stack, 3, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (EprBlockEntity.fuelOf(stack) != null) {
            if (!moveItemStackTo(stack, 0, 1, false)) {
                return ItemStack.EMPTY;
            }
        } else if (EprBlockEntity.boronValue(stack) > 0.0d) {
            if (!moveItemStackTo(stack, 1, 2, false)) {
                return ItemStack.EMPTY;
            }
        } else {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        return container.stillValid(player);
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        container.stopOpen(player);
    }
}

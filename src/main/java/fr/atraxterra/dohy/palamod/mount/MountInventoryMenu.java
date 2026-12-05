package fr.atraxterra.dohy.palamod.mount;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * L'inventaire de la monture ({@code MountContainer} et {@code UIMountInventory} de Mount 6.1.0) :
 * la case de corne, les 36 cases de la monture et les 36 du joueur, en deux listes de quatre
 * colonnes qui defilent, six rangees a la fois.
 *
 * <p>Dans le jar, l'ecran deplace les cases en defilant ; en 26.2, la place d'une case est fixee a
 * sa creation. Chaque case existe donc une fois par place ou le defilement peut la montrer : une
 * liste de neuf rangees a quatre fenetres (decalages 0 a 3), et une case de la rangee r un
 * exemplaire pour chaque decalage de r - 5 a r. Tous visent la meme case du conteneur, comme deux
 * cases d'un meme coffre ; l'ecran n'active que ceux du decalage courant, que le serveur n'a pas
 * besoin de connaitre. Les premiers exemplaires de chaque liste servent au shift-clic, dans l'ordre
 * du coffre du jeu pour le joueur (le sac, puis la barre).
 *
 * <p>Seules les {@code max(1, cases x niveau / 100)} premieres cases de la monture s'ouvrent. Une
 * case fermee garde ce qu'elle contenait (une monture de plus haut niveau, ou d'une autre espece,
 * l'avait remplie) sans qu'on puisse y toucher. La corne n'est qu'au Dancarok. Le contenu est celui
 * du joueur ({@link MountData}), lu et ecrit en direct.
 *
 * <p>Les places sont celles du jar, en pour cent de l'ecran de 1920 x 1080, ramenees au panneau de
 * l'ecran (coin en 171, 95) au quart : x = (X - 171) / 4, y = (Y - 95) / 4.
 */
public class MountInventoryMenu extends AbstractContainerMenu {

    public static final int COLUMNS = 4;
    /** Les rangees entieres dans la zone qui defile (26,5 a 83,5 % de la hauteur). */
    public static final int VISIBLE = 6;
    public static final int CELLS = MountData.INVENTORY_SIZE;
    public static final int ROWS = CELLS / COLUMNS;
    public static final int MAX_OFFSET = ROWS - VISIBLE;
    /** 4,8 % de 1920 : 92 pixels du jar, 23 de l'interface. */
    public static final int PITCH = 23;
    /** La premiere rangee : 27 % de la hauteur. */
    public static final int GRID_Y = 51;
    /** Les listes : 42,25 % et 66,75 % de la largeur. */
    public static final int MOUNT_X = 162;
    public static final int PLAYER_X = 279;
    /** La corne : 15,5 % et 31 %. */
    public static final int HORN_X = 33;
    public static final int HORN_Y = 62;

    public static final int HORN = 0;
    public static final int MOUNT_FIRST = 1;
    public static final int PLAYER_FIRST = MOUNT_FIRST + CELLS;
    public static final int PLAYER_END = PLAYER_FIRST + CELLS;

    /** La croix du jar : retour a l'accueil de la monture. */
    public static final int BUTTON_HOME = 0;

    public static final int LIST_HORN = 0;
    public static final int LIST_MOUNT = 1;
    public static final int LIST_PLAYER = 2;

    /** {@code canInteractWith} : a moins de 10 blocs. */
    private static final double RANGE = 10.0d;
    /** L'inventaire du joueur dans l'ordre du coffre du jeu : le sac (9 a 35), puis la barre. */
    private static final int[] PLAYER_ORDER = new int[CELLS];

    static {
        for (int index = 0; index < CELLS; index++) {
            PLAYER_ORDER[index] = (index + 9) % CELLS;
        }
    }

    /** Le joueur, cote serveur ; null cote client. */
    private final ServerPlayer owner;
    private final MountSpecies species;
    private final int level;
    private final int open;
    private final String name;
    private final Container mount;
    /** La premiere rangee montree de chaque liste (cote client, ou l'ecran les change). */
    private int mountOffset;
    private int playerOffset;

    /** Cote client : l'espece, le niveau et le nom viennent du serveur, le contenu suit. */
    public MountInventoryMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, inventory, null, MountSpecies.byId(buffer.readUtf()), buffer.readVarInt(),
                buffer.readUtf(), new SimpleContainer(1 + CELLS));
    }

    public MountInventoryMenu(int containerId, Inventory inventory, ServerPlayer owner) {
        this(containerId, inventory, owner, MountManager.data(owner));
    }

    private MountInventoryMenu(int containerId, Inventory inventory, ServerPlayer owner, MountData data) {
        this(containerId, inventory, owner, data.species(), data.level(), data.name(), new Live(data));
    }

    private MountInventoryMenu(int containerId, Inventory inventory, ServerPlayer owner, MountSpecies species,
                               int level, String name, Container mount) {
        super(PalaMount.INVENTORY_MENU.get(), containerId);
        this.owner = owner;
        this.species = species;
        this.level = level;
        this.open = MountLevels.slots(species, level);
        this.name = name;
        this.mount = mount;
        // La corne : au Dancarok seulement ; ailleurs gardee, pas posee sur une autre espece.
        addSlot(new Cell(mount, HORN, LIST_HORN, 0, 0, !species.hasHorn()));
        for (int cell = 0; cell < CELLS; cell++) {
            addSlot(new Cell(mount, MOUNT_FIRST + cell, LIST_MOUNT, cell, first(cell), cell >= open));
        }
        for (int cell : PLAYER_ORDER) {
            addSlot(new Cell(inventory, cell, LIST_PLAYER, cell, first(cell), false));
        }
        for (int cell = 0; cell < CELLS; cell++) {
            for (int offset = first(cell) + 1; offset <= last(cell); offset++) {
                addSlot(new Cell(mount, MOUNT_FIRST + cell, LIST_MOUNT, cell, offset, cell >= open));
            }
        }
        for (int cell = 0; cell < CELLS; cell++) {
            for (int offset = first(cell) + 1; offset <= last(cell); offset++) {
                addSlot(new Cell(inventory, cell, LIST_PLAYER, cell, offset, false));
            }
        }
    }

    /** Le premier decalage qui montre la case : sa rangee est la derniere des six. */
    private static int first(int cell) {
        return Math.max(0, cell / COLUMNS - (VISIBLE - 1));
    }

    /** Le dernier : sa rangee est la premiere, sans depasser la fin de la liste. */
    private static int last(int cell) {
        return Math.min(cell / COLUMNS, MAX_OFFSET);
    }

    /** Ouvre l'inventaire de la monture equipee ; le titre porte son nom. */
    public static void open(ServerPlayer player) {
        MountData data = MountManager.data(player);
        player.openMenu(new SimpleMenuProvider((id, inventory, viewer) -> new MountInventoryMenu(id, inventory, player),
                Component.literal("Inventaire de " + data.name())), buffer -> {
            buffer.writeUtf(data.species().id());
            buffer.writeVarInt(data.level());
            buffer.writeUtf(data.name());
        });
    }

    // -- Ce que l'ecran lit ----------------------------------------------------------------

    public MountSpecies species() {
        return species;
    }

    public int level() {
        return level;
    }

    /** Les cases ouvertes de la monture. */
    public int openCells() {
        return open;
    }

    public String mountName() {
        return name;
    }

    /** Ce que garde la case {@code cell} de la monture (0 a 35). */
    public ItemStack mountItem(int cell) {
        return mount.getItem(MOUNT_FIRST + cell);
    }

    /**
     * Les cases de la monture que l'ecran montre : celles de l'espece (le jar ne montre que les
     * ouvertes ; les fermees ont ici leur cadenas), et au-dela celles qui gardent un objet.
     */
    public int shownCells() {
        int shown = species.slotsAtMax();
        for (int cell = CELLS - 1; cell >= shown; cell--) {
            if (!mountItem(cell).isEmpty()) {
                return cell + 1;
            }
        }
        return shown;
    }

    public int mountRows() {
        return (shownCells() + COLUMNS - 1) / COLUMNS;
    }

    public int maxMountOffset() {
        return Math.max(0, mountRows() - VISIBLE);
    }

    public int mountOffset() {
        return mountOffset;
    }

    public int playerOffset() {
        return playerOffset;
    }

    /** L'ecran fait defiler la liste de la monture : borne a ce qu'elle a de rangees. */
    public void scrollMount(int offset) {
        mountOffset = Math.clamp(offset, 0, maxMountOffset());
    }

    public void scrollPlayer(int offset) {
        playerOffset = Math.clamp(offset, 0, MAX_OFFSET);
    }

    // -- Le menu -----------------------------------------------------------------------------

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id != BUTTON_HOME || owner == null || player != owner) {
            return false;
        }
        MountMenus.openHome(owner);
        return true;
    }

    @Override
    public boolean stillValid(Player player) {
        if (owner == null) {
            return true;
        }
        if (player != owner) {
            return false;
        }
        Dancarok summoned = MountManager.summoned(owner);
        return summoned != null && owner.distanceTo(summoned) <= RANGE;
    }

    /** De la monture (ou de la corne) vers le joueur ; du joueur vers la corne, puis la monture. */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem() || slot instanceof Cell cell && cell.locked()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        if (slot.container == mount) {
            if (!moveItemStackTo(stack, PLAYER_FIRST, PLAYER_END, true)) {
                return ItemStack.EMPTY;
            }
        } else if (!moveItemStackTo(stack, HORN, PLAYER_FIRST, false)) {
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
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return !(slot instanceof Cell cell && cell.locked()) && super.canTakeItemForPickAll(stack, slot);
    }

    /**
     * Une case : la corne, ou une case d'une liste a un decalage. Fermee, rien n'y entre, rien n'en
     * sort, rien ne s'y empile.
     */
    public final class Cell extends Slot {

        private final int list;
        private final int cell;
        private final int offset;
        private final boolean locked;

        Cell(Container container, int containerSlot, int list, int cell, int offset, boolean locked) {
            super(container, containerSlot, x(list, cell), y(list, cell, offset));
            this.list = list;
            this.cell = cell;
            this.offset = offset;
            this.locked = locked;
        }

        private static int x(int list, int cell) {
            return list == LIST_HORN ? HORN_X : (list == LIST_MOUNT ? MOUNT_X : PLAYER_X) + cell % COLUMNS * PITCH;
        }

        private static int y(int list, int cell, int offset) {
            return list == LIST_HORN ? HORN_Y : GRID_Y + (cell / COLUMNS - offset) * PITCH;
        }

        public int list() {
            return list;
        }

        /** Sa place dans la liste, de 0 a 35 (l'index de l'inventaire, pour le joueur). */
        public int cell() {
            return cell;
        }

        public boolean locked() {
            return locked;
        }

        /** Cote client, celle du decalage courant ; le serveur les garde toutes. */
        @Override
        public boolean isActive() {
            if (owner != null || list == LIST_HORN) {
                return true;
            }
            if (list == LIST_PLAYER) {
                return offset == playerOffset;
            }
            return offset == mountOffset && cell < shownCells();
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return !locked && (list != LIST_HORN || MountHornItem.tierOf(stack) != null);
        }

        @Override
        public boolean mayPickup(Player player) {
            return !locked && super.mayPickup(player);
        }

        @Override
        public int getMaxStackSize() {
            return locked ? 0 : list == LIST_HORN ? 1 : super.getMaxStackSize();
        }

        @Override
        public int getMaxStackSize(ItemStack stack) {
            return locked ? 0 : super.getMaxStackSize(stack);
        }
    }

    /**
     * Le coffre lit et ecrit directement les donnees du joueur : aucune copie
     * a resynchroniser. Une monture tuee menu ouvert, ou une corne qui casse
     * en plein coup, vide les donnees ; le coffre le voit aussitot, et rien ne
     * peut revenir de lui a la fermeture.
     */
    private static final class Live implements Container {

        private final MountData data;
        private final int open;

        Live(MountData data) {
            this.data = data;
            this.open = data.slots();
        }

        private boolean isOpen(int index) {
            return index >= MOUNT_FIRST && index - MOUNT_FIRST < open;
        }

        private boolean writable(int index) {
            return index == HORN || isOpen(index);
        }

        @Override
        public int getContainerSize() {
            return 1 + CELLS;
        }

        @Override
        public boolean isEmpty() {
            return data.horn().isEmpty() && data.inventory().stream().allMatch(ItemStack::isEmpty);
        }

        @Override
        public ItemStack getItem(int index) {
            if (index == HORN) {
                return data.horn();
            }
            if (index < MOUNT_FIRST || index >= getContainerSize()) {
                return ItemStack.EMPTY;
            }
            return data.inventory().get(index - MOUNT_FIRST);
        }

        @Override
        public ItemStack removeItem(int index, int count) {
            if (!writable(index)) {
                return ItemStack.EMPTY;
            }
            ItemStack stack = getItem(index);
            if (stack.isEmpty() || count <= 0) {
                return ItemStack.EMPTY;
            }
            ItemStack taken = stack.split(count);
            if (stack.isEmpty()) {
                setItem(index, ItemStack.EMPTY);
            }
            return taken;
        }

        @Override
        public ItemStack removeItemNoUpdate(int index) {
            if (!writable(index)) {
                return ItemStack.EMPTY;
            }
            ItemStack stack = getItem(index);
            setItem(index, ItemStack.EMPTY);
            return stack;
        }

        @Override
        public void setItem(int index, ItemStack stack) {
            if (index == HORN) {
                data.setHorn(stack);
            } else if (isOpen(index)) {
                data.inventory().set(index - MOUNT_FIRST, stack);
            }
        }

        @Override
        public void setChanged() {
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }

        @Override
        public void clearContent() {
        }
    }
}

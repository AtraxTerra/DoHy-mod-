package fr.atraxterra.dohy.palamod.golem;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * L'ecran du golem de Paladium ({@code ContainerGolem} de GuardianGolem 6.1.0) : son portrait, son
 * niveau, ses degats et sa vie, la liste blanche, le renommage, et l'inventaire du joueur aux places
 * du jar (171, 127 au pas de 18 ; barre en 185).
 *
 * <p>Les cases du golem de l'original (liste blanche, renommeur, trois cosmetiques) gardaient leurs
 * objets dans le golem. Ici, la liste blanche et le nom se posent comme on les presente au golem :
 * un clic sur leur case avec l'objet tenu a la souris ({@link #BUTTON_WHITELIST} : les noms de la
 * liste sont copies, la liste reste a la souris ; {@link #BUTTON_RENAME} : une etiquette renommee
 * donne son nom au golem et s'use, comme sur un animal). Les cosmetiques n'existent pas sur Berskar.
 *
 * <p>Les boutons du bas ouvrent l'arbre ({@link #BUTTON_TREE}), le stockage ({@link #BUTTON_STORAGE},
 * avec la competence Stockeur) et les choix ({@link #BUTTON_CHOICES}), comme dans le jar.
 */
public class GolemMainMenu extends AbstractContainerMenu {

    public static final int BUTTON_TREE = 0;
    public static final int BUTTON_STORAGE = 1;
    public static final int BUTTON_CHOICES = 2;
    public static final int BUTTON_WHITELIST = 10;
    public static final int BUTTON_RENAME = 20;

    /** Les places du jar : l'inventaire du joueur, au pas de 18. */
    public static final int PLAYER_X = 171;
    public static final int PLAYER_Y = 127;
    public static final int HOTBAR_Y = 185;
    public static final int PITCH = 18;

    /** Ce que l'ecran affiche, tenu a jour par le serveur. */
    public static final int LEVEL = 0;
    public static final int SUB_XP = 1;
    public static final int NEXT_XP = 2;
    public static final int POINTS = 3;
    public static final int DAMAGE_HUNDREDTHS = 4;
    public static final int HEALTH = 5;
    public static final int MAX_HEALTH = 6;
    public static final int FLAGS = 7;
    private static final int DATA_SIZE = 8;

    public static final int FLAG_STORAGE = 1;
    public static final int FLAG_CHOICES = 2;
    public static final int FLAG_LOADING = 4;
    public static final int FLAG_MANAGE = 8;

    private final GuardianGolem golem;
    private final ContainerData data;
    private final int golemId;
    private final String owner;
    private final String name;
    private final List<String> whitelist;

    /** Cote client : le golem, son proprietaire, son nom et sa liste blanche viennent du serveur. */
    public GolemMainMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, inventory, null, buffer.readVarInt(), buffer.readUtf(), buffer.readUtf(),
                readNames(buffer));
    }

    private GolemMainMenu(int containerId, Inventory inventory, GuardianGolem golem, int golemId, String owner,
                          String name, List<String> whitelist) {
        super(PalaGolem.GOLEM_MENU.get(), containerId);
        this.golem = golem;
        this.golemId = golemId;
        this.owner = owner;
        this.name = name;
        this.whitelist = List.copyOf(whitelist);
        this.data = golem == null ? new SimpleContainerData(DATA_SIZE) : new Live(golem, inventory.player);
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, column + row * 9 + 9, PLAYER_X + column * PITCH, PLAYER_Y + row * PITCH));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, PLAYER_X + column * PITCH, HOTBAR_Y));
        }
        addDataSlots(data);
    }

    private static List<String> readNames(RegistryFriendlyByteBuf buffer) {
        int count = Math.min(buffer.readVarInt(), 64);
        List<String> names = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            names.add(buffer.readUtf());
        }
        return names;
    }

    /** Ouvre l'ecran du golem ; il se rouvre apres un changement de nom ou de liste blanche. */
    public static void open(ServerPlayer player, GuardianGolem golem) {
        String name = golem.hasCustomName() ? golem.getCustomName().getString() : "";
        List<String> names = golem.whitelist();
        player.openMenu(new SimpleMenuProvider((id, inventory, viewer) -> new GolemMainMenu(id, inventory, golem,
                golem.getId(), golem.describeOwner(), name, names), Component.literal("Golem")), buffer -> {
                    buffer.writeVarInt(golem.getId());
                    buffer.writeUtf(golem.describeOwner());
                    buffer.writeUtf(name);
                    buffer.writeVarInt(names.size());
                    names.forEach(buffer::writeUtf);
                });
    }

    public int golemId() {
        return golemId;
    }

    public String owner() {
        return owner;
    }

    public String golemName() {
        return name;
    }

    public List<String> whitelist() {
        return whitelist;
    }

    public int value(int index) {
        return data.get(index);
    }

    public boolean flag(int flag) {
        return (data.get(FLAGS) & flag) != 0;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (golem == null || !(player instanceof ServerPlayer server) || !GolemMenus.usable(server, golem)) {
            return false;
        }
        switch (id) {
            case BUTTON_TREE -> GolemMenus.openTree(server, golem);
            case BUTTON_STORAGE -> {
                if (!golem.has(GolemUpgrade.STOCKAGE)) {
                    return false;
                }
                GolemMenus.openStorage(server, golem);
            }
            case BUTTON_CHOICES -> {
                if (!GolemMenus.choicesAvailable(golem)) {
                    server.sendSystemMessage(Component.literal("Aucune competence a choix pour l'instant")
                            .withStyle(ChatFormatting.GRAY));
                    return false;
                }
                GolemMenus.openChoices(server, golem);
            }
            case BUTTON_WHITELIST -> {
                return whitelist(server);
            }
            case BUTTON_RENAME -> {
                return rename(server);
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    /** La liste blanche tenue a la souris : ses noms passent au golem, elle reste a la souris. */
    private boolean whitelist(ServerPlayer player) {
        ItemStack held = getCarried();
        if (!held.is(PalaGolem.WHITELIST.get()) || !golem.canManage(player)) {
            return false;
        }
        golem.setWhitelist(held.getOrDefault(PalaGolem.WHITELIST_NAMES.get(), List.of()));
        player.sendSystemMessage(Component.translatable("message.palamod.golem.whitelist", golem.whitelist().size())
                .withStyle(ChatFormatting.GREEN));
        reopen(player);
        return true;
    }

    /** Une etiquette renommee tenue a la souris : le golem prend son nom, l'etiquette s'use. */
    private boolean rename(ServerPlayer player) {
        ItemStack held = getCarried();
        Component name = held.get(DataComponents.CUSTOM_NAME);
        if (!held.is(Items.NAME_TAG) || name == null || !golem.canManage(player)) {
            return false;
        }
        golem.setCustomName(name);
        if (!player.getAbilities().instabuild) {
            held.shrink(1);
            setCarried(held);
        }
        player.sendSystemMessage(Component.literal("Le golem s'appelle maintenant " + name.getString())
                .withStyle(ChatFormatting.GREEN));
        reopen(player);
        return true;
    }

    /** L'ecran se rouvre avec le nouveau nom ou la nouvelle liste ; l'objet tenu revient au sac. */
    private void reopen(ServerPlayer player) {
        GuardianGolem target = golem;
        player.level().getServer().execute(() -> {
            if (player.containerMenu == this && GolemMenus.usable(player, target)) {
                open(player, target);
            }
        });
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        boolean moved = index < 27 ? moveItemStackTo(stack, 27, 36, false) : moveItemStackTo(stack, 0, 27, false);
        if (!moved) {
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
        return golem == null || player instanceof ServerPlayer server && GolemMenus.usable(server, golem);
    }

    /** Les valeurs du golem, lues a chaque synchronisation. */
    private static final class Live implements ContainerData {
        private final GuardianGolem golem;
        private final Player player;

        Live(GuardianGolem golem, Player player) {
            this.golem = golem;
            this.player = player;
        }

        @Override
        public int get(int index) {
            int level = golem.golemLevel();
            return switch (index) {
                case LEVEL -> level;
                case SUB_XP -> golem.subXp();
                case NEXT_XP -> level < GuardianGolem.MAX_LEVEL ? GuardianGolem.xpForLevel(level + 1) : 0;
                case POINTS -> golem.points();
                case DAMAGE_HUNDREDTHS -> (int) Math.round(golem.getAttributeValue(Attributes.ATTACK_DAMAGE) * 100.0d);
                case HEALTH -> Math.round(golem.getHealth());
                case MAX_HEALTH -> Math.round(golem.getMaxHealth());
                case FLAGS -> (golem.has(GolemUpgrade.STOCKAGE) ? FLAG_STORAGE : 0)
                        | (GolemMenus.choicesAvailable(golem) ? FLAG_CHOICES : 0)
                        | (golem.isLoading() ? FLAG_LOADING : 0)
                        | (player instanceof ServerPlayer server && golem.canManage(server) ? FLAG_MANAGE : 0);
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
        }

        @Override
        public int getCount() {
            return DATA_SIZE;
        }
    }
}

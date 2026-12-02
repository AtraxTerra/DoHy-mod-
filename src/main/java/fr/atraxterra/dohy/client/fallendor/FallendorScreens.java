package fr.atraxterra.dohy.client.fallendor;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.ui.Ui;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import fr.atraxterra.dohy.client.ui.screen.MachineKitScreen.Button;
import fr.atraxterra.dohy.client.ui.screen.MachineKitScreen.Design;
import fr.atraxterra.dohy.fallendor.CrusherModule;
import fr.atraxterra.dohy.fallendor.DoHyFallendor;
import fr.atraxterra.dohy.fallendor.GeodeCrackerBlockEntity;
import fr.atraxterra.dohy.fallendor.GeodeCrusherBlockEntity;
import fr.atraxterra.dohy.fallendor.GeodeItem;
import fr.atraxterra.dohy.palamod.machine.MachineLayout;
import fr.atraxterra.dohy.palamod.machine.MachineMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Les ecrans des machines de Fallendor, au style des machines de Paladium.
 *
 * <p>Le broyeur de geodes reprend l'ecran de la V13 ({@code UIJobsMinerGeodeCracker}) : la geode
 * entre les deux machoires d'un etau ({@code vise.png} du jar, la gauche en miroir), le bouton
 * « Resserrer », et ses quatre lignes d'etat. Pendant le broyage, l'etau se referme, tremble, et la
 * geode se fissure (les etapes de casse du jeu, par-dessus l'objet).
 *
 * <p>Le concasseur reprend celui de la V13 ({@code UIJobsMinerGeodeCrusher}) : les geodes en attente,
 * le fuel, la presse ({@code press_top.png} et {@code press_bottom.png} du jar) qui se referme sur la
 * geode en cours, sa vitesse et son bonus de butin, les sorties (verrouillees sans le module de
 * stockage) et les trois modules.
 */
public final class FallendorScreens {

    private static final Identifier VISE = id("textures/gui/fallendor/vise.png");
    private static final Identifier VISE_LEFT = id("textures/gui/fallendor/vise_left.png");
    /** Une machoire a l'ecran, et son image (deux fois plus fine). */
    private static final int VISE_W = 80;
    private static final int VISE_H = 32;
    private static final int VISE_TEXTURE_W = 160;
    private static final int VISE_TEXTURE_H = 64;
    /** L'ecart des machoires ouvertes, de part et d'autre du cadre de la case. */
    private static final int OPEN = 12;
    /** La part du broyage ou l'etau se referme. */
    private static final float CLOSING = 0.2f;

    private static final int BUTTON_X = 94;
    private static final int BUTTON_Y = 114;
    private static final int BUTTON_W = 74;
    private static final int BUTTON_H = 16;

    private static final Identifier[] CRACKS = new Identifier[10];

    static {
        for (int stage = 0; stage < CRACKS.length; stage++) {
            CRACKS[stage] = Identifier.withDefaultNamespace("textures/block/destroy_stage_" + stage + ".png");
        }
    }

    private FallendorScreens() {
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(DoHy.MOD_ID, path);
    }

    // -- Le broyeur de geodes -----------------------------------------------------------------------

    private enum CrackerState {
        EMPTY("PLACE TA GEODE", Ui.MUTED),
        READY("RESSERREZ L'ETAU", Ui.WHITE),
        WORKING("BROYAGE EN COURS...", 0xFFFAC400),
        OPENED("GEODE PRE-OUVERTE !", Ui.GREEN);

        private final String label;
        private final int color;

        CrackerState(String label, int color) {
            this.label = label;
            this.color = color;
        }
    }

    private static CrackerState state(MachineMenu menu) {
        if (menu.duration() > 0) {
            return CrackerState.WORKING;
        }
        ItemStack geode = menu.slots.get(GeodeCrackerBlockEntity.SLOT_GEODE).getItem();
        if (geode.isEmpty()) {
            return CrackerState.EMPTY;
        }
        return GeodeItem.closed(geode) ? CrackerState.READY : CrackerState.OPENED;
    }

    public static final Design CRACKER = new Design(Set.of(GeodeCrackerBlockEntity.SLOT_GEODE),
            (g, menu, mouseX, mouseY) -> {
                g.section(16, 38, "section_craft", "ETAU", 230);
                MachineLayout.SlotPos slot = MachineLayout.GEODE_CRACKER.slots()
                        .get(GeodeCrackerBlockEntity.SLOT_GEODE);
                CrackerState state = state(menu);
                int gap = OPEN;
                int shake = 0;
                if (state == CrackerState.WORKING) {
                    float progress = menu.progress();
                    gap = Math.round(OPEN * Math.max(0.0f, 1.0f - progress / CLOSING));
                    if (progress >= CLOSING) {
                        shake = (System.currentTimeMillis() / 50L) % 2L == 0L ? 1 : -1;
                    }
                }
                // Le grand cadre de la case va de x - 5 a x + 21 : les machoires s'y appuient.
                int y = slot.y() + 8 - VISE_H / 2;
                g.texture(VISE_LEFT, slot.x() - 5 - gap - VISE_W + shake, y, VISE_W, VISE_H, VISE_TEXTURE_W,
                        VISE_TEXTURE_H);
                g.texture(VISE, slot.x() + 21 + gap + shake, y, VISE_W, VISE_H, VISE_TEXTURE_W, VISE_TEXTURE_H);
                g.centered(Ui.PIXEL, state.label, slot.x() + 8, 102, 6, state.color);
                boolean ready = state == CrackerState.READY;
                boolean hovered = mouseX >= BUTTON_X && mouseX < BUTTON_X + BUTTON_W && mouseY >= BUTTON_Y
                        && mouseY < BUTTON_Y + BUTTON_H;
                g.button(BUTTON_X, BUTTON_Y, BUTTON_W, BUTTON_H, ready ? Ui.RED : 0xFF4A4950,
                        ready ? Ui.RED_DARK : 0xFF2E2D33, hovered && ready);
                g.centered(Ui.PIXEL, "RESSERRER", BUTTON_X + BUTTON_W / 2.0f, BUTTON_Y + 5, 5.5f,
                        ready ? Ui.WHITE : Ui.MUTED);
                tip(g, mouseX, mouseY, BUTTON_X, BUTTON_Y, BUTTON_W, BUTTON_H, List.of("Resserrer l'etau",
                        "Deux secondes : la geode ressort pre-ouverte", "Clic droit, en main, pour l'ouvrir"));
            },
            Map.of(GeodeCrackerBlockEntity.SLOT_GEODE, List.of("Geode fermee", "De n'importe quelle rarete")),
            List.of(new Button(GeodeCrackerBlockEntity.BUTTON_CRACK, BUTTON_X, BUTTON_Y, BUTTON_W, BUTTON_H)),
            (g, menu, mouseX, mouseY) -> {
                // Par-dessus la geode : ses fissures, de plus en plus profondes.
                if (menu.duration() > 0) {
                    MachineLayout.SlotPos slot = MachineLayout.GEODE_CRACKER.slots()
                            .get(GeodeCrackerBlockEntity.SLOT_GEODE);
                    int stage = Math.min(CRACKS.length - 1, (int) (menu.progress() * CRACKS.length));
                    g.texture(CRACKS[stage], slot.x(), slot.y(), 16, 16, 16, 16);
                }
            });

    // -- Le concasseur de geodes ----------------------------------------------------------------------

    private static final Identifier PRESS_TOP = id("textures/gui/fallendor/press_top.png");
    private static final Identifier PRESS_BOTTOM = id("textures/gui/fallendor/press_bottom.png");
    private static final Identifier LOCK = Ui.texture("spawner_lock");
    /** La geode en cours, au milieu de la presse ; chaque moitie de presse (36 x 18) s'ouvre de 6. */
    private static final int PRESS_X = 104;
    private static final int GEODE_X = 114;
    private static final int GEODE_Y = 66;
    private static final int PRESS_GAP = 6;
    private static final int FUEL_X = 44;
    private static final int FUEL_Y = 118;
    private static final int FUEL_W = 22;

    private static void small(UiGraphics g, String text, float x, float y, int color) {
        g.text(Ui.BODY, text, x, y, 5.5f, color);
    }

    private static String seconds(int ticks) {
        return String.format(Locale.FRANCE, "%.1f SEC.", ticks / 20.0f);
    }

    /** La premiere geode en attente, celle que la presse ecrase. */
    private static ItemStack waiting(MachineMenu menu) {
        for (int slot = GeodeCrusherBlockEntity.SLOT_INPUT;
             slot < GeodeCrusherBlockEntity.SLOT_INPUT + GeodeCrusherBlockEntity.INPUTS; slot++) {
            ItemStack stack = menu.slots.get(slot).getItem();
            if (!stack.isEmpty()) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    private static int waitingCount(MachineMenu menu) {
        int count = 0;
        for (int slot = GeodeCrusherBlockEntity.SLOT_INPUT;
             slot < GeodeCrusherBlockEntity.SLOT_INPUT + GeodeCrusherBlockEntity.INPUTS; slot++) {
            count += menu.slots.get(slot).getItem().getCount();
        }
        return count;
    }

    private static Map<Integer, List<String>> crusherHints() {
        Map<Integer, List<String>> hints = new HashMap<>();
        for (int index = 0; index < GeodeCrusherBlockEntity.INPUTS; index++) {
            hints.put(GeodeCrusherBlockEntity.SLOT_INPUT + index, List.of("Geode fermee",
                    "Elle ressort pre-ouverte", "Une geode en main, clic droit sur la machine"));
        }
        hints.put(GeodeCrusherBlockEntity.SLOT_FUEL, List.of("Pala mixed coal",
                "Charbon mixte de paladium : " + GeodeCrusherBlockEntity.FUEL_PER_COAL + " geodes"));
        for (int index = 0; index < GeodeCrusherBlockEntity.OUTPUTS; index++) {
            hints.put(GeodeCrusherBlockEntity.SLOT_OUTPUT + index, index < GeodeCrusherBlockEntity.BASE_OUTPUTS
                    ? List.of("Sortie", "Les geodes pre-ouvertes")
                    : List.of("Sortie", "Ouverte par le module de stockage"));
        }
        for (CrusherModule module : CrusherModule.values()) {
            hints.put(GeodeCrusherBlockEntity.SLOT_MODULE + module.ordinal(), List.of("Module : " + module.title(),
                    module.label() + " " + module.bonus()));
        }
        return Map.copyOf(hints);
    }

    public static final Design CRUSHER = new Design(Set.of(), (g, menu, mouseX, mouseY) -> {
        g.section(16, 38, "section_resources", "GEODES", 52);
        g.section(16, 104, "section_fuel", "FUEL", 52);
        g.section(76, 38, "section_melt", "CONCASSAGE", 92);
        g.section(176, 38, "section_craft", "SORTIE", 70);
        g.section(176, 104, "section_upgrade", "MODULES", 70);
        // Le fuel : les geodes qui restent avant le prochain charbon.
        int fuel = menu.extra(GeodeCrusherBlockEntity.EXTRA_FUEL);
        float ratio = Math.min(1.0f, fuel / (float) GeodeCrusherBlockEntity.FUEL_PER_COAL);
        g.rect(FUEL_X, FUEL_Y, FUEL_W, 4, 0xFF3D3C46);
        g.rect(FUEL_X, FUEL_Y, Math.round(FUEL_W * ratio), 4, 0xFFFF9A3C);
        g.centered(Ui.PIXEL, String.valueOf(fuel), FUEL_X + FUEL_W / 2.0f, FUEL_Y + 7, 4.5f, fuel > 0 ? Ui.TEXT
                : Ui.MUTED);
        tip(g, mouseX, mouseY, FUEL_X, FUEL_Y - 2, FUEL_W, 16, List.of("Fuel restant", fuel + " geode"
                + (fuel > 1 ? "s" : ""), "Un charbon mixte de paladium : " + GeodeCrusherBlockEntity.FUEL_PER_COAL
                + " geodes"));
        // La presse et la geode en cours.
        float progress = menu.progress();
        float closing = progress > 0.0f ? Math.min(1.0f, progress * 2.0f) : 0.0f;
        int press = Math.round(PRESS_GAP * closing);
        ItemStack geode = waiting(menu);
        if (geode.isEmpty()) {
            g.centered(Ui.PIXEL, "AJOUTEZ LES GEODES", 122, GEODE_Y + 5, 4.5f, Ui.MUTED);
        } else {
            g.item(geode.copyWithCount(1), GEODE_X, GEODE_Y, 16, false);
            if (progress > 0.0f) {
                int stage = Math.min(CRACKS.length - 1, (int) (progress * CRACKS.length));
                g.texture(CRACKS[stage], GEODE_X, GEODE_Y, 16, 16, 16, 16);
            }
        }
        g.texture(PRESS_TOP, PRESS_X, GEODE_Y - PRESS_GAP - 18 + press, 36, 18, 72, 36);
        g.texture(PRESS_BOTTOM, PRESS_X, GEODE_Y + 16 + PRESS_GAP - press, 36, 18, 72, 36);
        int bonus = menu.extra(GeodeCrusherBlockEntity.EXTRA_BONUS);
        small(g, "Vitesse", 80, 108, Ui.MUTED);
        g.right(Ui.BODY, seconds(menu.duration()), 166, 108, 5.5f, menu.duration() < GeodeCrusherBlockEntity.DURATION
                ? Ui.GREEN : Ui.TEXT);
        small(g, "Loot bonus", 80, 117, Ui.MUTED);
        g.right(Ui.BODY, "+" + bonus + " %", 166, 117, 5.5f, bonus > 0 ? Ui.GREEN : Ui.TEXT);
        small(g, "En attente", 80, 126, Ui.MUTED);
        g.right(Ui.BODY, String.valueOf(waitingCount(menu)), 166, 126, 5.5f, Ui.TEXT);
        // Les sorties fermees, sans le module de stockage.
        int outputs = menu.extra(GeodeCrusherBlockEntity.EXTRA_OUTPUTS);
        List<MachineLayout.SlotPos> slots = MachineLayout.GEODE_CRUSHER.slots();
        for (int index = outputs; index < GeodeCrusherBlockEntity.OUTPUTS; index++) {
            int slot = GeodeCrusherBlockEntity.SLOT_OUTPUT + index;
            if (!menu.slots.get(slot).hasItem()) {
                MachineLayout.SlotPos at = slots.get(slot);
                g.rect(at.x(), at.y(), 16, 16, 0xC0101113);
                g.texture(LOCK, at.x() + 3, at.y() + 3, 10, 10, 32, 32, 0xFF5C5B63);
            }
        }
        // Les modules absents, en filigrane.
        for (CrusherModule module : CrusherModule.values()) {
            int slot = GeodeCrusherBlockEntity.SLOT_MODULE + module.ordinal();
            if (!menu.slots.get(slot).hasItem()) {
                MachineLayout.SlotPos at = slots.get(slot);
                g.item(new ItemStack(DoHyFallendor.module(module.ordinal())), at.x(), at.y(), 16, false);
                g.rect(at.x(), at.y(), 16, 16, 0xB0101113);
            }
        }
    }, crusherHints());

    private static void tip(UiGraphics g, int mouseX, int mouseY, int x, int y, int width, int height,
                            List<String> lines) {
        if (mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height) {
            List<Component> components = new ArrayList<>();
            for (int index = 0; index < lines.size(); index++) {
                components.add(Component.literal(lines.get(index)).withColor(index == 0 ? 0xFFFF55 : 0xAAAAAA));
            }
            g.tooltip(components);
        }
    }
}

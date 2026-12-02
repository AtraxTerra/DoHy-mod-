package fr.atraxterra.dohy.client.fallendor;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.ui.Ui;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import fr.atraxterra.dohy.client.ui.screen.MachineKitScreen.Button;
import fr.atraxterra.dohy.client.ui.screen.MachineKitScreen.Design;
import fr.atraxterra.dohy.fallendor.GeodeCrackerBlockEntity;
import fr.atraxterra.dohy.fallendor.GeodeItem;
import fr.atraxterra.dohy.palamod.machine.MachineLayout;
import fr.atraxterra.dohy.palamod.machine.MachineMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Les ecrans des machines de Fallendor, au style des machines de Paladium.
 *
 * <p>Le broyeur de geodes reprend l'ecran de la V13 ({@code UIJobsMinerGeodeCracker}) : la geode
 * entre les deux machoires d'un etau ({@code vise.png} du jar, la gauche en miroir), le bouton
 * « Resserrer », et ses quatre lignes d'etat. Pendant le broyage, l'etau se referme, tremble, et la
 * geode se fissure (les etapes de casse du jeu, par-dessus l'objet).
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

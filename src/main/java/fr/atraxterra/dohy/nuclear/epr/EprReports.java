package fr.atraxterra.dohy.nuclear.epr;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Ce que le joueur lit du reacteur EPR : un clic droit, la main vide, sur n'importe quelle partie. */
public final class EprReports {

    private EprReports() {
    }

    /** L'etat du reacteur, en quelques lignes. */
    public static List<Component> status(EprBlockEntity reactor) {
        EprCore core = reactor.core();
        List<Component> lines = new ArrayList<>();
        ChatFormatting color = switch (core.mode()) {
            case MARCHE -> ChatFormatting.GREEN;
            case AU -> ChatFormatting.RED;
            default -> ChatFormatting.GOLD;
        };
        String head = switch (core.mode()) {
            case MARCHE -> core.stopBank() > 0.0d ? "demarrage (grappes d'arret)" : "en marche";
            case AU -> "ARRET D'URGENCE : " + core.trip().label;
            default -> core.stopBank() < 0.999d || core.pilot() < 0.999d ? "arret en cours" : "a l'arret";
        };
        lines.add(Component.literal("Reacteur EPR : " + head).withStyle(color));
        lines.add(Component.literal(String.format(Locale.FRANCE,
                "Puissance %.1f %% (consigne %.0f %%, plafond %.0f %%), ",
                core.power() * 100.0d, core.target() * 100.0d, core.ceiling() * 100.0d)
                + big(core.heat()) + " TU/t dont " + big(core.decayHeat()) + " de chaleur residuelle")
                .withStyle(ChatFormatting.AQUA));
        lines.add(Component.literal(String.format(Locale.FRANCE,
                "Primaire : %.1f degres (froide %.1f, chaude %.1f), %.1f bar ; combustible %.0f degres",
                core.tAvg(), core.tCold(), core.tHot(), core.pressure(), core.tFuel())).withStyle(ChatFormatting.GRAY));
        lines.add(Component.literal(String.format(Locale.FRANCE,
                "Grappes : arret %.0f %%, pilotage %.0f %% inserees ; bore %.0f ppm (reserve %.0f) ; xenon %.0f pcm",
                core.stopBank() * 100.0d, core.pilot() * 100.0d, core.boron(), core.reserve(), -core.xenonPcm()))
                .withStyle(ChatFormatting.GRAY));
        String period = Double.isInfinite(core.period()) ? "stable"
                : String.format(Locale.FRANCE, "periode %.0f s", core.period());
        lines.add(Component.literal(String.format(Locale.FRANCE,
                "Coeur : %d assemblages sur %d, epuisement moyen %.1f %%, %d epuise(s) ; reactivite %+.0f pcm, ",
                core.loaded(), EprCore.CORE, core.averageBurnup() * 100.0d, core.spent(), core.reactivity()) + period)
                .withStyle(ChatFormatting.GRAY));
        lines.add(Component.literal(String.format(Locale.FRANCE, "Generateurs de vapeur : eau %.0f %% (",
                reactor.sgLevel() * 100.0d) + big(reactor.water()) + " mB) ; vapeur dense " + big(reactor.steam())
                + " mB en reserve, " + big(core.removed() / EprBlockEntity.HEAT_PER_MB * EprBlockEntity.STEAM_PER_MB)
                + " mB/t" + (reactor.vented() > 0.0d ? " ; SOUPAPES OUVERTES, la vapeur part a l'air" : ""))
                .withStyle(reactor.vented() > 0.0d || reactor.sgLevel() < 0.3d ? ChatFormatting.GOLD
                        : ChatFormatting.GRAY));
        lines.add(Component.literal("Cases : " + count(reactor.getItem(EprBlockEntity.SLOT_FUEL), "assemblage neuf",
                "assemblages neufs") + ", " + count(reactor.getItem(EprBlockEntity.SLOT_BORON), "bore", "bore") + ", "
                + count(reactor.getItem(EprBlockEntity.SLOT_SPENT), "assemblage sorti", "assemblages sortis")
                + (core.canRefuel() ? " ; cuve ouverte : rechargement" : "")).withStyle(ChatFormatting.DARK_GRAY));
        if (core.waitingForBoron()) {
            lines.add(Component.literal("En attente de bore : la marge d'arret l'exige. Donnez-lui de la poudre ou des"
                    + " lingots de bore de NTM.").withStyle(ChatFormatting.RED));
        }
        if (core.mode() == EprCore.Mode.ARRET && core.loaded() == 0) {
            lines.add(Component.literal("Cuve vide : chargez des assemblages de REP de NTM (pwr_fuel), puis accroupi,"
                    + " clic droit pour demarrer.").withStyle(ChatFormatting.YELLOW));
        }
        return lines;
    }

    private static String count(ItemStack stack, String one, String many) {
        int n = stack.getCount();
        return n == 0 ? "pas de " + one : n + " " + (n > 1 ? many : one);
    }

    /** Un grand nombre, ses milliers separes d'une espace : « 459 000 ». */
    static String big(double value) {
        long v = Math.round(value);
        String digits = Long.toString(Math.abs(v));
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < digits.length(); i++) {
            if (i > 0 && (digits.length() - i) % 3 == 0) {
                out.append(' ');
            }
            out.append(digits.charAt(i));
        }
        return (v < 0 ? "-" : "") + out;
    }
}

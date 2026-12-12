package fr.atraxterra.dohy.nuclear.epr;

import java.util.Arrays;

/**
 * Test du coeur de l'EPR et de ses grappes, sans Minecraft.
 *
 * <p>{@link EprCore} est de la physique pure : il se compile et se lance seul. Deux choses a tenir.
 * La conduite automatique ne doit pas bouger : ses nombres de reference ont ete releves le 2026-12-10
 * sur le coeur d'avant les grappes une par une (ils etaient alors egaux au bit pres ; la tolerance
 * d'un millionieme laisse sa place a une autre machine). Et le pilotage manuel doit rester jouable :
 * un operateur prudent atteint la pleine puissance, une grappe desalignee deforme la carte, les
 * protections arretent une maladresse.
 *
 * <pre>
 *   javac -d /tmp/epr src/main/java/fr/atraxterra/dohy/nuclear/epr/{EprCore,EprFuel,EprRods,EprShapes,
 *       EprConsoleState}.java tools/EprCoreTest.java
 *   java -cp /tmp/epr fr.atraxterra.dohy.nuclear.epr.EprCoreTest
 * </pre>
 */
public final class EprCoreTest {

    private static int failures;
    private static double water;

    private EprCoreTest() {
    }

    /** L'eau alimentaire toujours la, une turbine qui prend toute la vapeur. */
    private static void run(EprCore c, double seconds) {
        long ticks = Math.round(seconds / 0.05d);
        for (long i = 0; i < ticks; i++) {
            double q = c.tick(water / 4_000_000.0d, water * 220.0d);
            water = Math.min(4_000_000.0d, water - q / 220.0d + 3000.0d);
        }
    }

    private static void check(String what, boolean ok) {
        if (!ok) {
            failures++;
            System.out.println("ECHEC : " + what);
        }
    }

    /** Un coeur charge comme le fait la salle de commande : on bore tant que la marge manque. */
    private static EprCore core(int count, EprFuel... mix) {
        EprCore c = new EprCore();
        c.addReserve(12000);
        for (int i = 0; i < count; i++) {
            int guard = 0;
            while (!c.load(mix[i % mix.length]) && guard++ < 200000) {
                c.borate(10.0d);
            }
        }
        water = 4_000_000.0d;
        return c;
    }

    private static void all(EprCore c, boolean pilots, double insertion) {
        for (int k = 0; k < EprRods.COUNT; k++) {
            if (EprRods.pilot(k) == pilots) {
                c.demand(k, insertion);
            }
        }
    }

    private static EprCore copy(EprCore from) {
        EprCore to = new EprCore();
        to.loadAssemblies(from.saveTypes(), from.saveBurnup());
        to.loadState(from.saveState());
        to.loadRods(from.saveRods());
        return to;
    }

    // -- La conduite automatique : les nombres d'avant ------------------------------------------------

    /** La puissance, le bore, le pilotage, l'arret, la temperature moyenne, le xenon, l'usure moyenne. */
    private static final double[][] REFERENCE = {
        {0.99947908718316950, 1538.3000000000780, 0.14151005625709767, 0.0, 307.33923083712250,
            39.852149675350240, 0.0015847941286757363},
        {0.99775977377548870, 1505.8000000000780, 0.13172120202282447, 0.0, 307.46516252681073,
            245.14078300858674, 0.0061486589478282850},
        {0.49701817364276430, 1505.8000000000780, 0.30947632475739806, 0.0, 299.82627092200310,
            377.61607251982180, 0.0073844382737351420},
        {1.0000000000000000e-05, 1505.8000000000780, 1.0, 1.0, 292.21133431660513, 520.23949237383850,
            0.0074147519863672120},
        {0.49789772868270590, 1494.8000000000743, 0.14603619987420544, 0.0, 299.80063593366276,
            775.38758218703210, 0.010147817759245737},
        {0.0034815901806318304, 1494.8000000000743, 1.0, 1.0, 292.47104319916946, 789.90656395048870,
            0.010152067985611931},
        {0.81529929259585440, 994.65000000008880, 0.10009113946484427, 0.0, 304.68239154177354,
            453.69958094960990, 0.010435847022367061},
    };

    private static void same(int row, String tag, EprCore c) {
        double[] now = {c.power(), c.boron(), c.pilot(), c.stopBank(), c.tAvg(), c.xenonPcm(), c.averageBurnup()};
        String[] names = {"puissance", "bore", "pilotage", "arret", "temperature", "xenon", "usure"};
        for (int i = 0; i < now.length; i++) {
            double want = REFERENCE[row][i];
            if (Math.abs(now[i] - want) > 1.0e-6d * Math.max(1.0e-3d, Math.abs(want))) {
                failures++;
                System.out.println("ECHEC : automatique, " + tag + " : " + names[i] + " " + now[i] + " au lieu de "
                        + want);
            }
        }
        check(tag + " : grappes alignees en automatique", c.rodsAligned() && !c.manual());
    }

    private static void automatic() {
        EprCore c = core(241, EprFuel.MEU);
        c.start();
        run(c, 600);
        same(0, "demarrage, 10 min", c);
        run(c, 600);
        same(1, "pleine puissance, 20 min", c);
        c.setSetpoint(0.5d);
        run(c, 300);
        same(2, "consigne 50 %", c);
        c.stop();
        run(c, 300);
        same(3, "arret normal", c);
        c.start();
        run(c, 900);
        same(4, "redemarrage sous xenon", c);
        c.scram(EprCore.Trip.MANUEL);
        run(c, 30);
        same(5, "arret d'urgence", c);
        c = core(150, EprFuel.MEU, EprFuel.MOX, EprFuel.HEU235, EprFuel.MEP, EprFuel.MEU, EprFuel.HES326);
        c.start();
        run(c, 1800);
        same(6, "coeur partiel et mixte, 30 min", c);
    }

    // -- Les grappes ---------------------------------------------------------------------------------

    private static void rods() {
        int pilots = 0;
        int[] groups = new int[EprRods.GROUPS];
        EprCore probe = new EprCore();
        for (int k = 0; k < EprRods.COUNT; k++) {
            pilots += EprRods.pilot(k) ? 1 : 0;
            groups[probe.group(k)]++;
            check("la grappe " + k + " est sur son assemblage", EprRods.rodAt(EprRods.assemblyOf(k)) == k);
        }
        check("89 grappes, 36 de pilotage", EprRods.COUNT == 89 && pilots == EprRods.PILOT_COUNT && pilots == 36);
        check("groupes 17, 16, 20, 16, 20", Arrays.equals(groups, new int[] {17, 16, 20, 16, 20}));
        check("le centre du coeur porte une grappe d'arret", EprRods.rodAt(EprRods.assembly(8, 8)) >= 0
                && !EprRods.pilot(EprRods.rodAt(EprRods.assembly(8, 8))));
        check("les coins de la carte sont hors du coeur", EprRods.assembly(0, 0) == -1
                && EprRods.assembly(0, 5) == 0 && EprRods.assembly(16, 11) == EprCore.CORE - 1);
    }

    // -- Le pilotage manuel --------------------------------------------------------------------------

    private static void manual() {
        EprCore c = core(241, EprFuel.MEU);
        check("demande refusee a l'arret", !c.demand(0, 0.0d));
        c.setManual(true);
        check("demande refusee a l'arret, meme en manuel", !c.demand(0, 0.0d));
        check("demarrage", c.start());
        run(c, 60);
        check("en manuel, rien ne bouge seul", c.stopBank() == 1.0d && c.pilot() == 1.0d && c.power() < 1.0e-4d
                && Math.abs(c.boron() - c.boronTarget()) < 1.0e-9d);
        // les grappes d'arret sortent en 50 s, le pilotage se place a 30 %
        all(c, false, 0.0d);
        run(c, 25);
        check("grappes d'arret a mi-course apres 25 s", Math.abs(c.stopBank() - 0.5d) < 0.01d);
        run(c, 30);
        check("grappes d'arret sorties", c.stopBank() == 0.0d);
        all(c, true, 0.30d);
        run(c, 40);
        check("pilotage a 30 %, aligne", Math.abs(c.pilot() - 0.30d) < 1.0e-9d && c.rodsAligned());
        // la dilution jusqu'a une periode stable, puis la montee par paliers
        double want = c.boron() + (c.reactivity() - 60.0d) / EprCore.BORON_WORTH;
        c.setBoronTarget(want);
        run(c, Math.abs(c.boron() - want) / 10.0d + 5.0d);
        check("le bore a suivi sa cible", Math.abs(c.boron() - want) < 0.01d);
        check("surcritique, periode longue", c.reactivity() > 20.0d && c.reactivity() < 120.0d && c.period() > 30.0d);
        run(c, 600);
        for (int step = 0; step < 600 && c.power() < 0.95d && c.mode() == EprCore.Mode.MARCHE; step++) {
            if (c.period() > 60.0d) {
                c.setBoronTarget(c.boron() - 4.0d);
            }
            run(c, 10);
        }
        for (int i = 0; i < 60 && c.mode() == EprCore.Mode.MARCHE; i++) {
            if (c.power() < 0.95d) {
                c.setBoronTarget(c.boron() - 3.0d);
            }
            run(c, 10);
        }
        check("un operateur prudent tient la pleine puissance a la main", c.mode() == EprCore.Mode.MARCHE
                && c.power() > 0.85d && c.power() < 1.09d);

        // une grappe desalignee : l'ombre sur son assemblage et ses voisins
        int centre = EprRods.rodAt(EprRods.assembly(8, 8));
        int assembly = EprRods.assemblyOf(centre);
        double flat = c.assemblyPower(assembly);
        check("grappes alignees : la carte est plate", c.rodsAligned()
                && Math.abs(c.assemblyPower(0) - flat) < 1.0e-6d * flat);
        c.demand(centre, 1.0d);
        run(c, 60);
        double ratio = c.assemblyPower(assembly) / c.assemblyPower(0);
        check("la grappe du centre en bas : son assemblage a la moitie", !c.rodsAligned() && ratio > 0.45d
                && ratio < 0.6d);
        check("ses voisins un peu moins que les autres", c.assemblyPower(assembly + 1) < c.assemblyPower(0));
        c.demand(centre, 0.0d);
        run(c, 60);
        check("realignee, la carte redevient plate", c.rodsAligned()
                && Math.abs(c.assemblyPower(assembly) - c.assemblyPower(0)) < 1.0e-3d * flat);

        // une seule grappe de pilotage sortie, les autres enfoncees : le point chaud
        EprCore hot = copy(c);
        int lone = EprRods.rodAt(EprRods.assembly(7, 7));
        all(hot, true, 0.9d);
        hot.demand(lone, 0.0d);
        hot.setBoronTarget(hot.boron() - 2500.0d * (EprCore.sCurve(0.9d) - EprCore.sCurve(0.30d)) / 9.0d);
        run(hot, 120);
        check("point chaud sous la grappe seule, ou arret d'urgence", hot.mode() == EprCore.Mode.AU
                || hot.assemblyPower(EprRods.assemblyOf(lone)) > 1.3d * hot.power() * EprCore.P_NOM / EprCore.CORE);

        // l'arret d'urgence
        c.scram(EprCore.Trip.MANUEL);
        run(c, 1.0d);
        check("pas de rearmement tant que les grappes tombent", !c.rearm());
        run(c, 2.0d);
        check("toutes les grappes en bas en deux secondes", c.rodsIn() && c.stopBank() == 1.0d && c.pilot() == 1.0d);
        check("les demandes sont effacees", c.rodDemand(0) == 1.0d && c.rodDemand(40) == 1.0d);
        check("rearmement, toujours en manuel", c.rearm() && c.manual());

        // du manuel a l'automatique, en marche, grappes en desordre
        EprCore back = core(241, EprFuel.MEU);
        back.setManual(true);
        back.start();
        all(back, false, 0.0d);
        run(back, 55);
        for (int k = 0; k < EprRods.COUNT; k++) {
            if (EprRods.pilot(k)) {
                back.demand(k, (k % 3) * 0.3d + 0.2d);
            }
        }
        run(back, 60);
        check("pilotage en desordre", !back.rodsAligned());
        back.setManual(false);
        run(back, 60);
        check("la regulation a realigne les grappes", back.rodsAligned());
        run(back, 1500);
        check("pleine puissance en automatique", back.mode() == EprCore.Mode.MARCHE && back.power() > 0.99d);

        // tout sortir d'un coup, bore bas : la protection
        EprCore rash = core(241, EprFuel.MEU);
        rash.setManual(true);
        rash.start();
        rash.setBoronTarget(600.0d);
        run(rash, 200);
        all(rash, false, 0.0d);
        all(rash, true, 0.0d);
        run(rash, 60);
        check("tout sortir, bore bas : la protection arrete, sans dommage", rash.mode() == EprCore.Mode.AU
                && rash.damage() == 0.0d && rash.melt() == EprCore.Melt.NONE);
    }

    // -- La sauvegarde, l'etat du pupitre --------------------------------------------------------------

    private static void saving() {
        EprCore c = core(241, EprFuel.MEU);
        c.setManual(true);
        c.start();
        all(c, false, 0.0d);
        run(c, 55);
        c.demand(3, 0.25d);
        c.demand(50, 0.6d);
        c.setGroup(3, EprRods.VIOLET);
        run(c, 20);
        EprCore read = copy(c);
        check("relu : manuel, grappes, groupe, cible de bore", read.manual()
                && Math.abs(read.rod(3) - c.rod(3)) < 1.0e-6d && Math.abs(read.rodDemand(50) - 0.6d) < 1.0e-6d
                && read.group(3) == EprRods.VIOLET && Math.abs(read.boronTarget() - c.boronTarget()) < 1.0e-9d);
        // une sauvegarde d'avant le pupitre : 28 nombres, pas de grappes
        EprCore auto = core(241, EprFuel.MEU);
        auto.start();
        run(auto, 900);
        double[] old = Arrays.copyOf(auto.saveState(), 28);
        old[0] = 2;
        EprCore loaded = new EprCore();
        loaded.loadAssemblies(auto.saveTypes(), auto.saveBurnup());
        loaded.loadState(old);
        check("version 2 : automatique, chaque famille d'un bloc", !loaded.manual() && loaded.rodsAligned()
                && loaded.rod(0) == auto.stopBank()
                && loaded.rod(EprRods.rodAt(EprRods.assembly(7, 7))) == auto.pilot());
        EprCore now = copy(auto);
        water = 4_000_000.0d;
        run(now, 120);
        water = 4_000_000.0d;
        run(loaded, 120);
        check("version 2 : la meme suite que la version 3", Math.abs(loaded.power() - now.power()) < 1.0e-9d
                && Math.abs(loaded.boron() - now.boron()) < 1.0e-9d);

        // l'etat du pupitre : ce qu'on y ecrit s'y relit
        EprConsoleState state = new EprConsoleState();
        state.write(c);
        boolean[] cells = new boolean[EprCore.CORE];
        cells[7] = true;
        cells[240] = true;
        state.writeScreen(4, EprConsoleState.KIND_RODS, cells);
        EprConsoleState again = new EprConsoleState(state.bytes().clone());
        check("etat du pupitre : grappes et mesures", again.linked() && again.manual()
                && Math.abs(again.rod(3) - c.rod(3)) < 0.003d && again.group(3) == EprRods.VIOLET
                && again.mode() == c.mode() && Math.abs(again.boron() - c.boron()) <= 0.5d
                && again.fuelType(0) == EprFuel.MEU.ordinal() && again.flag(EprConsoleState.FLAG_SKEWED));
        check("etat du pupitre : un ecran et ses assemblages", again.screenKind(4) == EprConsoleState.KIND_RODS
                && again.screenCell(4, 7) && again.screenCell(4, 240) && !again.screenCell(4, 8)
                && !again.screenCell(3, 7));
        boolean[] back = EprConsoleState.unpack(EprConsoleState.pack(cells));
        check("un choix d'assemblages fait l'aller et retour", Arrays.equals(back, cells));
        check("un etat d'une autre taille est vide", !new EprConsoleState(new byte[5]).linked());
    }

    public static void main(String[] args) {
        rods();
        automatic();
        manual();
        saving();
        if (failures > 0) {
            System.out.println(failures + " echec(s)");
            System.exit(1);
        }
        System.out.println("coeur de l'EPR : conduite automatique inchangee, pilotage manuel et grappes en ordre");
    }
}

package fr.atraxterra.dohy.fallendor;

import fr.atraxterra.dohy.fallendor.CaveShape.Cell;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;

/**
 * Verifie la forme des grottes de Fallendor hors du jeu ({@code tools/check_caves.sh}) : aucune fuite
 * d'eau ou de lave, aucune position piege (on revient toujours a l'arrivee), toutes les arrivees et
 * tous les murs atteints, les murs de fin en place. Avec {@code img DOSSIER}, des vues de dessus et
 * des coupes.
 */
public final class CaveCheck {

    static int X0, X1, Z0, Z1, NX, NZ;
    static final int NY = 256;
    static byte[] grid;
    static CaveShape shape;

    static int idx(int x, int y, int z) {
        return ((x - X0) * NZ + (z - Z0)) * NY + y;
    }

    static byte at(int x, int y, int z) {
        if (x < X0 || x > X1 || z < Z0 || z > Z1 || y < 0 || y >= NY) {
            return Cell.AIR;
        }
        return grid[idx(x, y, z)];
    }

    static boolean solid(byte b) {
        int kind = b & Cell.KIND;
        return kind == Cell.ROCK || kind == Cell.FLOOR || kind == Cell.FORM || kind == Cell.LIGHT
                || kind == Cell.WALL || kind == Cell.SPIKE || kind == Cell.DRIP;
    }

    static boolean water(byte b) {
        return b == Cell.WATER;
    }

    static boolean passable(byte b) {
        return b == Cell.AIR || b == Cell.WATER;
    }

    static void build(int slot, int walls) {
        shape = CaveShape.of(slot);
        X0 = shape.minX();
        X1 = shape.maxX();
        Z0 = shape.minZ(0);
        Z1 = shape.maxZ(Stratum.COUNT - 1);
        NX = X1 - X0 + 1;
        NZ = Z1 - Z0 + 1;
        grid = new byte[NX * NZ * NY];
        byte[] out = new byte[200];
        for (int k = 0; k < Stratum.COUNT; k++) {
            int low = shape.minY(k);
            int length = shape.maxY(k) - low + 1;
            for (int x = shape.minX(); x <= shape.maxX(); x++) {
                for (int z = shape.minZ(k); z <= shape.maxZ(k); z++) {
                    shape.column(k, x, z, walls, out);
                    for (int i = 0; i < length; i++) {
                        grid[idx(x, low + i, z)] = out[i];
                    }
                }
            }
        }
        for (int t = 0; t < Stratum.COUNT - 1; t++) {
            int low = shape.tubeLow(t);
            int length = shape.tubeHigh(t) - low + 1;
            for (int x = shape.cx - CaveShape.SHEATH; x <= shape.cx + CaveShape.SHEATH; x++) {
                for (int z = shape.maxZ(t) + 1; z < shape.minZ(t + 1); z++) {
                    shape.tube(t, x, z, walls, out);
                    for (int i = 0; i < length; i++) {
                        grid[idx(x, low + i, z)] = out[i];
                    }
                }
            }
        }
    }

    /** Aucune case de liquide n'a d'air sec a cote ni dessous (et l'eau ne touche jamais la lave). */
    static int containment(List<String> report) {
        int leaks = 0;
        int[][] around = {{1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}, {0, -1, 0}};
        for (int x = X0; x <= X1; x++) {
            for (int z = Z0; z <= Z1; z++) {
                for (int y = 1; y < NY - 1; y++) {
                    byte b = grid[idx(x, y, z)];
                    if (b != Cell.WATER && b != Cell.LAVA) {
                        continue;
                    }
                    for (int[] d : around) {
                        byte n = at(x + d[0], y + d[1], z + d[2]);
                        boolean bad = n == Cell.AIR || b == Cell.WATER && n == Cell.LAVA
                                || b == Cell.LAVA && (n & Cell.WET) != 0;
                        if (bad) {
                            if (leaks++ < 12) {
                                report.add("leak " + (b == Cell.LAVA ? "lava" : "water") + " at " + x + "," + y + ","
                                        + z + " -> " + (x + d[0]) + "," + (y + d[1]) + "," + (z + d[2]) + " kind " + n
                                        + " stratum " + shape.stratumAt(x, z));
                            }
                        }
                    }
                }
            }
        }
        return leaks;
    }

    static boolean valid(int x, int y, int z) {
        if (y < 1 || y >= NY - 2) {
            return false;
        }
        byte feet = at(x, y, z);
        byte head = at(x, y + 1, z);
        if (!passable(feet) || !passable(head)) {
            return false;
        }
        return solid(at(x, y - 1, z)) || water(feet);
    }

    static int pos(int x, int y, int z) {
        return idx(x, y, z);
    }

    static int px(int p) {
        return p / NY / NZ + X0;
    }

    static int pz(int p) {
        return p / NY % NZ + Z0;
    }

    static int py(int p) {
        return p % NY;
    }

    interface Edge {
        void accept(int to, boolean symmetric);
    }

    static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    static void moves(int p, Edge edge) {
        int x = px(p);
        int y = py(p);
        int z = pz(p);
        boolean wetFeet = water(at(x, y, z));
        for (int[] d : DIRS) {
            int nx = x + d[0];
            int nz = z + d[1];
            if (passable(at(nx, y, nz)) && passable(at(nx, y + 1, nz))) {
                if (valid(nx, y, nz)) {
                    edge.accept(pos(nx, y, nz), true);
                } else {
                    // on marche dans le vide : on tombe
                    int fy = y - 1;
                    while (fy > 0 && passable(at(nx, fy, nz)) && !valid(nx, fy, nz)) {
                        fy--;
                    }
                    if (fy > 0 && valid(nx, fy, nz)) {
                        edge.accept(pos(nx, fy, nz), y - fy <= 1);
                    }
                }
            }
            if (valid(nx, y + 1, nz) && passable(at(x, y + 2, z))) {
                edge.accept(pos(nx, y + 1, nz), true);
            }
        }
        if (wetFeet) {
            if (valid(x, y + 1, z)) {
                edge.accept(pos(x, y + 1, z), true);
            }
            if (valid(x, y - 1, z) && water(at(x, y - 1, z))) {
                edge.accept(pos(x, y - 1, z), true);
            }
        }
    }

    /** Ce qu'on atteint (chutes comprises), puis ce dont on revient : aucune position ne doit pieger. */
    static void walk(List<String> report) {
        net.minecraft.core.BlockPos a = shape.arrival(0);
        int start = pos(a.getX(), a.getY(), a.getZ());
        if (!valid(a.getX(), a.getY(), a.getZ())) {
            report.add("ARRIVAL 0 NOT VALID " + a);
        }
        BitSet seen = new BitSet();
        int[] queue = new int[4_000_000];
        int head = 0;
        int tail = 0;
        queue[tail++] = start;
        seen.set(start);
        List<int[]> falls = new ArrayList<>();
        while (head < tail) {
            int p = queue[head++];
            final int from = p;
            int[] t = {tail};
            moves(p, (to, symmetric) -> {
                if (!symmetric) {
                    falls.add(new int[] {from, to});
                }
                if (!seen.get(to)) {
                    seen.set(to);
                    queue[t[0]++] = to;
                }
            });
            tail = t[0];
        }
        int total = tail;
        report.add("reachable positions: " + total + ", one-way falls: " + falls.size());
        // les composantes en marche reversible
        Map<Integer, Integer> comp = new HashMap<>();
        int comps = 0;
        int[] q2 = new int[total];
        for (int i = 0; i < total; i++) {
            int s = queue[i];
            if (comp.containsKey(s)) {
                continue;
            }
            int c = comps++;
            int h = 0;
            int tl = 0;
            q2[tl++] = s;
            comp.put(s, c);
            while (h < tl) {
                int p = q2[h++];
                int[] tt = {tl};
                moves(p, (to, symmetric) -> {
                    if (symmetric && !comp.containsKey(to)) {
                        comp.put(to, c);
                        q2[tt[0]++] = to;
                    }
                });
                tl = tt[0];
            }
        }
        // le graphe des chutes entre composantes, a l'envers
        Map<Integer, List<Integer>> reverse = new HashMap<>();
        for (int[] f : falls) {
            int ca = comp.get(f[0]);
            int cb = comp.get(f[1]);
            if (ca != cb) {
                reverse.computeIfAbsent(cb, key -> new ArrayList<>()).add(ca);
            }
        }
        // une composante est sure si l'on en revient a celle du depart, a pied ou en tombant
        BitSet safe = new BitSet();
        ArrayDeque<Integer> cq = new ArrayDeque<>();
        int startComp = comp.get(start);
        safe.set(startComp);
        cq.add(startComp);
        while (!cq.isEmpty()) {
            int c = cq.poll();
            for (int pred : reverse.getOrDefault(c, List.of())) {
                if (!safe.get(pred)) {
                    safe.set(pred);
                    cq.add(pred);
                }
            }
        }
        int traps = 0;
        Map<Integer, Integer> trapComps = new HashMap<>();
        for (int i = 0; i < total; i++) {
            int p = queue[i];
            int c = comp.get(p);
            if (!safe.get(c)) {
                traps++;
                trapComps.merge(c, 1, Integer::sum);
                if (trapComps.get(c) == 1 && trapComps.size() <= 15) {
                    report.add("  trap comp " + c + " at " + px(p) + "," + py(p) + "," + pz(p) + " stratum "
                            + shape.stratumAt(px(p), pz(p)));
                }
            }
        }
        report.add("components: " + comps + ", trapped positions: " + traps + " in " + trapComps.size()
                + " components");
        // les arrivees et les murs
        for (int k = 0; k < Stratum.COUNT; k++) {
            net.minecraft.core.BlockPos ar = shape.arrival(k);
            int p = pos(ar.getX(), ar.getY(), ar.getZ());
            report.add("arrival " + k + " " + ar + " valid=" + valid(ar.getX(), ar.getY(), ar.getZ()) + " reached="
                    + seen.get(p) + " safe=" + (seen.get(p) && safe.get(comp.get(p))));
            if (k < Stratum.COUNT - 1) {
                int wz = shape.wallZ(k);
                int f = shape.tunnelFloor(k, wz);
                int w = pos(shape.cx, f, wz);
                report.add("  wall " + k + " z=" + wz + " floor=" + f + " reached=" + seen.get(w));
            }
        }
        // les colonnes que le parcours de CaveShape dit atteintes le sont aussi ici (sauf la lave)
        int checked = 0;
        int missed = 0;
        for (int k = 0; k < Stratum.COUNT; k++) {
            int miss = 0;
            int ok = 0;
            for (int x = shape.minX(); x <= shape.maxX(); x++) {
                for (int z = shape.minZ(k); z <= shape.maxZ(k); z++) {
                    CaveShape.Col col = shape.probe(k, x, z);
                    if (col.type != CaveShape.OPEN || !col.reach) {
                        continue;
                    }
                    checked++;
                    int y = col.floor + col.spike;
                    boolean found = false;
                    int topY = col.fluid != CaveShape.NONE ? Math.max(y, col.fluid) : y;
                    for (int yy = y; yy <= topY + 1 && !found; yy++) {
                        int p = pos(x, yy, z);
                        found = seen.get(p);
                    }
                    if (!found) {
                        missed++;
                        if (miss++ < 4) {
                            report.add("  survey-reach but not walked: k" + k + " " + x + "," + y + "," + z
                                    + " lake=" + col.lake + " fluid=" + col.fluid);
                        }
                    } else {
                        ok++;
                    }
                }
            }
            report.add("stratum " + k + ": survey-reachable columns walked " + ok + ", missed " + miss);
        }
        report.add("survey consistency: " + checked + " checked, " + missed + " missed");
    }

    static void stats(List<String> report) {
        for (int k = 0; k < Stratum.COUNT; k++) {
            int open = 0;
            int reach = 0;
            int lake = 0;
            int raised = 0;
            int solidCore = 0;
            int arch = 0;
            int alcove = 0;
            int sealed = 0;
            int lights = 0;
            int sealedCount = 0;
            for (int x = shape.minX(); x <= shape.maxX(); x++) {
                for (int z = shape.minZ(k); z <= shape.maxZ(k); z++) {
                    CaveShape.Col col = shape.probe(k, x, z);
                    if (col.type == CaveShape.SOLID && col.core) {
                        solidCore++;
                    }
                    if (col.type == CaveShape.SOLID && !col.core && shape.outline(k, x, z) <= 0
                            && Math.abs(x - shape.cx) > CaveShape.SHEATH) {
                        sealedCount++;
                    }
                    if (col.type != CaveShape.OPEN) {
                        continue;
                    }
                    open++;
                    if (col.reach) {
                        reach++;
                    }
                    if (col.lake) {
                        lake++;
                    }
                    if (col.raised) {
                        raised++;
                    }
                    if (col.archLow != CaveShape.NONE) {
                        arch++;
                    }
                    if (col.alcove) {
                        alcove++;
                    }
                    if (col.floorLight) {
                        lights++;
                    }
                }
            }
            report.add(String.format("stratum %d: open %d, reach %d (%.1f%%), lake %d, raised %d, cores %d, arch %d,"
                            + " alcove %d, floor lights %d, sealed %d", k, open, reach, 100.0 * reach / open, lake,
                    raised, solidCore, arch, alcove, lights, sealedCount));
        }
        for (int t = 0; t < Stratum.COUNT - 1; t++) {
            StringBuilder b = new StringBuilder("tunnel " + t + ": ");
            int prev = shape.tunnelFloor(t, shape.tunnelStart(t) - 3);
            int maxStep = 0;
            for (int z = shape.tunnelStart(t) - 2; z <= shape.tunnelEnd(t) + 3; z++) {
                int f = shape.tunnelFloor(t, z);
                maxStep = Math.max(maxStep, Math.abs(f - prev));
                prev = f;
            }
            b.append("start ").append(shape.tunnelStart(t)).append(" end ").append(shape.tunnelEnd(t)).append(" wall ")
                    .append(shape.wallZ(t)).append(" crest ").append(shape.tunnelFloor(t, shape.wallZ(t)))
                    .append(" from ").append(shape.tunnelFloor(t, shape.tunnelStart(t) - 1)).append(" to ")
                    .append(shape.tunnelFloor(t, shape.tunnelEnd(t) + 1)).append(" max step ").append(maxStep);
            report.add(b.toString());
        }
        report.add("water level " + shape.waterLevel());
    }

    // -- les images ---------------------------------------------------------------------------

    static int rgb(int r, int g, int b) {
        return Math.clamp(r, 0, 255) << 16 | Math.clamp(g, 0, 255) << 8 | Math.clamp(b, 0, 255);
    }

    static int color(byte b, int y) {
        int kind = b & Cell.KIND;
        boolean wet = (b & Cell.WET) != 0;
        return switch (kind) {
            case Cell.ROCK -> rgb(90, 90, 96);
            case Cell.FLOOR -> rgb(120, 170, 90);
            case Cell.FORM -> rgb(150, 135, 110);
            case Cell.LAVA -> rgb(240, 90, 20);
            case Cell.LIGHT -> rgb(255, 240, 120);
            case Cell.WALL -> rgb(200, 40, 200);
            case Cell.SPIKE, Cell.DRIP -> rgb(220, 200, 160);
            default -> wet ? rgb(40, 90, 200) : rgb(12, 12, 16);
        };
    }

    static void top(int k, String file) throws Exception {
        int w = shape.maxX() - shape.minX() + 1;
        int h = shape.maxZ(k) - shape.minZ(k) + 1;
        int s = 4;
        BufferedImage img = new BufferedImage(w * s, h * s, BufferedImage.TYPE_INT_RGB);
        int base = shape.base(k);
        for (int x = shape.minX(); x <= shape.maxX(); x++) {
            for (int z = shape.minZ(k); z <= shape.maxZ(k); z++) {
                CaveShape.Col col = shape.probe(k, x, z);
                int c;
                if (col.type == CaveShape.EMPTY) {
                    c = rgb(0, 0, 0);
                } else if (col.type == CaveShape.SOLID) {
                    c = col.core ? rgb(130, 110, 90) : rgb(60, 60, 66);
                } else {
                    double t = (col.floor - (base - 8)) / 30.0;
                    int g = (int) (80 + 150 * t);
                    c = rgb(g / 2, g, g / 3);
                    if (col.lake) {
                        c = col.lava ? rgb(240, 80, 20) : rgb(40, 100, 220);
                    } else if (col.fluid != CaveShape.NONE) {
                        c = rgb(30, (int) (60 + 100 * t), 160);
                    }
                    if (col.raised) {
                        c = rgb(200, 180, 140);
                    }
                    if (col.path) {
                        c = rgb(230, 210, 60);
                    }
                    if (col.alcove) {
                        c = rgb(120, 60, 140);
                    }
                    if (col.archLow != CaveShape.NONE) {
                        c = rgb(255, 255, 255);
                    }
                    if (!col.reach) {
                        c = rgb(255, 0, 0);
                    }
                    if (col.floorLight) {
                        c = rgb(255, 255, 0);
                    }
                }
                for (int a = 0; a < s; a++) {
                    for (int b = 0; b < s; b++) {
                        img.setRGB((x - shape.minX()) * s + a, (z - shape.minZ(k)) * s + b, c);
                    }
                }
            }
        }
        ImageIO.write(img, "png", new File(file));
    }

    static void sectionX(int z, int y0, int y1, String file) throws Exception {
        int s = 4;
        BufferedImage img = new BufferedImage(NX * s, (y1 - y0 + 1) * s, BufferedImage.TYPE_INT_RGB);
        for (int x = X0; x <= X1; x++) {
            for (int y = y0; y <= y1; y++) {
                int c = color(at(x, y, z), y);
                for (int a = 0; a < s; a++) {
                    for (int b = 0; b < s; b++) {
                        img.setRGB((x - X0) * s + a, (y1 - y) * s + b, c);
                    }
                }
            }
        }
        ImageIO.write(img, "png", new File(file));
    }

    static void sectionZ(int x, int z0, int z1, int y0, int y1, String file, int s) throws Exception {
        BufferedImage img = new BufferedImage((z1 - z0 + 1) * s, (y1 - y0 + 1) * s, BufferedImage.TYPE_INT_RGB);
        for (int z = z0; z <= z1; z++) {
            for (int y = y0; y <= y1; y++) {
                int c = color(at(x, y, z), y);
                for (int a = 0; a < s; a++) {
                    for (int b = 0; b < s; b++) {
                        img.setRGB((z - z0) * s + a, (y1 - y) * s + b, c);
                    }
                }
            }
        }
        ImageIO.write(img, "png", new File(file));
    }

    public static void main(String[] args) throws Exception {
        int slots = args.length > 0 ? Integer.parseInt(args[0]) : 8;
        String pictures = args.length > 2 && args[1].equals("img") ? args[2] : null;
        int failures = 0;
        for (int slot = 0; slot < slots; slot++) {
            List<String> report = new ArrayList<>();
            build(slot, 0);
            stats(report);
            int leaks = containment(report);
            report.add("fluid leaks: " + leaks);
            walk(report);
            if (pictures != null && slot == 0) {
                String dir = pictures + "/s" + slot;
                new File(dir).mkdirs();
                for (int k = 0; k < Stratum.COUNT; k++) {
                    top(k, dir + "/top" + k + ".png");
                    sectionX(shape.cz(k), shape.minY(k), shape.maxY(k), dir + "/x" + k + "_c.png");
                }
                sectionZ(shape.cx, Z0, Z1, 10, 180, dir + "/spine.png", 2);
            }
            build(slot, 0b1111);
            int wallCells = 0;
            for (int x = X0; x <= X1; x++) {
                for (int z = Z0; z <= Z1; z++) {
                    for (int y = 0; y < NY; y++) {
                        if (grid[idx(x, y, z)] == Cell.WALL) {
                            wallCells++;
                        }
                    }
                }
            }
            int closedLeaks = containment(new ArrayList<>());
            boolean bad = leaks > 0 || closedLeaks > 0 || wallCells != 4 * 25
                    || report.stream().anyMatch(line -> line.contains("safe=false") || line.contains("reached=false")
                    || line.contains("valid=false") || line.startsWith("components:")
                    && !line.contains("trapped positions: 0 "));
            if (bad) {
                failures++;
                report.forEach(System.out::println);
                System.out.println("wall cells " + wallCells + ", closed-wall leaks " + closedLeaks);
            }
            System.out.println("grotte " + slot + (bad ? " : ECHEC" : " : en ordre"));
        }
        System.out.println(failures == 0 ? "grottes : " + slots + " verifiees, tout est en ordre"
                : failures + " grotte(s) en echec");
        System.exit(failures == 0 ? 0 : 1);
    }
}

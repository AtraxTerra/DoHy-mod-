package fr.atraxterra.dohy.fallendor;

import fr.atraxterra.dohy.palamod.PalaBlocks;
import fr.atraxterra.dohy.palamod.dimminer.PalaDimMiner;
import fr.atraxterra.dohy.palamod.nature.PalaNature;
import fr.atraxterra.dohy.palamod.nature.XpBushBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Les ressources des Grottes de Fallendor et leur XP de Mineur, celle du bareme de la V13 : une
 * valeur fixe, quel que soit le niveau du joueur. La pioche des dieux en gagne autant dans les
 * grottes. Les minerais du jeu prennent leur forme d'ardoise des abimes a partir de la strate
 * toxique.
 */
public enum Resource {

    COAL("Charbon", 9, () -> Blocks.COAL_ORE, () -> Blocks.DEEPSLATE_COAL_ORE),
    IRON("Fer", 16, () -> Blocks.IRON_ORE, () -> Blocks.DEEPSLATE_IRON_ORE),
    REDSTONE("Redstone", 18, () -> Blocks.REDSTONE_ORE, () -> Blocks.DEEPSLATE_REDSTONE_ORE),
    XP_BUSH("Buisson d'XP", 17, () -> PalaNature.XP_BUSH.get(), () -> PalaNature.XP_BUSH.get()),
    GOLD("Or", 26, () -> Blocks.GOLD_ORE, () -> Blocks.DEEPSLATE_GOLD_ORE),
    GEODE("Geode", 28, () -> DoHyFallendor.GEODE_BLOCK.get(), () -> DoHyFallendor.GEODE_BLOCK.get()),
    AMETHYST("Amethyste", 36, () -> PalaBlocks.AMETHYST_ORE.get(), () -> PalaBlocks.AMETHYST_ORE.get()),
    TITANE("Titane", 43, () -> PalaBlocks.TITANE_ORE.get(), () -> PalaBlocks.TITANE_ORE.get()),
    EMERALD("Emeraude", 43, () -> Blocks.EMERALD_ORE, () -> Blocks.DEEPSLATE_EMERALD_ORE),
    DIAMOND("Diamant", 50, () -> Blocks.DIAMOND_ORE, () -> Blocks.DEEPSLATE_DIAMOND_ORE),
    PALADIUM("Paladium", 64, () -> PalaBlocks.PALADIUM_ORE.get(), () -> PalaBlocks.PALADIUM_ORE.get()),
    FINDIUM("Findium", 90, () -> PalaBlocks.FINDIUM_ORE.get(), () -> PalaBlocks.FINDIUM_ORE.get()),
    INVOKER("Invoker", 105, () -> PalaDimMiner.INVOKER_ORE.get(), () -> PalaDimMiner.INVOKER_ORE.get()),
    TRIXIUM("Trixium", 120, () -> PalaBlocks.TRIXIUM_ORE.get(), () -> PalaBlocks.TRIXIUM_ORE.get()),
    GREEN_PALADIUM("Paladium vert", 135, () -> PalaBlocks.PALADIUM_GREEN_ORE.get(),
            () -> PalaBlocks.PALADIUM_GREEN_ORE.get());

    /** L'XP de Mineur d'une creature des grottes (V13). */
    public static final int CREATURE_XP = 10;

    private static Map<Block, Resource> byBlock;

    private final String label;
    private final int xp;
    private final Supplier<Block> stone;
    private final Supplier<Block> deep;

    Resource(String label, int xp, Supplier<Block> stone, Supplier<Block> deep) {
        this.label = label;
        this.xp = xp;
        this.stone = stone;
        this.deep = deep;
    }

    public String label() {
        return label;
    }

    /** L'XP de Mineur de la V13, et celle que gagne la pioche des dieux. */
    public int xp() {
        return xp;
    }

    /** Pose au sol, avec de la mousse dessous (le buisson ne pousse que sur la terre). */
    public boolean onFloor() {
        return this == XP_BUSH;
    }

    /**
     * Posee contre la roche, dans la case libre qui la touche (au sol, au plafond, sur une paroi) : la
     * geode de la V13. Les autres ressources prennent la place d'une case de roche.
     */
    public boolean attached() {
        return this == GEODE;
    }

    /** Le bloc a poser dans une strate : forme d'ardoise des abimes en profondeur, buisson mur. */
    public BlockState state(boolean deepslate) {
        Block block = (deepslate ? deep : stone).get();
        BlockState state = block.defaultBlockState();
        if (block instanceof XpBushBlock) {
            state = state.setValue(XpBushBlock.AGE, 3);
        }
        return state;
    }

    /** La ressource qu'est ce bloc, ou {@code null}. */
    public static Resource of(BlockState state) {
        Map<Block, Resource> map = byBlock;
        if (map == null) {
            map = new IdentityHashMap<>();
            for (Resource resource : values()) {
                map.put(resource.stone.get(), resource);
                map.put(resource.deep.get(), resource);
            }
            byBlock = map;
        }
        return map.get(state.getBlock());
    }
}

package fr.atraxterra.dohy.palamod;

import fr.atraxterra.dohy.palamod.alchemist.PalaAlchemist;
import fr.atraxterra.dohy.palamod.alchemist.PalaWoods;
import fr.atraxterra.dohy.palamod.defense.PalaDefense;
import fr.atraxterra.dohy.palamod.dimminer.PalaDimMiner;
import fr.atraxterra.dohy.palamod.box.PalaBoxes;
import fr.atraxterra.dohy.palamod.dungeon.PalaDungeon;
import fr.atraxterra.dohy.palamod.dungeon.PalaDungeonGear;
import fr.atraxterra.dohy.palamod.equipment.PalaEquipment;
import fr.atraxterra.dohy.palamod.farming.PalaSeedPlanters;
import fr.atraxterra.dohy.palamod.fluid.PalaFluids;
import fr.atraxterra.dohy.palamod.godpickaxe.PalaGodPickaxe;
import fr.atraxterra.dohy.palamod.golem.PalaGolem;
import fr.atraxterra.dohy.palamod.hunter.PalaHunter;
import fr.atraxterra.dohy.palamod.legendary.PalaLegendary;
import fr.atraxterra.dohy.palamod.machine.PalaMachines;
import fr.atraxterra.dohy.palamod.miner.PalaMiner;
import fr.atraxterra.dohy.palamod.mount.PalaMount;
import fr.atraxterra.dohy.palamod.nature.PalaNature;
import fr.atraxterra.dohy.palamod.pillage.PalaPillage;
import fr.atraxterra.dohy.palamod.pvp.PalaPvp;
import fr.atraxterra.dohy.palamod.reserve.PalaReserve;
import fr.atraxterra.dohy.palamod.smeltery.PalaSmeltery;
import fr.atraxterra.dohy.palamod.storage.PalaStorage;
import fr.atraxterra.dohy.palamod.trixium.PalaTrixium;
import fr.atraxterra.dohy.palamod.wither.PalaWithers;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

/**
 * L'onglet creatif du contenu PalaMod.
 *
 * <p>Un onglet propre plutot qu'un ajout aux onglets vanilla : trente-sept
 * entrees eparpillees dans « Materiaux naturels » et « Blocs de construction »
 * seraient introuvables, et le joueur qui cherche du paladium cherche « le
 * contenu Paladium », pas « un metal parmi les metaux ».
 *
 * <p>Le contenu est liste depuis {@link PalaItems#ORDERED} et
 * {@link PalaBlocks#ORDERED}, pas enumere ici : une seule liste a tenir, et un
 * item ajoute apparait dans l'onglet sans qu'on y pense. L'oubli inverse — un
 * item enregistre, introuvable en creatif — est exactement le genre de trou qui
 * ne se voit qu'en jeu.
 *
 * <p>L'icone est un {@link Supplier} : construire un {@code ItemStack} au
 * chargement de la classe leverait {@code Components not bound yet}, les
 * composants de donnees n'etant pas encore lies a ce moment.
 */
public final class PalaTab {

    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, PalaMod.NAMESPACE);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MATERIALS =
            TABS.register("materials", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup." + PalaMod.NAMESPACE + ".materials"))
                    .icon(() -> new ItemStack(PalaItems.PALADIUM_INGOT.get()))
                    .displayItems((parameters, output) -> {
                        PalaBlocks.ORDERED.forEach(block -> output.accept(block.get()));
                        PalaItems.ORDERED.forEach(item -> output.accept(item.get()));
                        // Graines et fruits, mais PAS les blocs de culture : on
                        // obtient une culture en semant, comme le ble vanilla,
                        // dont le bloc n'est pas dans l'inventaire non plus.
                        PalaItems.CROP_ITEMS.forEach(item -> output.accept(item.get()));
                        // Les machines et leurs ameliorations ferment l'onglet :
                        // c'est la fin de la progression, apres les matieres et
                        // les cultures qui les alimentent.
                        PalaMachines.ORDERED_BLOCKS.forEach(block -> output.accept(block.get()));
                        PalaMachines.ORDERED_ITEMS.forEach(item -> output.accept(item.get()));
                        output.accept(PalaItems.VOIDSTONE.get());

                        // Les planteurs ferment l'onglet : ce sont des outils de
                        // champ, ils suivent les machines plutot que les graines.
                        PalaSeedPlanters.ORDERED.forEach(item -> output.accept(item.get()));
                        PalaFluids.ORDERED.forEach(item -> output.accept(item.get()));
                        PalaHunter.ORDERED.forEach(item -> output.accept(item.get()));
                        fr.atraxterra.dohy.palamod.unlock.PalaUnlocks.ORDERED.forEach(item -> output.accept(item.get()));
                        PalaWoods.ORDERED.forEach(item -> output.accept(item.get()));
                        PalaAlchemist.ORDERED.forEach(item -> output.accept(item.get()));
                        PalaSmeltery.ORDERED.forEach(item -> output.accept(item.get()));
                        PalaNature.ORDERED.forEach(item -> output.accept(item.get()));
                        PalaGodPickaxe.ORDERED.forEach(item -> output.accept(item.get()));
                        PalaGolem.ORDERED_BLOCKS.forEach(block -> output.accept(block.get()));
                        PalaGolem.ORDERED.forEach(item -> output.accept(item.get()));
                        PalaMount.ORDERED_BLOCKS.forEach(block -> output.accept(block.get()));
                        PalaMount.ORDERED.forEach(item -> output.accept(item.get()));
                        PalaDimMiner.ORDERED.forEach(item -> output.accept(item.get()));

                        // L'equipement ferme l'onglet, metal par metal.
                        PalaEquipment.ordered().forEach(item -> output.accept(item.get()));

                        // Puis les outils et objets du Mineur.
                        PalaMiner.ordered().forEach(item -> output.accept(item.get()));
                        PalaStorage.ORDERED.forEach(item -> output.accept(item.get()));

                        // Enfin le PvP : la palamachine, ses sticks et ses anneaux.
                        PalaPvp.ORDERED_BLOCKS.forEach(block -> output.accept(block.get()));
                        PalaPvp.ORDERED_ITEMS.forEach(item -> output.accept(item.get()));
                        PalaLegendary.ORDERED.forEach(item -> output.accept(item.get()));
                        PalaDungeon.ORDERED.forEach(item -> output.accept(item.get()));
                        PalaDungeonGear.ORDERED.forEach(item -> output.accept(item.get()));
                        PalaBoxes.ORDERED.forEach(item -> output.accept(item.get()));
                        // La defense, puis le pillage de faction, ferment l'onglet.
                        PalaDefense.tab().forEach(item -> output.accept(item.get()));
                        PalaPillage.tab().forEach(item -> output.accept(item.get()));
                        PalaWithers.tab().forEach(item -> output.accept(item.get()));
                        PalaReserve.tab().forEach(item -> output.accept(item.get()));
                        // Les objets exclusifs du concours Trixium.
                        PalaTrixium.ORDERED.forEach(item -> output.accept(item.get()));
                        // Les trones de metier (niveau 95).
                        fr.atraxterra.dohy.palamod.throne.PalaThrones.ORDERED
                                .forEach(item -> output.accept(item.get()));
                        // L'imprimerie : la presse, la table d'ecriture et leurs fournitures.
                        fr.atraxterra.dohy.palamod.press.PalaPress.ORDERED
                                .forEach(item -> output.accept(item.get()));
                        // Les familiers : la cage, l'appat, la friandise, les potions et les oeufs.
                        fr.atraxterra.dohy.palamod.pet.PalaPets.ORDERED
                                .forEach(item -> output.accept(item.get()));
                        // Le Botaniste : les graines minerales et l'endium organique.
                        fr.atraxterra.dohy.palamod.botanist.PalaBotanist.ORDERED
                                .forEach(item -> output.accept(item.get()));
                        // La fidelite (PalaLoyalty) : le Gashapon et la piece doree.
                        fr.atraxterra.dohy.palamod.loyalty.PalaLoyalty.ORDERED
                                .forEach(item -> output.accept(item.get()));
                        // Yggdrasil : l'Atelier des maitrises et le Grand cristal d'arcanium.
                        fr.atraxterra.dohy.palamod.yggdrasil.PalaYggdrasil.ORDERED
                                .forEach(item -> output.accept(item.get()));
                        // PalaFoundry : la Fonderie ancestrale.
                        fr.atraxterra.dohy.palamod.foundry.PalaFoundry.ORDERED
                                .forEach(item -> output.accept(item.get()));
                        // Les potions d'XP de metier, dans leurs quatre durees.
                        fr.atraxterra.dohy.palamod.boost.PalaXpPotions.tab().forEach(output::accept);
                        // Les lucky blocks.
                        fr.atraxterra.dohy.palamod.lucky.PalaLucky.ORDERED.forEach(item -> output.accept(item.get()));
                        fr.atraxterra.dohy.palamod.lucky.LuckyItems.ORDERED.forEach(item -> output.accept(item.get()));
                        fr.atraxterra.dohy.palamod.lucky.LuckyGadgets.ordered().forEach(item -> output.accept(item.get()));
                        fr.atraxterra.dohy.palamod.lucky.SeasonItems.ordered().forEach(item -> output.accept(item.get()));
                    })
                    .build());

    private PalaTab() {
    }

    static void register(IEventBus modBus) {
        TABS.register(modBus);
    }
}

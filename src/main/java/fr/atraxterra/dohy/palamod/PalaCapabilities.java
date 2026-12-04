package fr.atraxterra.dohy.palamod;

import fr.atraxterra.dohy.palamod.botanist.PalaBotanist;
import fr.atraxterra.dohy.palamod.golem.PalaGolem;
import fr.atraxterra.dohy.palamod.hunter.PalaHunter;
import fr.atraxterra.dohy.palamod.machine.PalaMachines;
import fr.atraxterra.dohy.palamod.press.PalaPress;
import fr.atraxterra.dohy.palamod.storage.PalaStorage;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.transfer.item.VanillaContainerWrapper;
import net.neoforged.neoforge.transfer.item.WorldlyContainerWrapper;

/**
 * Les machines et les coffres du PalaMod, ouverts aux tuyaux des mods.
 *
 * <p>Un entonnoir vanilla parle a une machine par {@code Container} : il marchait deja. Les mods,
 * eux, ne passent que par la capacite d'objets de NeoForge ({@code Capabilities.Item.BLOCK}) :
 * sans elle, AE2 (bus d'import, d'export et de stockage, interface, fournisseur de motifs), les
 * entonnoirs et tapis de Create, les convoyeurs de NTM NEXT ne voyaient rien du tout. La capacite
 * suit les faces de chaque bloc ({@link WorldlyContainer}), qui sont celles des entonnoirs : ce
 * qu'un entonnoir ne prend pas, un bus d'import ne le prend pas non plus (la cobblestone d'un
 * cobblebreaker, le combustible d'un palafurnace par le dessous...).
 *
 * <p>Restent fermes, volontairement : le broyeur, la palaforge, la palamachine et le createur
 * d'alchimie, qui se travaillent a la main et n'ouvrent aucune face aux entonnoirs ; le coffre-fort
 * des gadgets, qui ne doit pas se vider par un tuyau.
 *
 * <p>Sans face (ce que demandent le robot de ferme ou un affichage) : l'inventaire entier, comme
 * les machines de l'agriculture.
 */
public final class PalaCapabilities {
    private PalaCapabilities() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(PalaCapabilities::onCapabilities);
    }

    private static void onCapabilities(RegisterCapabilitiesEvent event) {
        sided(event, PalaMachines.PALAFURNACE.get());
        sided(event, PalaMachines.COBBLEBREAKER.get());
        sided(event, PalaMachines.CRUSHER.get());
        sided(event, PalaMachines.FLOWER_TOTEM.get());
        sided(event, PalaHunter.SPAWNER_CONTROLLER_TYPE.get());
        sided(event, PalaPress.PRINT_PRESS_TYPE.get());
        sided(event, PalaPress.TYPE_MACHINE_TYPE.get());
        sided(event, PalaBotanist.GENE_SCANNER_TYPE.get());
        sided(event, PalaBotanist.CENTRIFUGE_TYPE.get());
        sided(event, PalaGolem.FOOD_MACHINE_ENTITY.get());
        sided(event, PalaGolem.GOLEM_BOX_ENTITY.get());
        sided(event, PalaStorage.CHEST.get());
    }

    private static <T extends BlockEntity & WorldlyContainer> void sided(RegisterCapabilitiesEvent event,
                                                                        BlockEntityType<T> type) {
        event.registerBlockEntity(Capabilities.Item.BLOCK, type, (entity, side) ->
                side == null ? VanillaContainerWrapper.of(entity) : new WorldlyContainerWrapper(entity, side));
    }
}

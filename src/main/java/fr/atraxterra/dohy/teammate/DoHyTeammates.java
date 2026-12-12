package fr.atraxterra.dohy.teammate;

import fr.atraxterra.dohy.DoHy;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

/**
 * L'enregistrement des coequipiers : leur carnet, garde sur l'Overworld ; l'outil de chantier et ce
 * qu'il porte ; la config de leur IA facultative.
 */
public final class DoHyTeammates {

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, DoHy.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(DoHy.MOD_ID);
    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, DoHy.MOD_ID);

    /** Tous les coequipiers du serveur (qui, a qui, leurs ordres, ce qu'ils ont fait). */
    public static final Supplier<AttachmentType<BotBook>> BOOK = ATTACHMENTS.register("teammates",
            () -> AttachmentType.builder(() -> BotBook.NONE)
                    .serialize(BotBook.CODEC.fieldOf("bots"), book -> !book.isEmpty())
                    .build());

    /** La zone de l'outil de chantier (ses coins, sa hauteur, son bloc) et la copie du chantier en cours. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<SiteMark>> SITE =
            COMPONENTS.registerComponentType("chantier",
                    builder -> builder.persistent(SiteMark.CODEC).networkSynchronized(SiteMark.STREAM_CODEC));

    public static final DeferredItem<SiteTool> SITE_TOOL = ITEMS.registerItem("outil_chantier", SiteTool::new,
            properties -> properties.stacksTo(1));

    private DoHyTeammates() {
    }

    public static void register(IEventBus modBus, ModContainer container) {
        ATTACHMENTS.register(modBus);
        ITEMS.register(modBus);
        COMPONENTS.register(modBus);
        // une config commune (jamais envoyee aux joueurs, contrairement a celle du serveur) : la cle d'API
        container.registerConfig(ModConfig.Type.COMMON, BotAi.SPEC, "berskar-ia.toml");
    }
}

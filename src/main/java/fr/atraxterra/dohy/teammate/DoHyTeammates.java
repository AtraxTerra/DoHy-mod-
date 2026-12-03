package fr.atraxterra.dohy.teammate;

import fr.atraxterra.dohy.DoHy;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

/** L'enregistrement des coequipiers : leur carnet, garde sur l'Overworld ; la config de leur IA facultative. */
public final class DoHyTeammates {

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, DoHy.MOD_ID);

    /** Tous les coequipiers du serveur (qui, a qui, leurs ordres, ce qu'ils ont fait). */
    public static final Supplier<AttachmentType<BotBook>> BOOK = ATTACHMENTS.register("teammates",
            () -> AttachmentType.builder(() -> BotBook.NONE)
                    .serialize(BotBook.CODEC.fieldOf("bots"), book -> !book.isEmpty())
                    .build());

    private DoHyTeammates() {
    }

    public static void register(IEventBus modBus, ModContainer container) {
        ATTACHMENTS.register(modBus);
        // une config commune (jamais envoyee aux joueurs, contrairement a celle du serveur) : la cle d'API
        container.registerConfig(ModConfig.Type.COMMON, BotAi.SPEC, "berskar-ia.toml");
    }
}

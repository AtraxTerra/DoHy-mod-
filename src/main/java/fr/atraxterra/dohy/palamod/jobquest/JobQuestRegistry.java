package fr.atraxterra.dohy.palamod.jobquest;

import fr.atraxterra.dohy.job.Job;
import fr.atraxterra.dohy.job.quest.JobQuestData;
import fr.atraxterra.dohy.palamod.PalaMod;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

/**
 * Ce que les quetes et les jetons de metier enregistrent : la sauvegarde du joueur, et les icones des
 * jetons. Les icones sont celles de l'ecran des jetons de PalaJobs ({@code gui/tokens} :
 * un hexagone par metier, l'argent, l'XP), importees par {@code tools/palajobs_quests.py} ; ce ne
 * sont pas des objets a tenir, seulement des images pour la page Metiers et les notifications.
 */
public final class JobQuestRegistry {

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(PalaMod.NAMESPACE);
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, PalaMod.NAMESPACE);

    /** Les quetes du jour, l'assiduite et les jetons ; gardes a la mort. */
    public static final Supplier<AttachmentType<JobQuestData>> DATA = ATTACHMENTS.register(
            "job_quests", () -> AttachmentType.builder(JobQuestData::new)
                    .serialize(JobQuestData.MAP_CODEC, data -> !data.isEmpty())
                    .copyOnDeath()
                    .build());

    public static final DeferredItem<Item> MINER_TOKEN = ITEMS.registerItem("miner_token",
            properties -> new Item(properties.stacksTo(1)));
    public static final DeferredItem<Item> FARMER_TOKEN = ITEMS.registerItem("farmer_token",
            properties -> new Item(properties.stacksTo(1)));
    public static final DeferredItem<Item> HUNTER_TOKEN = ITEMS.registerItem("hunter_token",
            properties -> new Item(properties.stacksTo(1)));
    public static final DeferredItem<Item> ALCHEMIST_TOKEN = ITEMS.registerItem("alchemist_token",
            properties -> new Item(properties.stacksTo(1)));
    public static final DeferredItem<Item> TOKEN_MONEY = ITEMS.registerItem("token_money",
            properties -> new Item(properties.stacksTo(1)));
    public static final DeferredItem<Item> TOKEN_XP = ITEMS.registerItem("token_xp",
            properties -> new Item(properties.stacksTo(1)));

    private JobQuestRegistry() {
    }

    /** L'icone du jeton d'un metier. */
    public static ItemStack token(Job job) {
        DeferredItem<Item> item = switch (job) {
            case MINER -> MINER_TOKEN;
            case FARMER -> FARMER_TOKEN;
            case HUNTER -> HUNTER_TOKEN;
            case ALCHEMIST -> ALCHEMIST_TOKEN;
        };
        return item.isBound() ? new ItemStack(item.get()) : new ItemStack(Items.SUNFLOWER);
    }

    public static ItemStack money() {
        return TOKEN_MONEY.isBound() ? new ItemStack(TOKEN_MONEY.get()) : new ItemStack(Items.EMERALD);
    }

    public static ItemStack xp() {
        return TOKEN_XP.isBound() ? new ItemStack(TOKEN_XP.get()) : new ItemStack(Items.EXPERIENCE_BOTTLE);
    }

    public static void register(IEventBus modBus) {
        ATTACHMENTS.register(modBus);
        ITEMS.register(modBus);
    }
}

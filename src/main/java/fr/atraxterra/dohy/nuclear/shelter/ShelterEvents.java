package fr.atraxterra.dohy.nuclear.shelter;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fr.atraxterra.dohy.DoHy;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Les abris chaque seconde, et {@code /abri} : la radiation de la piece, celle de derriere les murs et
 * la part qui passe. Sans NTM NEXT, rien ne tourne et {@code /abri} le dit.
 */
@EventBusSubscriber
public final class ShelterEvents {

    private static int ticks;

    private ShelterEvents() {
    }

    /** Chaque joueur une fois par seconde, a tour de role sur les 20 ticks (pas de pic de calcul). */
    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        int slot = ticks++ % 20;
        if (!NtmRadiation.ready()) {
            return;
        }
        List<ServerPlayer> players = event.getServer().getPlayerList().getPlayers();
        for (int i = slot; i < players.size(); i += 20) {
            Shelter.tick(players.get(i));
        }
    }

    @SubscribeEvent
    public static void onTagsUpdated(TagsUpdatedEvent event) {
        Densities.clear();
    }

    /**
     * Au demarrage, un garde-fou : aucune source radioactive de NTM (ses regles {@code rad_source} :
     * blocs d'uranium, de thorium, de plutonium, retombees, dechets...) ne doit etre etanche, car NTM
     * n'emet rien depuis un bloc etanche. Une source qui le serait est signalee dans le journal.
     */
    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!NtmRadiation.ready()) {
            return;
        }
        int sources = 0;
        List<String> sealed = new ArrayList<>();
        try {
            ResourceKey<Registry<Object>> key = ResourceKey.createRegistryKey(
                    Identifier.fromNamespaceAndPath("hbm", "rad_source"));
            Optional<Registry<Object>> rules = event.getServer().registryAccess().lookup(key);
            if (rules.isEmpty()) {
                return;
            }
            for (Object rule : rules.get()) {
                Object targets = rule.getClass().getMethod("targets").invoke(rule);
                for (Object holder : (Iterable<?>) targets) {
                    Block block = (Block) ((Holder<?>) holder).value();
                    sources++;
                    for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                        if (NtmRadiation.sealed(state)) {
                            sealed.add(BuiltInRegistries.BLOCK.getKey(block).toString());
                            break;
                        }
                    }
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            DoHy.LOGGER.warn("Abris : sources radioactives de NTM NEXT illisibles ({})", error.toString());
            return;
        }
        if (sealed.isEmpty()) {
            DoHy.LOGGER.info("Abris : {} sources radioactives de NTM verifiees, aucune n'est etanche", sources);
        } else {
            DoHy.LOGGER.warn("Abris : {} sources radioactives rendues etanches, elles n'emettent plus : {}",
                    sealed.size(), String.join(", ", sealed));
        }
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("abri").executes(ShelterEvents::report));
    }

    private static int report(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        if (!NtmRadiation.ready()) {
            line(player, "NTM NEXT n'est pas installe : pas de radiation, pas d'abri a mesurer.", ChatFormatting.GRAY);
            return 1;
        }
        ServerLevel level = (ServerLevel) player.level();
        BlockPos room = Shelter.room(level, player);
        if (room == null) {
            line(player, "Tu es pris dans des blocs etanches : rien a mesurer ici.", ChatFormatting.GRAY);
            return 1;
        }
        Shelter.Result result = Shelter.measure(level, player.getEyePosition(), room);
        line(player, "Radiation ici : " + rad(result.here()) + ".", ChatFormatting.YELLOW);
        int total = Shelter.DIRECTIONS.length;
        if (result.walled() == 0) {
            line(player, "Aucun mur etanche autour de toi : l'air du dehors circule ici.", ChatFormatting.GRAY);
            return 1;
        }
        if (result.reached() == 0 || result.outside() < Shelter.EPSILON) {
            line(player, "Murs etanches dans " + result.walled() + " directions sur " + total
                    + " ; pas de radiation derriere.", ChatFormatting.GREEN);
            return 1;
        }
        line(player, "Derriere les murs (" + result.reached() + " directions sur " + total + ") : "
                + rad(result.outside()) + " en moyenne ; " + share(result.passed()) + ".", ChatFormatting.GOLD);
        line(player, "Ce qui entre : " + rad(result.leak()) + ". Rien n'arrete tout a fait la radiation ;"
                + " plus un mur est dense et epais, moins il en passe.", ChatFormatting.GRAY);
        return 1;
    }

    private static void line(ServerPlayer player, String text, ChatFormatting color) {
        player.sendSystemMessage(prefix().append(Component.literal(text).withStyle(color)));
    }

    private static MutableComponent prefix() {
        return Component.literal("[Abri] ").withStyle(ChatFormatting.DARK_GREEN);
    }

    /** « 0,56 RAD/s », « moins de 0,01 RAD/s », « 1 250 RAD/s ». */
    static String rad(double value) {
        if (value < Shelter.EPSILON) {
            return "0 RAD/s";
        }
        if (value < 0.01d) {
            return "moins de 0,01 RAD/s";
        }
        if (value < 100.0d) {
            return String.format(Locale.ROOT, "%.2f", value).replace('.', ',') + " RAD/s";
        }
        return grouped(Math.round(value)) + " RAD/s";
    }

    /** « il en passe 1 sur 6 », « il en passe plus de la moitie », « il n'en passe presque rien ». */
    static String share(double passed) {
        if (passed >= 0.5d) {
            return "il en passe plus de la moitie";
        }
        if (passed <= 1.0e-9d) {
            return "il n'en passe presque rien (moins d'un milliardieme)";
        }
        return "il en passe 1 sur " + grouped(Math.round(1.0d / passed));
    }

    /** Les milliers separes par des espaces simples (1 250 000). */
    static String grouped(long value) {
        String digits = Long.toString(value);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < digits.length(); i++) {
            if (i > 0 && (digits.length() - i) % 3 == 0) {
                out.append(' ');
            }
            out.append(digits.charAt(i));
        }
        return out.toString();
    }
}

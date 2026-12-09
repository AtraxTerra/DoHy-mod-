package fr.atraxterra.dohy.nuclear.shelter;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.nuclear.units.RadUnits;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Les abris et le rayonnement direct chaque seconde, et {@code /abri} : la radiation de la piece, celle
 * de derriere les murs et la part qui passe, puis les sources compactes proches et ce qu'elles donnent.
 * Sans NTM NEXT, rien ne tourne et {@code /abri} le dit.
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
        DirectRadiation.tick(event.getServer(), slot);
    }

    @SubscribeEvent
    public static void onTagsUpdated(TagsUpdatedEvent event) {
        Densities.clear();
        DirectSources.clear();
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        DirectRadiation.reset();
        DirectSources.clear();
    }

    /**
     * Au demarrage, la table des sources directes, et un garde-fou : NTM n'emet rien depuis un bloc
     * etanche. Les sources compactes du tag {@code dohy:sources_directes} le sont expres (DoHy rayonne a
     * leur place) ; toute autre source radioactive de NTM (retombees, poussieres, sol vitrifie, barils
     * qui fuient...) qui le serait se tairait : elle est signalee dans le journal.
     */
    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        DirectRadiation.reset();
        DirectSources.clear();
        if (!NtmRadiation.ready()) {
            return;
        }
        int sources = 0;
        int direct = 0;
        List<String> silenced = new ArrayList<>();
        try {
            Optional<Registry<Object>> rules = event.getServer().registryAccess().lookup(DirectSources.RULES);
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
                            if (DirectSources.listed(block)) {
                                direct++;
                            } else {
                                silenced.add(BuiltInRegistries.BLOCK.getKey(block).toString());
                            }
                            break;
                        }
                    }
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            DoHy.LOGGER.warn("Abris : sources radioactives de NTM NEXT illisibles ({})", error.toString());
            return;
        }
        if (silenced.isEmpty()) {
            DoHy.LOGGER.info("Abris : {} sources radioactives de NTM verifiees : {} rayonnent en direct,"
                    + " aucune autre n'est etanche", sources, direct);
        } else {
            DoHy.LOGGER.warn("Abris : {} sources radioactives rendues etanches, elles n'emettent plus : {}",
                    silenced.size(), String.join(", ", silenced));
        }
        Map<BlockState, Double> table = DirectSources.build(event.getServer());
        Map<Block, Double> blocks = new LinkedHashMap<>();
        List<String> containers = new ArrayList<>();
        table.forEach((state, strength) -> {
            if (strength == DirectSources.CONTAINER) {
                String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
                if (!containers.contains(id)) {
                    containers.add(id);
                }
            } else {
                blocks.merge(state.getBlock(), strength, Math::max);
            }
        });
        List<String> listed = new ArrayList<>();
        blocks.forEach((block, strength) -> listed.add(BuiltInRegistries.BLOCK.getKey(block).getPath() + " "
                + String.format(Locale.ROOT, "%.3g", strength)));
        DoHy.LOGGER.info("Rayonnement direct : {} blocs sources (RAD/s a un bloc) : {}", blocks.size(),
                String.join(", ", listed));
        if (!containers.isEmpty()) {
            DoHy.LOGGER.info("Rayonnement direct : conteneurs qui rayonnent leur contenu : {}",
                    String.join(", ", containers));
        }
        // Les blocs du tag sans force : ni danger radioactif d'objet ni regle de source. Avec NTM: Cursed,
        // ce sont les emetteurs alpha (uranium, plutonium, polonium...) : leur rayonnement ne porte pas.
        List<String> idle = new ArrayList<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            if (DirectSources.listed(block) && !blocks.containsKey(block)) {
                idle.add(BuiltInRegistries.BLOCK.getKey(block).getPath());
            }
        }
        if (!idle.isEmpty()) {
            DoHy.LOGGER.info("Rayonnement direct : {} blocs du tag sans rayonnement penetrant (rien a distance) : {}",
                    idle.size(), String.join(", ", idle));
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
        shelter(player, level);
        direct(player, level);
        return 1;
    }

    /** L'air de la piece : sa radiation, et ce qui traverse les murs. */
    private static void shelter(ServerPlayer player, ServerLevel level) {
        BlockPos room = Shelter.room(level, player);
        if (room == null) {
            line(player, "Tu es pris dans des blocs etanches : rien a mesurer ici.", ChatFormatting.GRAY);
            return;
        }
        Shelter.Result result = Shelter.measure(level, player.getEyePosition(), room);
        line(player, "Radiation ici : " + rad(result.here()) + ".", ChatFormatting.YELLOW);
        int total = Shelter.DIRECTIONS.length;
        if (result.walled() == 0) {
            line(player, "Aucun mur etanche autour de toi : l'air du dehors circule ici.", ChatFormatting.GRAY);
            return;
        }
        if (result.reached() == 0 || result.outside() < Shelter.EPSILON) {
            line(player, "Murs etanches dans " + result.walled() + " directions sur " + total
                    + " ; pas de radiation derriere.", ChatFormatting.GREEN);
            return;
        }
        line(player, "Derriere les murs (" + result.reached() + " directions sur " + total + ") : "
                + rad(result.outside()) + " en moyenne ; " + share(result.passed()) + ".", ChatFormatting.GOLD);
        line(player, "Ce qui entre : " + rad(result.leak()) + ". Rien n'arrete tout a fait la radiation ;"
                + " plus un mur est dense et epais, moins il en passe.", ChatFormatting.GRAY);
    }

    /** Les sources compactes a portee : ce que chacune donne, d'ou, a travers quoi. Les trois plus fortes. */
    private static void direct(ServerPlayer player, ServerLevel level) {
        List<DirectRadiation.Source> sources = DirectRadiation.around(level, player.position());
        List<DirectRadiation.Share> shares = DirectRadiation.shares(level, sources, player,
                new int[] {Integer.MAX_VALUE});
        int range = (int) DirectRadiation.RANGE;
        if (shares.isEmpty()) {
            line(player, "Aucune source radioactive compacte a moins de " + range + " blocs qui t'atteigne.",
                    ChatFormatting.GRAY);
            return;
        }
        double total = 0.0d;
        for (DirectRadiation.Share share : shares) {
            total += share.dose();
        }
        line(player, "Rayonnement direct : " + rad(total) + ", de " + shares.size() + " source"
                + (shares.size() > 1 ? "s" : "") + " a moins de " + range + " blocs (2 fois plus loin,"
                + " 4 fois moins).", ChatFormatting.GOLD);
        for (int i = 0; i < Math.min(3, shares.size()); i++) {
            DirectRadiation.Share share = shares.get(i);
            String through = share.mass() < 1.0d ? "rien entre"
                    : Double.isFinite(share.mass()) ? "derriere " + grouped(Math.round(share.mass())) + " g/cm2 ("
                    + share(Shelter.passed(share.mass())) + ")" : "derriere un mur epais";
            MutableComponent text = Component.literal(" - ").append(share.source().state().getBlock().getName())
                    .append(" a " + blocks(share.distance()) + ", " + through + " : " + rad(share.dose()) + ".");
            player.sendSystemMessage(prefix().append(text.withStyle(ChatFormatting.YELLOW)));
        }
    }

    /** « 1 bloc », « 4,2 blocs », « 18 blocs ». */
    static String blocks(double distance) {
        if (distance < 10.0d) {
            String value = String.format(Locale.ROOT, "%.1f", distance).replace('.', ',');
            return value + (distance < 1.95d ? " bloc" : " blocs");
        }
        return Math.round(distance) + " blocs";
    }

    private static void line(ServerPlayer player, String text, ChatFormatting color) {
        player.sendSystemMessage(prefix().append(Component.literal(text).withStyle(color)));
    }

    private static MutableComponent prefix() {
        return Component.literal("[Abri] ").withStyle(ChatFormatting.DARK_GREEN);
    }

    /**
     * Une dose par seconde de NTM (en RAD/s), affichee en millisieverts : « 5,60 mSv/s »,
     * « moins de 0,1 mSv/s », « 12 500 mSv/s » ({@link RadUnits}).
     */
    static String rad(double value) {
        return value < Shelter.EPSILON ? "0 mSv/s" : RadUnits.rate(value);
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

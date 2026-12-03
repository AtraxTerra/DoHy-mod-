package fr.atraxterra.dohy.client.helios.module;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import fr.atraxterra.dohy.client.helios.Helios;
import fr.atraxterra.dohy.client.helios.HeliosCategory;
import fr.atraxterra.dohy.client.helios.HeliosModule;
import fr.atraxterra.dohy.client.helios.setting.BoolSetting;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Les cameras de voyage ({@code CameraService} du jar) : des cameras nommees, fixes ou en
 * travelling, posees la ou l'on se tient et regardant ou l'on regarde, que l'on lance seules ou en
 * sequence. Chez Paladium, l'administrateur les posait pour ses bandes-annonces ; ici chaque joueur
 * a les siennes ({@code /camera}).
 *
 * <p>Comme dans le jar : un travelling avance de 10 blocs pendant sa duree (ici dans la direction
 * ou regarde la camera, le jar allait toujours vers l'est), la main est cachee, le champ de vision
 * fixe, l'attaque et l'utilisation bloquees. DoHy cache aussi l'interface pendant la prise de vue
 * (reglable).
 */
@EventBusSubscriber(Dist.CLIENT)
public final class CameraModule extends HeliosModule {

    public static final CameraModule INSTANCE = new CameraModule();
    private static final double TRAVEL = 10.0d;

    /** Une camera : sa place, son regard, et pour un travelling sa duree. */
    public record Shot(String name, String dimension, double x, double y, double z, float yaw, float pitch,
                       long travelMillis) {

        boolean traveling() {
            return travelMillis > 0L;
        }
    }

    /** Un plan d'une sequence : la camera et le temps qu'on la garde (0 : jusqu'a {@code /camera stop}). */
    private record Step(Shot shot, long millis) {
    }

    private final BoolSetting hideHud;
    private final Map<String, Shot> shots = new LinkedHashMap<>();
    private List<Step> playing = List.of();
    private int index;
    private long stepStart;

    private CameraModule() {
        super("camera");
        hideHud = setting(BoolSetting.create("hideHud", true).name("Masquer l'interface")
                .description("Cache l'interface pendant une prise de vue."));
        name("Cameras de voyage");
        description("Pose des cameras fixes ou en travelling avec /camera, puis lance-les seules ou en sequence.");
        category(HeliosCategory.VISUAL);
        defaultEnabled(true);
    }

    public static boolean watching() {
        return !INSTANCE.playing.isEmpty();
    }

    @Override
    protected void onDisable() {
        stop();
    }

    // -- La prise de vue ------------------------------------------------------------------------

    private void play(List<Step> steps) {
        if (steps.isEmpty()) {
            return;
        }
        FreelookModule.INSTANCE.release();
        playing = steps;
        index = 0;
        stepStart = Util.getMillis();
    }

    public void stop() {
        playing = List.of();
    }

    /** La camera de l'image : {x, y, z, lacet, tangage}, ou {@code null} hors prise de vue. */
    public static double[] pose() {
        CameraModule module = INSTANCE;
        if (module.playing.isEmpty()) {
            return null;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            module.stop();
            return null;
        }
        long now = Util.getMillis();
        Step step = module.playing.get(module.index);
        if (step.millis() > 0L && now - module.stepStart >= step.millis()) {
            module.index++;
            module.stepStart = now;
            if (module.index >= module.playing.size()) {
                module.stop();
                return null;
            }
            step = module.playing.get(module.index);
        }
        Shot shot = step.shot();
        if (!shot.dimension().equals(minecraft.level.dimension().identifier().toString())) {
            module.stop();
            return null;
        }
        double x = shot.x();
        double z = shot.z();
        if (shot.traveling()) {
            double progress = Math.min(1.0d, (now - module.stepStart) / (double) shot.travelMillis());
            double angle = Math.toRadians(shot.yaw());
            x += -Math.sin(angle) * TRAVEL * progress;
            z += Math.cos(angle) * TRAVEL * progress;
            // un travelling seul s'arrete au bout de sa course
            if (progress >= 1.0d && step.millis() <= 0L) {
                module.stop();
            }
        }
        return new double[]{x, shot.y(), z, shot.yaw(), shot.pitch()};
    }

    @SubscribeEvent
    public static void onHand(RenderHandEvent event) {
        if (watching()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLayer(RenderGuiLayerEvent.Pre event) {
        if (watching() && INSTANCE.hideHud.on()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFov(ComputeFovModifierEvent event) {
        if (watching()) {
            event.setNewFovModifier(1.0f);
        }
    }

    @SubscribeEvent
    public static void onInteract(InputEvent.InteractionKeyMappingTriggered event) {
        if (watching()) {
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        INSTANCE.stop();
    }

    // -- Le fichier -----------------------------------------------------------------------------

    @Override
    protected JsonElement saveData() {
        if (shots.isEmpty()) {
            return null;
        }
        JsonArray array = new JsonArray();
        for (Shot shot : shots.values()) {
            JsonObject object = new JsonObject();
            object.addProperty("name", shot.name());
            object.addProperty("dimension", shot.dimension());
            object.addProperty("x", shot.x());
            object.addProperty("y", shot.y());
            object.addProperty("z", shot.z());
            object.addProperty("yaw", shot.yaw());
            object.addProperty("pitch", shot.pitch());
            object.addProperty("travel", shot.travelMillis());
            array.add(object);
        }
        return array;
    }

    @Override
    protected void loadData(JsonElement element) {
        shots.clear();
        if (element == null || !element.isJsonArray()) {
            return;
        }
        for (JsonElement item : element.getAsJsonArray()) {
            try {
                JsonObject object = item.getAsJsonObject();
                Shot shot = new Shot(object.get("name").getAsString(), object.get("dimension").getAsString(),
                        object.get("x").getAsDouble(), object.get("y").getAsDouble(), object.get("z").getAsDouble(),
                        object.get("yaw").getAsFloat(), object.get("pitch").getAsFloat(),
                        object.has("travel") ? object.get("travel").getAsLong() : 0L);
                shots.put(key(shot.name()), shot);
            } catch (RuntimeException ignored) {
                // une camera abimee est oubliee
            }
        }
    }

    private static String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }

    // -- /camera --------------------------------------------------------------------------------

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        SuggestionProvider<CommandSourceStack> names = (context, builder) ->
                SharedSuggestionProvider.suggest(INSTANCE.shots.values().stream().map(Shot::name), builder);
        dispatcher.register(Commands.literal("camera")
                .executes(CameraModule::help)
                .then(Commands.literal("fixe").then(Commands.argument("nom", StringArgumentType.word())
                        .executes(context -> create(context, 0L))))
                .then(Commands.literal("travelling").then(Commands.argument("nom", StringArgumentType.word())
                        .then(Commands.argument("secondes", IntegerArgumentType.integer(1, 600))
                                .executes(context -> create(context,
                                        IntegerArgumentType.getInteger(context, "secondes") * 1000L)))))
                .then(Commands.literal("voir").then(Commands.argument("nom", StringArgumentType.word())
                        .suggests(names).executes(CameraModule::watch)))
                .then(Commands.literal("sequence").then(Commands.argument("plans", StringArgumentType.greedyString())
                        .suggests(names).executes(CameraModule::sequence)))
                .then(Commands.literal("liste").executes(CameraModule::list))
                .then(Commands.literal("supprimer").then(Commands.argument("nom", StringArgumentType.word())
                        .suggests(names).executes(CameraModule::delete)))
                .then(Commands.literal("stop").executes(CameraModule::stopCommand)));
    }

    private static void say(CommandContext<CommandSourceStack> context, String text, ChatFormatting color) {
        context.getSource().sendSystemMessage(Component.literal(text).withStyle(color));
    }

    private static boolean ready(CommandContext<CommandSourceStack> context) {
        if (!INSTANCE.active()) {
            say(context, "Les cameras de voyage sont coupees : allume-les dans Helios.", ChatFormatting.RED);
            return false;
        }
        return Minecraft.getInstance().player != null;
    }

    private static int help(CommandContext<CommandSourceStack> context) {
        say(context, "/camera fixe <nom> : une camera ou tu te tiens, qui regarde ou tu regardes.",
                ChatFormatting.GRAY);
        say(context, "/camera travelling <nom> <secondes> : elle avance de 10 blocs pendant ce temps.",
                ChatFormatting.GRAY);
        say(context, "/camera voir <nom>, /camera sequence <nom:secondes> ..., /camera liste, /camera supprimer "
                + "<nom>, /camera stop", ChatFormatting.GRAY);
        return 1;
    }

    private static int create(CommandContext<CommandSourceStack> context, long travel) {
        if (!ready(context)) {
            return 0;
        }
        LocalPlayer player = Minecraft.getInstance().player;
        String name = StringArgumentType.getString(context, "nom");
        Vec3 eye = player.getEyePosition();
        Shot shot = new Shot(name, player.level().dimension().identifier().toString(), eye.x, eye.y, eye.z,
                Mth.wrapDegrees(player.getYRot()), player.getXRot(), travel);
        boolean replaced = INSTANCE.shots.put(key(name), shot) != null;
        Helios.dirty();
        say(context, (travel > 0L ? "Travelling " : "Camera ") + name + (replaced ? " remplace." : " cree."),
                ChatFormatting.GREEN);
        return 1;
    }

    private static Shot find(CommandContext<CommandSourceStack> context, String name) {
        Shot shot = INSTANCE.shots.get(key(name));
        if (shot == null) {
            say(context, "La camera " + name + " n'existe pas.", ChatFormatting.RED);
            return null;
        }
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && !shot.dimension().equals(player.level().dimension().identifier().toString())) {
            say(context, "La camera " + name + " est dans un autre monde.", ChatFormatting.RED);
            return null;
        }
        return shot;
    }

    private static int watch(CommandContext<CommandSourceStack> context) {
        if (!ready(context)) {
            return 0;
        }
        Shot shot = find(context, StringArgumentType.getString(context, "nom"));
        if (shot == null) {
            return 0;
        }
        INSTANCE.play(List.of(new Step(shot, 0L)));
        say(context, "Camera " + shot.name() + (shot.traveling() ? "" : " : /camera stop pour sortir."),
                ChatFormatting.GREEN);
        return 1;
    }

    private static int sequence(CommandContext<CommandSourceStack> context) {
        if (!ready(context)) {
            return 0;
        }
        List<Step> steps = new ArrayList<>();
        for (String part : StringArgumentType.getString(context, "plans").trim().split("\\s+")) {
            String[] pieces = part.split(":");
            if (pieces.length != 2) {
                say(context, "Impossible de lire " + part + ", utilise le format nom:secondes.", ChatFormatting.RED);
                return 0;
            }
            long seconds;
            try {
                seconds = Long.parseLong(pieces[1]);
            } catch (NumberFormatException error) {
                say(context, "Impossible de lire " + part + ", la duree doit etre un nombre.", ChatFormatting.RED);
                return 0;
            }
            Shot shot = find(context, pieces[0]);
            if (shot == null) {
                return 0;
            }
            steps.add(new Step(shot, Math.max(1L, seconds) * 1000L));
        }
        INSTANCE.play(steps);
        say(context, "Sequence de " + steps.size() + " plans lancee.", ChatFormatting.GREEN);
        return 1;
    }

    private static int list(CommandContext<CommandSourceStack> context) {
        if (INSTANCE.shots.isEmpty()) {
            say(context, "Il n'existe aucune camera.", ChatFormatting.GRAY);
            return 0;
        }
        List<String> names = new ArrayList<>();
        for (Shot shot : INSTANCE.shots.values()) {
            names.add(shot.name() + (shot.traveling() ? " (travelling " + shot.travelMillis() / 1000L + " s)" : ""));
        }
        say(context, "Cameras : " + String.join(", ", names), ChatFormatting.GRAY);
        return names.size();
    }

    private static int delete(CommandContext<CommandSourceStack> context) {
        String name = StringArgumentType.getString(context, "nom");
        if (INSTANCE.shots.remove(key(name)) == null) {
            say(context, "La camera " + name + " n'existe pas.", ChatFormatting.RED);
            return 0;
        }
        Helios.dirty();
        say(context, "Camera " + name + " supprimee.", ChatFormatting.GREEN);
        return 1;
    }

    private static int stopCommand(CommandContext<CommandSourceStack> context) {
        if (!watching()) {
            say(context, "Aucune camera en cours.", ChatFormatting.GRAY);
            return 0;
        }
        INSTANCE.stop();
        say(context, "Camera arretee.", ChatFormatting.GREEN);
        return 1;
    }
}

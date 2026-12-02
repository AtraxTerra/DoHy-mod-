package fr.atraxterra.dohy.client.fallendor;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.hud.RoomCompassHud;
import fr.atraxterra.dohy.client.rpg.BedrockItemRenderer;
import fr.atraxterra.dohy.client.ui.screen.MachineKitScreen;
import fr.atraxterra.dohy.fallendor.CaveDeath;
import fr.atraxterra.dohy.fallendor.Descent;
import fr.atraxterra.dohy.fallendor.DoHyFallendor;
import fr.atraxterra.dohy.fallendor.PassageCollapse;
import fr.atraxterra.dohy.fallendor.RoomGuide;
import fr.atraxterra.dohy.palamod.machine.MachineMenu;
import fr.atraxterra.dohy.underground.DoHyUnderground;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RegisterSpecialModelRendererEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

import java.util.Set;

/**
 * Le cote client des Grottes de Fallendor, avec les modeles de la V13 (JobsReborn 1.111.1) : le
 * concasseur et sa roue, le broyeur et son etau, le panneau des strates, le coffre secret et la
 * boussole de salle, les objets en 3D dans la main
 * ({@link BedrockItemRenderer}), et les armures portees en 3D, le scaphandre, la combinaison thermique
 * et le masque a gaz. Une armure dont le modele ne se lit pas garde sa couche plate.
 */
@EventBusSubscriber(Dist.CLIENT)
public final class FallendorClient {

    private static final Set<String> HELMET = Set.of("head");
    private static final Set<String> CHESTPLATE = Set.of("top", "left_arm", "right_arm");
    private static final Set<String> LEGGINGS = Set.of("bottom", "left_leg", "right_leg");
    private static final Set<String> BOOTS = Set.of("left_foot", "right_foot");

    private FallendorClient() {
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(DoHyFallendor.CRUSHER_TYPE.get(), GeodeCrusherRenderer::new);
        event.registerBlockEntityRenderer(DoHyFallendor.CRACKER_TYPE.get(), GeodeCrackerRenderer::new);
        event.registerBlockEntityRenderer(DoHyFallendor.PANEL_TYPE.get(), StrataPanelRenderer::new);
        event.registerBlockEntityRenderer(DoHyFallendor.SECRET_CHEST_TYPE.get(), SecretChestRenderer::new);
    }

    /** Les ecrans du broyeur (l'etau de la V13) et du concasseur de geodes (sa presse). */
    @SubscribeEvent
    public static void onRegisterScreens(RegisterMenuScreensEvent event) {
        event.<MachineMenu, MachineKitScreen>register(DoHyFallendor.CRACKER_MENU.get(),
                (menu, inventory, title) -> new MachineKitScreen(menu, inventory, title, FallendorScreens.CRACKER));
        event.<MachineMenu, MachineKitScreen>register(DoHyFallendor.CRUSHER_MENU.get(),
                (menu, inventory, title) -> new MachineKitScreen(menu, inventory, title, FallendorScreens.CRUSHER));
    }

    /** Les objets en 3D de la V13 : le type de modele special de leurs objets. */
    @SubscribeEvent
    public static void onRegisterSpecialModels(RegisterSpecialModelRendererEvent event) {
        event.register(BedrockItemRenderer.TYPE, BedrockItemRenderer.Unbaked.MAP_CODEC);
    }

    @SubscribeEvent
    public static void onRegisterExtensions(RegisterClientExtensionsEvent event) {
        armor(event, DoHyFallendor.DIVING_HELMET.get(), "diving_helmet", "diving", HELMET, Set.of());
        armor(event, DoHyFallendor.DIVING_CHESTPLATE.get(), "diving_chestplate", "diving", CHESTPLATE, Set.of());
        armor(event, DoHyFallendor.DIVING_LEGGINGS.get(), "diving_leggings", "diving", LEGGINGS, Set.of());
        armor(event, DoHyFallendor.DIVING_BOOTS.get(), "diving_boots", "diving", BOOTS, Set.of());
        // le casque garde les bouffees de son respirateur, animees comme dans la V13
        armor(event, DoHyFallendor.THERMAL_HELMET.get(), "thermal_helmet", "thermal", HELMET, Set.of());
        armor(event, DoHyFallendor.THERMAL_CHESTPLATE.get(), "thermal_chestplate", "thermal", CHESTPLATE, Set.of());
        armor(event, DoHyFallendor.THERMAL_LEGGINGS.get(), "thermal_leggings", "thermal", LEGGINGS, Set.of());
        armor(event, DoHyFallendor.THERMAL_BOOTS.get(), "thermal_boots", "thermal", BOOTS, Set.of());
        armor(event, DoHyUnderground.GAS_MASK.get(), "gas_mask", "gas_mask", HELMET, Set.of());
    }

    private static void armor(RegisterClientExtensionsEvent event, Item item, String piece, String suit,
                              Set<String> keep, Set<String> hide) {
        event.registerItem(new IClientItemExtensions() {
            @Override
            public Model getHumanoidArmorModel(ItemStack stack, EquipmentClientInfo.LayerType type, Model original) {
                HumanoidModel<HumanoidRenderState> model = FallendorModels.armor(piece, suit, keep, hide);
                if (model instanceof FallendorModels.AnimatedArmor animated) {
                    animated.animate(Util.getMillis());
                }
                return model == null ? original : model;
            }

            @Override
            public Identifier getArmorTexture(ItemStack stack, EquipmentClientInfo.LayerType type,
                                              EquipmentClientInfo.Layer layerInfo, Identifier fallback) {
                return FallendorModels.armor(piece, suit, keep, hide) == null ? fallback
                        : FallendorModels.armorTexture(suit);
            }
        }, item);
    }

    /**
     * La boussole de salle (ou elle pointe), le mur qui s'effondre (la frappe), la descente, l'arrivee
     * dans une strate et la mort dans les grottes, du serveur.
     */
    @SubscribeEvent
    public static void onRegisterPayloads(RegisterClientPayloadHandlersEvent event) {
        event.register(RoomGuide.Target.TYPE, (payload, context) -> RoomCompassHud.accept(payload));
        event.register(PassageCollapse.Strike.TYPE, (payload, context) -> PassageEffects.accept(payload));
        event.register(Descent.Transition.TYPE, (payload, context) -> DescentOverlay.accept(payload));
        event.register(Descent.Arrival.TYPE, (payload, context) -> DiscoveryOverlay.accept(payload));
        event.register(CaveDeath.View.TYPE, (payload, context) -> DeathOverlay.accept(payload));
    }

    @SubscribeEvent
    public static void onRegisterLayers(RegisterGuiLayersEvent event) {
        event.registerAboveAll(Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "fallendor_room_compass"),
                new RoomCompassHud());
        event.registerAboveAll(Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "fallendor_wall_hint"),
                new PassageEffects.Hint());
        event.registerAboveAll(Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "fallendor_strata_unlocked"),
                new PassageEffects.Banner());
        event.registerAboveAll(Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "fallendor_depth"), new DepthHud());
        event.registerAboveAll(Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "fallendor_discovery"),
                new DiscoveryOverlay());
        // la descente couvre tout le reste ; a la mort, l'ecran de mort reste seul
        event.registerAboveAll(Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "fallendor_descent"),
                new DescentOverlay());
        event.registerAboveAll(DeathOverlay.LAYER, new DeathOverlay());
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        RoomCompassHud.accept(RoomGuide.Target.NONE);
    }

    /** Les modeles de la V13 se relisent avec les ressources (F3 + T, pack de ressources). */
    @SubscribeEvent
    public static void onReloadListeners(AddClientReloadListenersEvent event) {
        event.addListener(Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "fallendor_models"),
                (ResourceManagerReloadListener) manager -> {
                    FallendorModels.clear();
                    BedrockItemRenderer.clear();
                    CaveWorldEffects.reload();
                });
    }
}

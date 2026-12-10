package fr.atraxterra.dohy.client;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.boss.EventBossModel;
import fr.atraxterra.dohy.client.boss.EventBossRenderer;
import fr.atraxterra.dohy.client.boss.VolcaniaRenderer;
import fr.atraxterra.dohy.agri.DoHyAgri;
import fr.atraxterra.dohy.client.agri.TractorGeometry;
import fr.atraxterra.dohy.client.agri.TractorModel;
import fr.atraxterra.dohy.client.agri.TractorRenderer;
import fr.atraxterra.dohy.client.hunter.ElephantGeometry;
import fr.atraxterra.dohy.client.hunter.ElephantModel;
import fr.atraxterra.dohy.client.hunter.ElephantRenderer;
import fr.atraxterra.dohy.client.mount.DancarokGeometry;
import fr.atraxterra.dohy.client.mount.DancarokModel;
import fr.atraxterra.dohy.client.mount.DancarokRenderer;
import fr.atraxterra.dohy.client.mount.RavirokGeometry;
import fr.atraxterra.dohy.client.mount.RavirokModel;
import fr.atraxterra.dohy.client.mount.RavirokRenderer;
import fr.atraxterra.dohy.client.mount.TedarokGeometry;
import fr.atraxterra.dohy.client.mount.TedarokModel;
import fr.atraxterra.dohy.client.mount.TedarokRenderer;
import fr.atraxterra.dohy.client.ui.screen.KitChestScreen;
import fr.atraxterra.dohy.client.ui.screen.MachineDesigns;
import fr.atraxterra.dohy.client.ui.screen.MachineKitScreen;
import fr.atraxterra.dohy.client.wither.PalaWitherRenderer;
import fr.atraxterra.dohy.client.wither.ReceptacleHudLayer;
import fr.atraxterra.dohy.palamod.PalaMod;
import fr.atraxterra.dohy.palamod.boss.BossKind;
import fr.atraxterra.dohy.palamod.boss.PalaBosses;
import fr.atraxterra.dohy.palamod.defense.PalaDefense;
import fr.atraxterra.dohy.palamod.fluid.PalaFluids;
import fr.atraxterra.dohy.palamod.golem.PalaGolem;
import fr.atraxterra.dohy.palamod.hunter.PalaHunter;
import fr.atraxterra.dohy.palamod.machine.MachineMenu;
import fr.atraxterra.dohy.palamod.machine.PalaMenus;
import fr.atraxterra.dohy.palamod.mount.PalaMount;
import fr.atraxterra.dohy.palamod.pillage.PalaPillage;
import fr.atraxterra.dohy.palamod.pvp.PalaPvp;
import fr.atraxterra.dohy.palamod.storage.ChestTier;
import fr.atraxterra.dohy.palamod.storage.PalaChestMenu;
import fr.atraxterra.dohy.palamod.storage.PalaStorage;
import fr.atraxterra.dohy.palamod.wither.PalaWithers;
import fr.atraxterra.dohy.palamod.wither.WitherKind;
import fr.atraxterra.dohy.ui.KitMenus;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.renderer.entity.TntRenderer;
import net.minecraft.client.renderer.entity.VindicatorRenderer;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.illager.Vindicator;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterFluidModelsEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.fluid.FluidTintSource;

/**
 * Enregistrements cote client.
 *
 * <p>En 26.2, {@code @EventBusSubscriber} n'a plus ni {@code modid} ni
 * {@code bus} : le bus est deduit du type de l'evenement (un
 * {@code IModBusEvent} part sur le bus du mod), et seule la distribution reste
 * a preciser.
 */
@EventBusSubscriber(Dist.CLIENT)
public final class DoHyClient {

    private DoHyClient() {
    }

    /**
     * L'eau angelique : en 26.2 un fluide se dessine par un modele de fluide
     * enregistre ici, plus par les textures de son type. Les textures portent
     * leur couleur : pas de teinte, comme la lave vanilla. Le voile vu a travers
     * le verre est celui de l'eau.
     */
    @SubscribeEvent
    public static void onRegisterFluidModels(RegisterFluidModelsEvent event) {
        event.register(new FluidModel.Unbaked(
                        new Material(Identifier.fromNamespaceAndPath(PalaMod.NAMESPACE, "block/fluid/angelic_water_still")),
                        new Material(Identifier.fromNamespaceAndPath(PalaMod.NAMESPACE, "block/fluid/angelic_water_flow")),
                        new Material(Identifier.withDefaultNamespace("block/water_overlay")),
                        (FluidTintSource) null),
                PalaFluids.ANGELIC_WATER, PalaFluids.FLOWING_ANGELIC_WATER);
        // La Fake Water : les textures de l'eau sulfurique de PalaMod, deja colorees.
        event.register(new FluidModel.Unbaked(
                        new Material(Identifier.fromNamespaceAndPath(PalaMod.NAMESPACE, "block/fluid/fake_water_still")),
                        new Material(Identifier.fromNamespaceAndPath(PalaMod.NAMESPACE, "block/fluid/fake_water_flow")),
                        new Material(Identifier.withDefaultNamespace("block/water_overlay")),
                        (FluidTintSource) null),
                PalaDefense.FAKE_WATER, PalaDefense.FLOWING_FAKE_WATER);
    }

    /**
     * Le golem gardien, sur le modele du golem de fer ; le Dancarok, sur le sien.
     * La dynamite se dessine comme une boule de neige, par son objet ; les TNT du
     * pillage allumees comme la TNT vanilla, par l'etat de bloc qu'elles portent.
     */
    @SubscribeEvent
    @SuppressWarnings("unchecked")
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(PalaGolem.GUARDIAN_GOLEM.get(), GuardianGolemRenderer::new);
        // Les soldats des nations rivales (lot 22l) : corps humain, textures originales, equipement de leur role.
        event.registerEntityRenderer(fr.atraxterra.dohy.faction.war.DoHyWar.SOLDIER.get(),
                fr.atraxterra.dohy.client.war.SoldierRenderer::new);
        // Les soldats de ta garnison (lot 22n) : les memes corps, a tes couleurs.
        event.registerEntityRenderer(fr.atraxterra.dohy.faction.garrison.DoHyGarrison.SOLDIER.get(),
                fr.atraxterra.dohy.client.war.GarrisonSoldierRenderer::new);
        event.registerEntityRenderer(PalaMount.DANCAROK.get(), DancarokRenderer::new);
        event.registerEntityRenderer(PalaMount.RAVIROK.get(), RavirokRenderer::new);
        event.registerEntityRenderer(PalaMount.TEDAROK.get(), TedarokRenderer::new);
        event.registerEntityRenderer(fr.atraxterra.dohy.palamod.dimminer.PalaDimMiner.MINER_BOSS.get(),
                fr.atraxterra.dohy.client.miner.MinerBossRenderer::new);
        event.registerEntityRenderer(PalaHunter.ELEPHANT.get(), ElephantRenderer::new);
        event.registerEntityRenderer(DoHyAgri.TRACTOR.get(), TractorRenderer::new);
        event.registerEntityRenderer(fr.atraxterra.dohy.farmbot.DoHyFarmBots.FARM_BOT.get(),
                fr.atraxterra.dohy.client.farmbot.FarmBotRenderer::new);
        event.registerEntityRenderer(fr.atraxterra.dohy.arrakis.ArrakisContent.HARVESTER.get(),
                fr.atraxterra.dohy.client.arrakis.HarvesterRenderer::new);
        event.registerEntityRenderer(fr.atraxterra.dohy.arrakis.ArrakisContent.SANDWORM.get(),
                fr.atraxterra.dohy.client.arrakis.SandWormRenderer::new);
        event.registerEntityRenderer(fr.atraxterra.dohy.arrakis.SietchContent.DWELLER.get(),
                fr.atraxterra.dohy.client.arrakis.SietchDwellerRenderer::new);
        // Les guichetiers du spawn : un corps humain habille selon son service.
        event.registerEntityRenderer(fr.atraxterra.dohy.spawn.DoHySpawn.NPC.get(),
                fr.atraxterra.dohy.client.spawn.SpawnNpcRenderer::new);
        // Les caisses des palettes d'armement, dessinees par le coin nord-ouest de chaque groupe.
        event.registerBlockEntityRenderer(fr.atraxterra.dohy.palette.DoHyPalette.TYPE.get(),
                fr.atraxterra.dohy.client.palette.PaletteRenderer::new);
        // Les trones de metier : le modele de ModelJobThrone et le nom grave ; leur siege ne se voit pas.
        event.registerBlockEntityRenderer(fr.atraxterra.dohy.palamod.throne.PalaThrones.THRONE_ENTITY.get(),
                fr.atraxterra.dohy.client.throne.ThroneRenderer::new);
        event.registerEntityRenderer(fr.atraxterra.dohy.palamod.throne.PalaThrones.SEAT.get(),
                net.minecraft.client.renderer.entity.NoopRenderer::new);
        // L'imprimerie : la presse et ses rouleaux, la table d'ecriture et ses plaques.
        event.registerBlockEntityRenderer(fr.atraxterra.dohy.palamod.press.PalaPress.PRINT_PRESS_TYPE.get(),
                fr.atraxterra.dohy.client.press.PrintPressRenderer::new);
        event.registerBlockEntityRenderer(fr.atraxterra.dohy.palamod.press.PalaPress.TYPE_MACHINE_TYPE.get(),
                fr.atraxterra.dohy.client.press.TypeMachineRenderer::new);
        // Le clone dans la cuve de la chambre cryogenique.
        event.registerBlockEntityRenderer(fr.atraxterra.dohy.cryo.DoHyCryo.CHAMBER_TYPE.get(),
                fr.atraxterra.dohy.client.cryo.CryoChamberRenderer::new);
        // Les pieces mobiles des grandes machines de l'agriculture (meule, volant, fouet...).
        event.registerBlockEntityRenderer(fr.atraxterra.dohy.agri.DoHyAgri.SILO_TYPE.get(),
                context -> new fr.atraxterra.dohy.client.agri.machine.BigMachineRenderer<>(context));
        event.registerBlockEntityRenderer(fr.atraxterra.dohy.agri.DoHyAgri.MACHINE_TYPE.get(),
                context -> new fr.atraxterra.dohy.client.agri.machine.BigMachineRenderer<>(context));
        event.registerBlockEntityRenderer(fr.atraxterra.dohy.agri.DoHyAgri.GMO_TYPE.get(),
                context -> new fr.atraxterra.dohy.client.agri.machine.BigMachineRenderer<>(context));
        event.registerEntityRenderer(PalaPillage.DYNAMITE_ENTITY.get(), ThrownItemRenderer::new);
        // TntRenderer est type sur PrimedTnt, dont PalaPrimedTnt herite : le
        // rendu ne lit que l'etat de bloc et la meche, communs aux deux.
        event.registerEntityRenderer((EntityType<PrimedTnt>) (EntityType<?>) PalaPillage.PRIMED_TNT.get(),
                TntRenderer::new);
        // Les boss d'event (lot 22f), sur leurs modeles d'origine ; les rivaux en vindicateurs.
        for (BossKind kind : BossKind.values()) {
            event.registerEntityRenderer(PalaBosses.type(kind), context -> new EventBossRenderer(context, kind));
        }
        event.registerEntityRenderer((EntityType<Vindicator>) (EntityType<?>) PalaBosses.RIVAL_FIGHTER.get(),
                VindicatorRenderer::new);
        event.registerEntityRenderer((EntityType<EnderDragon>) (EntityType<?>) PalaBosses.VOLCANIA.get(),
                VolcaniaRenderer::new);
        // Les withers du pillage : les modeles de PalaWither, le vanilla pour le wither de base et l'amusant.
        for (WitherKind kind : WitherKind.values()) {
            event.registerEntityRenderer((EntityType<WitherBoss>) (EntityType<?>) PalaWithers.type(kind).get(),
                    context -> new PalaWitherRenderer(context, kind));
        }
    }

    /** Le modele du Dancarok, converti de son fichier Bedrock. */
    @SubscribeEvent
    public static void onRegisterLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(DancarokModel.LAYER, DancarokGeometry::createBodyLayer);
        event.registerLayerDefinition(RavirokModel.LAYER, RavirokGeometry::createBodyLayer);
        event.registerLayerDefinition(TedarokModel.LAYER, TedarokGeometry::createBodyLayer);
        event.registerLayerDefinition(fr.atraxterra.dohy.client.miner.MinerBossModel.LAYER,
                fr.atraxterra.dohy.client.miner.MinerBossGeometry::createBodyLayer);
        event.registerLayerDefinition(fr.atraxterra.dohy.client.throne.ThroneGeometry.LAYER,
                fr.atraxterra.dohy.client.throne.ThroneGeometry::createLayer);
        event.registerLayerDefinition(fr.atraxterra.dohy.client.press.PressGeometry.PRESS,
                fr.atraxterra.dohy.client.press.PressGeometry::createPressLayer);
        event.registerLayerDefinition(fr.atraxterra.dohy.client.press.PressGeometry.INK_PLATE,
                fr.atraxterra.dohy.client.press.PressGeometry::createInkPlateLayer);
        event.registerLayerDefinition(fr.atraxterra.dohy.client.press.PressGeometry.PRESS_BOOKS,
                fr.atraxterra.dohy.client.press.PressGeometry::createPressBooksLayer);
        event.registerLayerDefinition(fr.atraxterra.dohy.client.press.PressGeometry.TYPESET,
                fr.atraxterra.dohy.client.press.PressGeometry::createTypesetLayer);
        event.registerLayerDefinition(fr.atraxterra.dohy.client.press.PressGeometry.TYPESET_BASE,
                fr.atraxterra.dohy.client.press.PressGeometry::createTypesetBaseLayer);
        event.registerLayerDefinition(fr.atraxterra.dohy.client.press.PressGeometry.TYPESET_BOOK,
                fr.atraxterra.dohy.client.press.PressGeometry::createTypesetBookLayer);
        event.registerLayerDefinition(ElephantModel.CHILD, ElephantGeometry::createBoneLayer);
        event.registerLayerDefinition(ElephantModel.TEEN, ElephantGeometry::createBoneALayer);
        event.registerLayerDefinition(ElephantModel.ADULT, ElephantGeometry::createBoneBLayer);
        event.registerLayerDefinition(TractorModel.LAYER, TractorGeometry::createBodyLayer);
        event.registerLayerDefinition(fr.atraxterra.dohy.client.agri.machine.BigMachineGeometry.SILO,
                fr.atraxterra.dohy.client.agri.machine.BigMachineGeometry::createSilo);
        event.registerLayerDefinition(fr.atraxterra.dohy.client.agri.machine.BigMachineGeometry.FLOUR_MILL,
                fr.atraxterra.dohy.client.agri.machine.BigMachineGeometry::createFlourMill);
        event.registerLayerDefinition(fr.atraxterra.dohy.client.agri.machine.BigMachineGeometry.BREAD_MACHINE,
                fr.atraxterra.dohy.client.agri.machine.BigMachineGeometry::createBreadMachine);
        event.registerLayerDefinition(fr.atraxterra.dohy.client.agri.machine.BigMachineGeometry.BIOGENERATOR,
                fr.atraxterra.dohy.client.agri.machine.BigMachineGeometry::createBiogenerator);
        event.registerLayerDefinition(fr.atraxterra.dohy.client.agri.machine.BigMachineGeometry.GMO_MACHINE,
                fr.atraxterra.dohy.client.agri.machine.BigMachineGeometry::createGmoMachine);
        event.registerLayerDefinition(fr.atraxterra.dohy.client.farmbot.FarmBotModel.LAYER,
                fr.atraxterra.dohy.client.farmbot.FarmBotModel::createBodyLayer);
        event.registerLayerDefinition(fr.atraxterra.dohy.client.arrakis.HarvesterModel.LAYER,
                fr.atraxterra.dohy.client.arrakis.HarvesterGeometry::createBodyLayer);
        event.registerLayerDefinition(fr.atraxterra.dohy.client.arrakis.SandWormModel.LAYER,
                fr.atraxterra.dohy.client.arrakis.SandWormGeometry::createBodyLayer);
        for (BossKind kind : BossKind.values()) {
            event.registerLayerDefinition(EventBossModel.layer(kind), () -> EventBossModel.definition(kind));
        }
    }

    @SubscribeEvent
    public static void onRegisterGuiLayers(RegisterGuiLayersEvent event) {
        // Le solde est dans la carte de faction du HUD Zephyr (client.hud.StatusCard).
        event.registerAboveAll(
                Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "finder"),
                new FinderHudLayer());
        event.registerAboveAll(
                Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "wither_receptacle"),
                new ReceptacleHudLayer());
        event.registerAboveAll(
                Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "toasts"),
                new fr.atraxterra.dohy.client.ui.ToastLayer());
    }

    /**
     * Associe chaque type de menu a son ecran.
     *
     * <p>Sans cette association, ouvrir la machine n'affiche rien et le joueur
     * reste bloque, souris captee : le serveur a bien ouvert le menu, mais le
     * client n'a pas d'ecran a mettre devant. Rien ne le signale au
     * chargement — c'est le genre de faute qui ne se voit qu'en jeu.
     *
     * <p>Le nom passe en dernier argument est celui de la texture, pas du menu.
     * Les deux coincident ici, et {@code tools/check_assets.py} le verifie.
     *
     * <p><b>Les parametres de type sont ecrits a la main</b>, et il le faut :
     * {@code register} declare {@code <M extends AbstractContainerMenu, U
     * extends Screen & MenuAccess<M>>}, et {@code U} ne se deduit que du type
     * de retour de la lambda — qui est lui-meme une expression a inferer. Sans
     * le temoin, javac rend « cannot infer type-variable(s) M,U ».
     */
    @SubscribeEvent
    public static void onRegisterMenuScreens(RegisterMenuScreensEvent event) {
        machine(event, PalaMenus.COBBLEBREAKER.get(), MachineDesigns.COBBLEBREAKER);
        machine(event, PalaMenus.CRUSHER.get(), MachineDesigns.CRUSHER);
        machine(event, PalaMenus.VOIDSTONE.get(), MachineDesigns.VOIDSTONE);
        machine(event, PalaMenus.PALAFURNACE.get(), MachineDesigns.PALAFURNACE);
        machine(event, PalaMenus.PALAFORGE.get(), MachineDesigns.PALAFORGE);
        machine(event, PalaMenus.GRINDER.get(), MachineDesigns.GRINDER);
        machine(event, PalaMenus.FLOWER_TOTEM.get(), MachineDesigns.FLOWER_TOTEM);
        // La machine a croquettes : l'ecran officiel de GuardianGolem, pas le panneau du kit.
        event.<MachineMenu, fr.atraxterra.dohy.client.ui.screen.GolemFoodScreen>register(
                PalaGolem.FOOD_MACHINE_MENU.get(), fr.atraxterra.dohy.client.ui.screen.GolemFoodScreen::new);
        event.<MachineMenu, fr.atraxterra.dohy.client.ui.screen.GolemBoxScreen>register(
                PalaGolem.GOLEM_BOX_MENU.get(), fr.atraxterra.dohy.client.ui.screen.GolemBoxScreen::new);
        event.<fr.atraxterra.dohy.palamod.golem.GolemMainMenu,
                fr.atraxterra.dohy.client.ui.screen.GolemMainScreen>register(
                PalaGolem.GOLEM_MENU.get(), fr.atraxterra.dohy.client.ui.screen.GolemMainScreen::new);
        event.<fr.atraxterra.dohy.palamod.golem.GolemStorageMenu,
                fr.atraxterra.dohy.client.ui.screen.GolemStorageScreen>register(
                PalaGolem.GOLEM_STORAGE_MENU.get(), fr.atraxterra.dohy.client.ui.screen.GolemStorageScreen::new);
        event.<fr.atraxterra.dohy.palamod.mount.MountInventoryMenu,
                fr.atraxterra.dohy.client.ui.screen.MountInventoryScreen>register(
                fr.atraxterra.dohy.palamod.mount.PalaMount.INVENTORY_MENU.get(),
                fr.atraxterra.dohy.client.ui.screen.MountInventoryScreen::new);
        machine(event, PalaPvp.PALAMACHINE_MENU.get(), MachineDesigns.PALAMACHINE);
        machine(event, fr.atraxterra.dohy.palamod.unlock.PalaUnlocks.ALCHEMY_CREATOR_MENU.get(),
                fr.atraxterra.dohy.client.unlock.UnlockClient.ALCHEMY_CREATOR);
        machine(event, fr.atraxterra.dohy.palamod.hunter.PalaHunter.SPAWNER_CONTROLLER_MENU.get(),
                MachineDesigns.SPAWNER_CONTROLLER);
        machine(event, fr.atraxterra.dohy.palamod.press.PalaPress.PRINT_PRESS_MENU.get(),
                fr.atraxterra.dohy.client.press.PressClient.PRINT_PRESS);
        machine(event, fr.atraxterra.dohy.palamod.press.PalaPress.TYPE_MACHINE_MENU.get(),
                fr.atraxterra.dohy.client.press.PressClient.TYPE_MACHINE);
        event.<MachineMenu, fr.atraxterra.dohy.client.cryo.CryoChamberScreen>register(
                fr.atraxterra.dohy.cryo.DoHyCryo.MENU.get(), fr.atraxterra.dohy.client.cryo.CryoChamberScreen::new);
        for (KitMenus.Use use : KitMenus.Use.values()) {
            event.<ChestMenu, KitChestScreen>register(use.type(),
                    (menu, inventory, title) -> new KitChestScreen(menu, inventory, title, use));
        }
        for (ChestTier tier : ChestTier.values()) {
            event.<PalaChestMenu, PalaChestScreen>register(PalaStorage.menuOf(tier), PalaChestScreen::new);
        }
        event.<fr.atraxterra.dohy.palette.PaletteMenu, fr.atraxterra.dohy.client.palette.PaletteScreen>register(
                fr.atraxterra.dohy.palette.DoHyPalette.MENU.get(), fr.atraxterra.dohy.client.palette.PaletteScreen::new);
        event.<fr.atraxterra.dohy.communaute.CommunityDepositMenu,
                fr.atraxterra.dohy.client.communaute.CommunityDepositScreen>register(
                fr.atraxterra.dohy.communaute.DoHyCommunaute.DEPOSIT_MENU.get(),
                fr.atraxterra.dohy.client.communaute.CommunityDepositScreen::new);
    }

    private static void machine(RegisterMenuScreensEvent event, MenuType<MachineMenu> type,
                                MachineKitScreen.Design design) {
        event.<MachineMenu, MachineKitScreen>register(type,
                (menu, inventory, title) -> new MachineKitScreen(menu, inventory, title, design));
    }
}

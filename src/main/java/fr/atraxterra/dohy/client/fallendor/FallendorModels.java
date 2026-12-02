package fr.atraxterra.dohy.client.fallendor;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.rpg.BedrockHumanoid;
import fr.atraxterra.dohy.client.rpg.BedrockModel;
import fr.atraxterra.dohy.client.rpg.RpgModels;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Les modeles de la V13 (JobsReborn 1.111.1, repris par {@code tools/fallendor_assets.py}) : le
 * concasseur, le broyeur, le panneau des strates, le coffre secret et les armures portees, lus au
 * premier dessin, gardes jusqu'au rechargement des ressources. Un modele illisible est note une fois
 * et n'est plus retente.
 */
public final class FallendorModels {

    static final Identifier CRUSHER_TEXTURE = id("textures/fallendor/geode_crusher.png");
    static final Identifier CRACKER_TEXTURE = id("textures/fallendor/geode_cracker.png");
    static final Identifier PANEL_TEXTURE = id("textures/fallendor/strata_panel.png");
    static final Identifier CHEST_TEXTURE = id("textures/fallendor/secret_chest.png");

    private static Optional<BedrockModel> crusher;
    private static Optional<BedrockModel> cracker;
    private static Optional<BedrockModel> panel;
    private static Optional<BedrockModel> chest;
    private static final Map<String, Optional<HumanoidModel<HumanoidRenderState>>> ARMOR = new HashMap<>();

    private FallendorModels() {
    }

    static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(DoHy.MOD_ID, path);
    }

    static synchronized BedrockModel crusher() {
        if (crusher == null) {
            crusher = Optional.ofNullable(BedrockModel.load(id("fallendor/geode_crusher/model.json"),
                    id("fallendor/geode_crusher/animation.json")));
        }
        return crusher.orElse(null);
    }

    static synchronized BedrockModel cracker() {
        if (cracker == null) {
            cracker = Optional.ofNullable(BedrockModel.load(id("fallendor/geode_cracker/model.json"),
                    id("fallendor/geode_cracker/animation.json")));
        }
        return cracker.orElse(null);
    }

    static synchronized BedrockModel panel() {
        if (panel == null) {
            panel = Optional.ofNullable(BedrockModel.load(id("fallendor/strata_panel/model.json"),
                    id("fallendor/strata_panel/animation.json")));
        }
        return panel.orElse(null);
    }

    static synchronized BedrockModel chest() {
        if (chest == null) {
            chest = Optional.ofNullable(BedrockModel.load(id("fallendor/secret_chest/model.json"),
                    id("fallendor/secret_chest/animation.json")));
        }
        return chest.orElse(null);
    }

    /** La texture d'une armure portee ({@code diving}, {@code thermal}, {@code gas_mask}). */
    static Identifier armorTexture(String suit) {
        return id("textures/fallendor/armor/" + suit + ".png");
    }

    /**
     * Le modele d'une piece d'armure : les os {@code keep} de l'armure {@code suit}, sans ceux de
     * {@code hide} ; nul si son fichier ne se lit pas (l'armure plate reste alors). La combinaison
     * thermique a son animation de la V13 ({@code idle} : les bouffees du respirateur).
     */
    static synchronized HumanoidModel<HumanoidRenderState> armor(String piece, String suit, Set<String> keep,
                                                                 Set<String> hide) {
        return ARMOR.computeIfAbsent(piece, key -> {
            Identifier geometry = id("fallendor/armor/" + suit + ".json");
            if (ANIMATED.contains(suit)) {
                BedrockHumanoid.Animated animated = BedrockHumanoid.buildAnimated(geometry, keep, hide,
                        id("fallendor/armor/" + suit + "_animation.json"), "idle");
                if (animated == null) {
                    return Optional.empty();
                }
                return Optional.of(animated.clip() == null ? new HumanoidModel<HumanoidRenderState>(animated.root())
                        : new AnimatedArmor(animated.root(), animated.clip()));
            }
            ModelPart root = BedrockHumanoid.build(geometry, keep, hide);
            return Optional.ofNullable(root == null ? null : new HumanoidModel<HumanoidRenderState>(root));
        }).orElse(null);
    }

    /** Les armures qui ont une animation de la V13. */
    private static final Set<String> ANIMATED = Set.of("thermal");

    /**
     * Une piece d'armure animee, en boucle. Le jeu la pose juste avant de la dessiner
     * ({@code setupAnim} : la pose de repos, puis celle du joueur sur la tete, le corps et les
     * membres) ; l'animation de la V13 vient par-dessus, a cet instant. NeoForge la donne aussi deja
     * animee ({@link #animate}), pour un dessin qui ne la poserait pas.
     */
    static final class AnimatedArmor extends HumanoidModel<HumanoidRenderState> {

        private final RpgModels.Clip clip;

        AnimatedArmor(ModelPart root, RpgModels.Clip clip) {
            super(root);
            this.clip = clip;
        }

        void animate(long millis) {
            resetPose();
            clip.animation().apply(millis, 1.0f);
        }

        /** La pose du joueur, puis l'animation par-dessus (sinon la pose de repos efface les bouffees). */
        @Override
        public void setupAnim(HumanoidRenderState state) {
            super.setupAnim(state);
            clip.animation().apply(Util.getMillis(), 1.0f);
        }
    }

    /** Au rechargement des ressources. */
    static synchronized void clear() {
        crusher = null;
        cracker = null;
        panel = null;
        chest = null;
        ARMOR.clear();
    }
}

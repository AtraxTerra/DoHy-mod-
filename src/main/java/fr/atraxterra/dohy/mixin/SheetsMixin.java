package fr.atraxterra.dohy.mixin;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Les motifs de banniere et de bouclier, client seulement. Le jeu garde leurs sprites dans deux
 * {@code HashMap} remplies a la premiere demande ({@code getBannerSprite}, {@code getShieldSprite}),
 * faites pour le seul fil du rendu. Vanillate, livre avec CrankShaft, dessine les creatures sur les
 * fils de Flywheel : deux fils qui demandent en meme temps un motif pas encore range font lever une
 * {@code ConcurrentModificationException} a {@code computeIfAbsent}, et le jeu plante
 * (« Flywheel worker task failed », une creature qui tient une banniere en main).
 *
 * <p>Les deux caches deviennent des {@link ConcurrentHashMap}, sures entre fils ; les cles (l'asset
 * du motif) et les sprites ne sont jamais nuls. Rien d'autre ne change.
 */
@Mixin(Sheets.class)
public abstract class SheetsMixin {
    @Shadow
    @Final
    @Mutable
    private static Map<Identifier, SpriteId> BANNER_SPRITES;

    @Shadow
    @Final
    @Mutable
    private static Map<Identifier, SpriteId> SHIELD_SPRITES;

    @Inject(method = "<clinit>", at = @At("TAIL"))
    private static void dohy$cachesSurs(CallbackInfo callback) {
        BANNER_SPRITES = new ConcurrentHashMap<>(BANNER_SPRITES);
        SHIELD_SPRITES = new ConcurrentHashMap<>(SHIELD_SPRITES);
    }
}

package fr.atraxterra.dohy.mixin;

import fr.atraxterra.dohy.nuclear.units.RadUnits;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Les doses en millisieverts dans tout le chat ({@link RadUnits}), client seulement : chaque message
 * qui entre dans le chat, d'ou qu'il vienne (le compteur Geiger de NTM: Cursed l'ecrit lui-meme cote
 * client, sans passer par l'evenement du chat). Convertir deux fois ne change rien.
 *
 * <p>Toutes les variantes de {@code addMessage} ; aucune n'est obligatoire ({@code require = 0}) : si
 * le jeu change ces methodes, le chat garde simplement les unites des mods.
 */
@Mixin(ChatComponent.class)
public abstract class ChatUnitsMixin {

    @ModifyVariable(method = "addMessage", at = @At("HEAD"), argsOnly = true, require = 0)
    private Component dohy$units(Component message) {
        return RadUnits.convert(message);
    }
}

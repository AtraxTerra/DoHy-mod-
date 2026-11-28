package fr.atraxterra.dohy.client.foundry;

import fr.atraxterra.dohy.palamod.foundry.PalaFoundry;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;

/**
 * La musique de la fonderie ({@code FoundryForgeSound} du jar) : en boucle tant que l'ecran est
 * ouvert, plus bas pendant le rituel (0,35 dans le jar), et qui s'eteint en fondu a la fermeture.
 */
final class FoundryMusic extends AbstractTickableSoundInstance {

    /** Le fondu : la part de l'ecart rattrapee a chaque tick (une seconde environ). */
    private static final float FADE = 0.12f;

    private float target = 1.0f;
    private boolean closing;

    FoundryMusic() {
        super(PalaFoundry.MUSIC.get(), SoundSource.MUSIC, SoundInstance.createUnseededRandom());
        this.looping = true;
        this.delay = 0;
        this.relative = true;
        this.attenuation = Attenuation.NONE;
        this.volume = 0.05f;
        this.x = 0.0d;
        this.y = 0.0d;
        this.z = 0.0d;
    }

    /** Le volume vise : 1 en temps normal, plus bas pendant le rituel. */
    void target(float value) {
        target = value;
    }

    void fadeOut() {
        closing = true;
    }

    @Override
    public void tick() {
        float goal = closing ? 0.0f : target;
        volume += (goal - volume) * FADE;
        if (closing && volume < 0.02f) {
            stop();
        }
    }
}

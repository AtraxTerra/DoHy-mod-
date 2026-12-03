package fr.atraxterra.dohy.mixin;

import io.netty.channel.Channel;
import net.minecraft.network.Connection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Le canal d'une connexion : celle d'un coequipier en recoit un en memoire, sans personne au bout. */
@Mixin(Connection.class)
public interface ConnectionAccessor {

    @Mutable
    @Accessor("channel")
    void dohy$setChannel(Channel channel);
}

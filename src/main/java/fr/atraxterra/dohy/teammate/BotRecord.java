package fr.atraxterra.dohy.teammate;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;

import java.util.Optional;
import java.util.UUID;

/**
 * Un coequipier, tel que le serveur s'en souvient : qui il est, a qui il est, ses ordres et ce
 * qu'il a fait. Son inventaire, sa vie et sa position sont ceux d'un joueur : le fichier
 * {@code playerdata} de son UUID, comme pour n'importe qui.
 *
 * @param active connecte (il revient au demarrage du serveur) ; faux une fois renvoye
 * @param talk   parle dans le chat
 * @param away   le releve pris quand le proprietaire s'est deconnecte (le rapport d'absence)
 * @param mind   ce qu'il garde en tete : combien il parle de lui-meme
 */
public record BotRecord(UUID id, String name, UUID owner, String ownerName, Optional<Skin> skin, BotOrder order,
                        Optional<GlobalPos> post, float postYaw, AfkAction afk, boolean active, boolean talk,
                        BotStats stats, Optional<Away> away, long created, BotMind mind) {

    /** Un skin copie d'un compte Minecraft : la propriete signee « textures » de son profil. */
    public record Skin(String from, String value, String signature) {
        static final Codec<Skin> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("from").forGetter(Skin::from),
                Codec.STRING.fieldOf("value").forGetter(Skin::value),
                Codec.STRING.optionalFieldOf("signature", "").forGetter(Skin::signature)
        ).apply(instance, Skin::new));
    }

    /** Ce qu'avait fait le coequipier quand son proprietaire est parti, et quand. */
    public record Away(BotStats stats, long at) {
        static final Codec<Away> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                BotStats.CODEC.fieldOf("stats").forGetter(Away::stats),
                Codec.LONG.fieldOf("at").forGetter(Away::at)
        ).apply(instance, Away::new));
    }

    public static final Codec<BotRecord> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("id").forGetter(BotRecord::id),
            Codec.STRING.fieldOf("name").forGetter(BotRecord::name),
            UUIDUtil.CODEC.fieldOf("owner").forGetter(BotRecord::owner),
            Codec.STRING.optionalFieldOf("owner_name", "").forGetter(BotRecord::ownerName),
            Skin.CODEC.optionalFieldOf("skin").forGetter(BotRecord::skin),
            BotOrder.CODEC.optionalFieldOf("order", BotOrder.FOLLOW).forGetter(BotRecord::order),
            GlobalPos.CODEC.optionalFieldOf("post").forGetter(BotRecord::post),
            Codec.FLOAT.optionalFieldOf("post_yaw", 0.0f).forGetter(BotRecord::postYaw),
            AfkAction.CODEC.optionalFieldOf("afk", AfkAction.NONE).forGetter(BotRecord::afk),
            Codec.BOOL.optionalFieldOf("active", true).forGetter(BotRecord::active),
            Codec.BOOL.optionalFieldOf("talk", true).forGetter(BotRecord::talk),
            BotStats.CODEC.optionalFieldOf("stats", BotStats.NONE).forGetter(BotRecord::stats),
            Away.CODEC.optionalFieldOf("away").forGetter(BotRecord::away),
            Codec.LONG.optionalFieldOf("created", 0L).forGetter(BotRecord::created),
            BotMind.CODEC.optionalFieldOf("mind", BotMind.NONE).forGetter(BotRecord::mind)
    ).apply(instance, BotRecord::new));

    public static BotRecord fresh(UUID id, String name, UUID owner, String ownerName, long now) {
        return new BotRecord(id, name, owner, ownerName, Optional.empty(), BotOrder.FOLLOW, Optional.empty(), 0.0f,
                AfkAction.NONE, true, true, BotStats.NONE, Optional.empty(), now, BotMind.NONE);
    }

    public BotRecord withName(String value) {
        return new BotRecord(id, value, owner, ownerName, skin, order, post, postYaw, afk, active, talk, stats, away,
                created, mind);
    }

    public BotRecord withOwnerName(String value) {
        return new BotRecord(id, name, owner, value, skin, order, post, postYaw, afk, active, talk, stats, away,
                created, mind);
    }

    public BotRecord withSkin(Optional<Skin> value) {
        return new BotRecord(id, name, owner, ownerName, value, order, post, postYaw, afk, active, talk, stats, away,
                created, mind);
    }

    /** Un ordre ; un poste vide garde l'ancien. */
    public BotRecord withOrder(BotOrder value, Optional<GlobalPos> where, float yaw, AfkAction action) {
        return new BotRecord(id, name, owner, ownerName, skin, value, where.isPresent() ? where : post,
                where.isPresent() ? yaw : postYaw, action, active, talk, stats, away, created, mind);
    }

    public BotRecord withActive(boolean value) {
        return new BotRecord(id, name, owner, ownerName, skin, order, post, postYaw, afk, value, talk, stats, away,
                created, mind);
    }

    public BotRecord withTalk(boolean value) {
        return new BotRecord(id, name, owner, ownerName, skin, order, post, postYaw, afk, active, value, stats, away,
                created, mind);
    }

    public BotRecord withStats(BotStats value) {
        return new BotRecord(id, name, owner, ownerName, skin, order, post, postYaw, afk, active, talk, value, away,
                created, mind);
    }

    public BotRecord withAway(Optional<Away> value) {
        return new BotRecord(id, name, owner, ownerName, skin, order, post, postYaw, afk, active, talk, stats, value,
                created, mind);
    }

    public BotRecord withMind(BotMind value) {
        return new BotRecord(id, name, owner, ownerName, skin, order, post, postYaw, afk, active, talk, stats, away,
                created, value);
    }
}

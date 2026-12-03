package fr.atraxterra.dohy.teammate;

import com.mojang.serialization.Codec;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.UnaryOperator;

/** Tous les coequipiers du serveur, gardes sur l'Overworld. */
public record BotBook(List<BotRecord> bots) {

    public static final BotBook NONE = new BotBook(List.of());

    public static final Codec<BotBook> CODEC = BotRecord.CODEC.listOf().xmap(BotBook::new, BotBook::bots);

    public boolean isEmpty() {
        return bots.isEmpty();
    }

    public BotRecord find(UUID id) {
        for (BotRecord bot : bots) {
            if (bot.id().equals(id)) {
                return bot;
            }
        }
        return null;
    }

    public BotRecord ofOwner(UUID owner) {
        for (BotRecord bot : bots) {
            if (bot.owner().equals(owner)) {
                return bot;
            }
        }
        return null;
    }

    public BotRecord named(String name) {
        for (BotRecord bot : bots) {
            if (bot.name().equalsIgnoreCase(name)) {
                return bot;
            }
        }
        return null;
    }

    public BotBook with(BotRecord record) {
        List<BotRecord> next = new ArrayList<>();
        boolean replaced = false;
        for (BotRecord bot : bots) {
            if (bot.id().equals(record.id())) {
                next.add(record);
                replaced = true;
            } else {
                next.add(bot);
            }
        }
        if (!replaced) {
            next.add(record);
        }
        return new BotBook(List.copyOf(next));
    }

    public BotBook update(UUID id, UnaryOperator<BotRecord> change) {
        BotRecord bot = find(id);
        return bot == null ? this : with(change.apply(bot));
    }

    public BotBook without(UUID id) {
        List<BotRecord> next = new ArrayList<>(bots);
        next.removeIf(bot -> bot.id().equals(id));
        return new BotBook(List.copyOf(next));
    }
}

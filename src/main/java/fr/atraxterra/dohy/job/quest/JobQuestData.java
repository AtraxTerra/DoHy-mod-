package fr.atraxterra.dohy.job.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.List;

/**
 * Ou en est un joueur ({@code JobsPlayer} de PalaJobs) : les quetes du jour et leur avancee, le jour
 * de leur tirage, l'assiduite, et les jetons de metier pas encore utilises. Garde a la mort.
 */
public final class JobQuestData {

    /** Une quete du jour : son identifiant dans le fichier, ce qui est fait, si elle est finie. */
    public record QuestState(String id, long progress, boolean done) {
        static final Codec<QuestState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("id").forGetter(QuestState::id),
                Codec.LONG.optionalFieldOf("progress", 0L).forGetter(QuestState::progress),
                Codec.BOOL.optionalFieldOf("done", false).forGetter(QuestState::done)
        ).apply(instance, QuestState::new));
    }

    /**
     * Un jeton ({@code LvlToken}) : son metier et son niveau ; une fois ouvert, sa rarete et les
     * recompenses tirees ({@code pendingRewards}), gardees pour qu'il ne se retire pas en le rouvrant.
     */
    public record Token(String job, int level, String rarity, List<String> offers) {
        static final Codec<Token> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("job").forGetter(Token::job),
                Codec.INT.fieldOf("level").forGetter(Token::level),
                Codec.STRING.optionalFieldOf("rarity", "").forGetter(Token::rarity),
                Codec.STRING.listOf().optionalFieldOf("offers", List.of()).forGetter(Token::offers)
        ).apply(instance, Token::new));

        public boolean opened() {
            return !offers.isEmpty();
        }
    }

    public static final MapCodec<JobQuestData> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.LONG.optionalFieldOf("day", Long.MIN_VALUE).forGetter(data -> data.day),
            QuestState.CODEC.listOf().optionalFieldOf("quests", List.of()).forGetter(data -> List.copyOf(data.quests)),
            Codec.DOUBLE.optionalFieldOf("streak", 0.0d).forGetter(data -> data.streak),
            Token.CODEC.listOf().optionalFieldOf("tokens", List.of()).forGetter(data -> List.copyOf(data.tokens)),
            Codec.BOOL.optionalFieldOf("tokens_given", false).forGetter(data -> data.tokensGiven)
    ).apply(instance, JobQuestData::new));

    private long day;
    private final List<QuestState> quests;
    private double streak;
    private final List<Token> tokens;
    private boolean tokensGiven;

    public JobQuestData() {
        this(Long.MIN_VALUE, List.of(), 0.0d, List.of(), false);
    }

    private JobQuestData(long day, List<QuestState> quests, double streak, List<Token> tokens, boolean tokensGiven) {
        this.day = day;
        this.quests = new ArrayList<>(quests);
        this.streak = streak;
        this.tokens = new ArrayList<>(tokens);
        this.tokensGiven = tokensGiven;
    }

    public boolean isEmpty() {
        return day == Long.MIN_VALUE && quests.isEmpty() && streak == 0.0d && tokens.isEmpty() && !tokensGiven;
    }

    public long day() {
        return day;
    }

    public List<QuestState> quests() {
        return List.copyOf(quests);
    }

    public double streak() {
        return streak;
    }

    public List<Token> tokens() {
        return List.copyOf(tokens);
    }

    public boolean tokensGiven() {
        return tokensGiven;
    }

    public int done() {
        int count = 0;
        for (QuestState quest : quests) {
            if (quest.done()) {
                count++;
            }
        }
        return count;
    }

    void draw(long day, List<String> ids) {
        this.day = day;
        quests.clear();
        for (String id : ids) {
            quests.add(new QuestState(id, 0L, false));
        }
    }

    void replace(int index, QuestState quest) {
        if (index >= 0 && index < quests.size()) {
            quests.set(index, quest);
        }
    }

    void setStreak(double value) {
        streak = value;
    }

    void addToken(Token token) {
        tokens.add(token);
    }

    void setToken(int index, Token token) {
        if (index >= 0 && index < tokens.size()) {
            tokens.set(index, token);
        }
    }

    void removeToken(int index) {
        if (index >= 0 && index < tokens.size()) {
            tokens.remove(index);
        }
    }

    void markTokensGiven() {
        tokensGiven = true;
    }
}

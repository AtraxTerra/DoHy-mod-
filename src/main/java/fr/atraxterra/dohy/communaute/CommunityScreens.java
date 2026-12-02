package fr.atraxterra.dohy.communaute;

import fr.atraxterra.dohy.spawn.SpawnApi;
import fr.atraxterra.dohy.ui.view.UiNet;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * L'ecran d'un evenement communautaire, cote serveur ({@code PalaCommunityEventManager.openGui}) :
 * la vue, et ses actions : « deposit » ouvre le depot ({@code /pce deposit}), « claim » reclame un
 * palier commun ({@code /pce claim}).
 */
public final class CommunityScreens {

    private CommunityScreens() {
    }

    /** Ouvre l'ecran de l'evenement en cours ; sans evenement, dit quand vient le prochain. */
    public static void open(ServerPlayer player) {
        Optional<CommunityEvents.Edition> running = CommunityEvents.running();
        if (running.isEmpty()) {
            CommunityEvents.settle(player);
            UiNet.close(player);
            player.sendSystemMessage(Component.literal(CommunityEvents.nothingRunning()).withStyle(ChatFormatting.GOLD));
            return;
        }
        UiNet.show(player, view(player, running.get()));
    }

    public static CommunityView view(ServerPlayer player, CommunityEvents.Edition edition) {
        CommunityEvent event = edition.event();
        CommunityProgress data = CommunityEvents.progress(player, edition);
        List<Integer> carried = CommunityEvents.carried(player, event);
        List<CommunityView.Target> targets = new ArrayList<>();
        for (int index = 0; index < event.targets().size(); index++) {
            CommunityEvent.Target target = event.targets().get(index);
            int count = carried.get(index);
            target.item().ifPresent(item -> targets.add(new CommunityView.Target(new ItemStack(item), target.points(),
                    count)));
        }
        List<CommunityView.Step> playerSteps = new ArrayList<>();
        for (int index = 0; index < event.playerSteps().size(); index++) {
            CommunityEvent.PlayerStep step = event.playerSteps().get(index);
            playerSteps.add(new CommunityView.Step("", step.percent(), 0, step.reward().money(),
                    step.reward().shown(), data.rewarded(index)));
        }
        List<CommunityView.Step> commonSteps = new ArrayList<>();
        for (CommunityEvent.CommonStep step : event.commonSteps()) {
            commonSteps.add(new CommunityView.Step(step.id(), step.percent(), step.required(), step.reward().money(),
                    step.reward().shown(), data.claimed(step.id())));
        }
        var today = CommunityEvents.today();
        int daysLeft = (int) Math.max(1L, ChronoUnit.DAYS.between(today, edition.end()) + 1L);
        return new CommunityView(event.id(), event.name(), event.phrase(), event.instructions(), event.theme(),
                event.color(), event.titleColor(), event.titleShadow(), CommunityEvents.dates(edition), daysLeft,
                event.perPlayer(), event.total(), data.progress(), CommunityEvents.village(edition, today),
                CommunityEvents.community(player.level().getServer(), edition, today), SpawnApi.inSpawn(player),
                List.copyOf(targets), List.copyOf(playerSteps), List.copyOf(commonSteps));
    }

    /** Les actions de l'ecran : le depot, et la reclamation d'un palier commun. */
    public static void handle(ServerPlayer player, UiNet.Action action) {
        Optional<CommunityEvents.Edition> running = CommunityEvents.running();
        if (running.isEmpty()) {
            open(player);
            return;
        }
        switch (action.verb()) {
            case "deposit" -> {
                String refusal = CommunityEvents.refusal(player, running.get());
                if (refusal != null) {
                    player.sendSystemMessage(Component.literal(refusal).withStyle(ChatFormatting.RED));
                    return;
                }
                CommunityDepositMenu.open(player, running.get());
            }
            case "claim" -> {
                String refusal = CommunityEvents.claim(player, action.argument());
                if (refusal != null) {
                    player.sendSystemMessage(Component.literal(refusal).withStyle(ChatFormatting.RED));
                }
                open(player);
            }
            default -> {
            }
        }
    }
}

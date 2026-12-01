package fr.atraxterra.dohy.palamod.smeltery;

import fr.atraxterra.dohy.palamod.godpickaxe.GodPickaxeEvents;
import fr.atraxterra.dohy.world.PlacedBlocks;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Les effets des outils du grinder.
 *
 * <ul>
 *   <li><b>fusion</b> (marteau en paladium) : chaque objet lache par un bloc
 *       sort cuit, s'il a une recette de four ; sinon il sort tel quel. Ce qui
 *       sort cuit rapporte comme au four : l'XP de cuisson des metiers, et l'XP
 *       verte de la recette (demande du 2026-11-21), lachee par le bloc avec la
 *       sienne ;</li>
 *   <li><b>flamme</b> : la cible brule 10 secondes. <b>Ecart</b> : la fastsword
 *       de PalaMod l'enflammait 200 secondes ({@code sipush 200}, contre
 *       {@code bipush 10} pour la broadsword) — des ticks pris pour des
 *       secondes ; les deux brulent ici 10 secondes ;</li>
 *   <li><b>recul</b> : un demi-bloc de recul par niveau, en plus du coup ;</li>
 *   <li><b>fastsword</b> : Celerite IV tenue en main, et une invulnerabilite
 *       de 18 ticks au lieu de 20 pour la cible.</li>
 * </ul>
 * La fortune passe par l'enchantement Fortune que le grinder pose sur le
 * marteau : c'est la fortune vanilla, pour tout ce que sa table de butin
 * multiplie (charbon, diamant, fer brut...).
 *
 * <p><b>Correction du 2026-11-29</b> (« le modificateur fortune sur le hammer
 * ne fonctionne pas ») : les minerais de PalaMod (paladium, titane, amethyste,
 * findium, trixium) se lachent eux-memes, et la Fortune vanilla ne multiplie
 * pas un bloc qui se lache lui-meme : elle n'y faisait rien, fusion ou non,
 * alors que le succes « minerai duplique » se comptait. Le marteau leur
 * applique maintenant la formule des minerais du vanilla ({@link #fortune}) :
 * x1,33 en moyenne en Fortune I, x1,75 en II, x2,2 en III. Avec la fusion, ce
 * sont autant de lingots. Sans fusion, seulement sur un minerai naturel : un
 * minerai pose qui rendrait plusieurs minerais se multiplierait sans fin.
 */
@EventBusSubscriber
public final class SmelteryEvents {

    private static final float FLAME_SECONDS = 10.0f;
    private static final double KNOCKBACK_PER_LEVEL = 0.5d;
    /** {@code field_70172_ad = 18} : l'invulnerabilite laissee a la cible. */
    private static final int FASTSWORD_INVULNERABILITY = 18;
    /** {@code new PotionEffect(haste, 1, 3)} : Celerite IV. */
    private static final int HASTE_AMPLIFIER = 3;

    private SmelteryEvents() {
    }

    @SubscribeEvent
    public static void onBlockDrops(BlockDropsEvent event) {
        ItemStack tool = event.getTool();
        if (!(tool.getItem() instanceof HammerItem hammer) || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        boolean smelt = hammer.modifiable() && PalaSmeltery.modifiers(tool).level(GrinderModifier.SMELT) > 0;
        fortune(event, level, hammer, tool, smelt);
        if (!smelt) {
            return;
        }
        // Les succes : un minerai « duplique » par un marteau fortune et fusion ({@code HammerDuplicateAchievement}).
        if (event.getBreaker() instanceof ServerPlayer player && PalaSmeltery.modifiers(tool).level(GrinderModifier.FORTUNE) > 0
                && event.getState().is(fr.atraxterra.dohy.palamod.achievement.Achievements.ORES)) {
            fr.atraxterra.dohy.palamod.achievement.Achievements.count(player, "hammer:duplicate", 1);
            fr.atraxterra.dohy.palamod.achievement.Achievements.count(player, "hammer:duplicate:"
                    + net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(event.getState().getBlock()), 1);
        }
        float experience = 0.0f;
        for (ItemEntity drop : event.getDrops()) {
            ItemStack stack = drop.getItem();
            SingleRecipeInput input = new SingleRecipeInput(stack.copyWithCount(1));
            var recipe = level.recipeAccess().getRecipeFor(RecipeType.SMELTING, input, level);
            ItemStack smelted = recipe.map(holder -> holder.value().assemble(input)).orElse(ItemStack.EMPTY);
            if (!smelted.isEmpty()) {
                int count = Math.min(smelted.getMaxStackSize(), smelted.getCount() * stack.getCount());
                drop.setItem(smelted.copyWithCount(count));
                // L'XP verte du four : celle de la recette, pour chaque objet fondu.
                int smelts = Math.min(stack.getCount(), (count + smelted.getCount() - 1) / smelted.getCount());
                experience += smelts * recipe.get().value().experience();
                // Fondu sur place : l'XP de cuisson des metiers, comme au four (bareme de Bedrock).
                if (event.getBreaker() instanceof ServerPlayer smelter) {
                    fr.atraxterra.dohy.job.JobXpEvents.smelted(smelter, smelted, count);
                }
            }
        }
        event.setDroppedExperience(event.getDroppedExperience() + furnaceExperience(level, experience));
    }

    /**
     * La Fortune du marteau sur un minerai qui se lache lui-meme : chaque objet qui est le bloc
     * casse est multiplie par {@code 1 + max(0, r - 1)}, {@code r} tire entre 0 et Fortune + 1 —
     * la formule {@code ore_drops} du vanilla, celle qu'il applique au fer brut. Le niveau est le
     * plus haut de l'enchantement et du modificateur du grinder. Rien avec le Toucher de soie :
     * ce serait multiplier des minerais du vanilla, des blocs qui se reposent.
     */
    private static void fortune(BlockDropsEvent event, ServerLevel level, HammerItem hammer, ItemStack tool,
                                boolean smelt) {
        BlockState state = event.getState();
        if (!state.is(GodPickaxeEvents.MINERALS) || event.getDrops().isEmpty()) {
            return;
        }
        var enchantments = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        int fortune = enchantments.get(Enchantments.FORTUNE)
                .map(holder -> EnchantmentHelper.getItemEnchantmentLevel(holder, tool)).orElse(0);
        if (hammer.modifiable()) {
            fortune = Math.max(fortune, PalaSmeltery.modifiers(tool).level(GrinderModifier.FORTUNE));
        }
        if (fortune <= 0 || enchantments.get(Enchantments.SILK_TOUCH)
                .map(holder -> EnchantmentHelper.getItemEnchantmentLevel(holder, tool) > 0).orElse(false)) {
            return;
        }
        // Sans fusion, le minerai sort tel quel : un minerai pose ne doit pas se multiplier.
        if (!smelt && PlacedBlocks.wasPlayerPlaced(event)) {
            return;
        }
        Item self = state.getBlock().asItem();
        for (ItemEntity drop : event.getDrops()) {
            ItemStack stack = drop.getItem();
            if (!stack.is(self)) {
                continue;
            }
            int bonus = Math.max(0, level.getRandom().nextInt(fortune + 2) - 1);
            if (bonus > 0) {
                drop.setItem(stack.copyWithCount(Math.min(stack.getMaxStackSize(), stack.getCount() * (bonus + 1))));
            }
        }
    }

    /**
     * L'XP verte que rendrait le four pour ces cuissons : la partie entiere, plus un point avec la
     * probabilite de la partie decimale ({@code AbstractFurnaceBlockEntity.createExperience}) —
     * un lingot de fer (0,7) donne un point sept fois sur dix.
     */
    public static int furnaceExperience(ServerLevel level, float experience) {
        if (experience <= 0.0f) {
            return 0;
        }
        int points = (int) Math.floor(experience);
        float rest = experience - points;
        return rest > 0.0f && level.getRandom().nextFloat() < rest ? points + 1 : points;
    }

    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Post event) {
        if (!(event.getSource().getEntity() instanceof Player attacker) || event.getInflictedDamage() <= 0.0f) {
            return;
        }
        ItemStack weapon = attacker.getMainHandItem();
        if (!(weapon.getItem() instanceof GrinderSwordItem sword)) {
            return;
        }
        LivingEntity target = event.getEntity();
        if (!sword.broad()) {
            target.invulnerableTime = Math.min(target.invulnerableTime, FASTSWORD_INVULNERABILITY);
        }
        if (!sword.modifiable()) {
            return;
        }
        ToolModifiers modifiers = PalaSmeltery.modifiers(weapon);
        if (modifiers.level(GrinderModifier.FLAME) > 0) {
            target.igniteForSeconds(FLAME_SECONDS);
        }
        int knockback = modifiers.level(GrinderModifier.KNOCKBACK);
        if (knockback > 0) {
            double yaw = Math.toRadians(attacker.getYRot());
            target.knockback(KNOCKBACK_PER_LEVEL * knockback, Math.sin(yaw), -Math.cos(yaw),
                    event.getSource(), event.getInflictedDamage());
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
                || !(player.getMainHandItem().getItem() instanceof GrinderSwordItem sword) || sword.broad()) {
            return;
        }
        MobEffectInstance current = player.getEffect(MobEffects.HASTE);
        if (current == null || (current.getAmplifier() <= HASTE_AMPLIFIER && current.getDuration() < 5)) {
            player.addEffect(new MobEffectInstance(MobEffects.HASTE, 10, HASTE_AMPLIFIER, true, false, false));
        }
    }
}

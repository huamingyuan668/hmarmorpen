package com.huamingyuan.hmarmorpen.mixin;

import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.entity.EntityKineticBullet;
import com.tacz.guns.resource.index.CommonGunIndex;
import com.tacz.guns.resource.pojo.data.gun.GunData;
import com.tacz.guns.util.AttachmentDataUtils;
import me.muksc.tacztweaks.data.BulletInteraction;
import me.muksc.tacztweaks.data.manager.BulletInteractionManager;
import me.muksc.tacztweaks.mixininterface.features.EntityKineticBulletExtension;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.common.TierSortingRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * 用「实际护甲穿透（含配件加成）」动态决定子弹的破坏档位和贯穿能力。
 *
 * 档位：木镐 / 石镐 / 铁镐 / 钻石镐（按 armor_ignore：10% / 30% / 50% / 70% 分界）。
 * 每种子弹档位对不同硬度的方块有独立的贯穿数量上限和伤害衰减；伤害按每穿一块乘一次衰减系数。
 */
@Mixin(targets = "me.muksc.tacztweaks.data.manager.BulletInteractionManager", remap = false)
public abstract class BulletInteractionManagerMixin {

    private static final int HM_TIER_NONE = -1;
    private static final int HM_TIER_WOOD = 0;
    private static final int HM_TIER_STONE = 1;
    private static final int HM_TIER_IRON = 2;
    private static final int HM_TIER_DIAMOND = 3;

    @Unique
    private static EntityKineticBullet hm$currentBullet;

    @Unique
    private static BlockState hm$currentState;

    /** 每发子弹、每种方块档位已经贯穿了多少块 */
    @Unique
    private static Map<EntityKineticBullet, int[]> hm$pierceCounts;

    @Inject(method = "handleBlockInteraction", at = @At("HEAD"), remap = false)
    private void hm$captureBullet(EntityKineticBullet bullet, BlockHitResult hitResult,
                                  BlockState blockState,
                                  CallbackInfoReturnable<BulletInteractionManager.InteractionResult> cir) {
        hm$currentBullet = bullet;
        hm$currentState = blockState;
    }

    @Inject(method = "handleBlockInteraction", at = @At("RETURN"), remap = false)
    private void hm$countPierce(EntityKineticBullet bullet, BlockHitResult hitResult,
                                BlockState blockState,
                                CallbackInfoReturnable<BulletInteractionManager.InteractionResult> cir) {
        BulletInteractionManager.InteractionResult result = cir.getReturnValue();
        if (result == null || !result.getPierce()) {
            return;
        }
        if (hm$isWool(blockState)) {
            return;
        }
        int blockTier = hm$blockTierIndex(blockState);
        if (blockTier == HM_TIER_NONE) {
            return;
        }
        hm$counts(bullet)[blockTier]++;
    }

    @Redirect(
            method = "handleBlockInteraction",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraftforge/common/TierSortingRegistry;isCorrectTierForDrops(Lnet/minecraft/world/item/Tier;Lnet/minecraft/world/level/block/state/BlockState;)Z"),
            remap = false
    )
    private boolean hm$dynamicTierCheck(Tier dataPackTier, BlockState state) {
        EntityKineticBullet bullet = hm$currentBullet;
        if (bullet == null) {
            return TierSortingRegistry.isCorrectTierForDrops(dataPackTier, state);
        }

        if (hm$isWool(state)) {
            // 羊毛不破坏，子弹直接穿过去
            return false;
        }
        if (hm$isProtectedBlock(state)) {
            return false;
        }

        Double armorIgnore;
        try {
            armorIgnore = hm$armorIgnoreOf(bullet);
        } catch (Throwable t) {
            armorIgnore = null;
        }

        if (armorIgnore == null) {
            // 算不出来时退回数据包档位
            return TierSortingRegistry.isCorrectTierForDrops(dataPackTier, state);
        }
        if (armorIgnore <= 0.0D) {
            // 0.0 的是数据包里单独写的爆炸武器（火箭筒等），保留原档位
            return TierSortingRegistry.isCorrectTierForDrops(dataPackTier, state);
        }

        Tier dynamicTier = hm$tierFor(armorIgnore);
        if (dynamicTier == null) {
            // 0 < 穿透 < 0.10：不能穿方块
            return false;
        }
        return TierSortingRegistry.isCorrectTierForDrops(dynamicTier, state);
    }

    /**
     * 动态决定这一块能不能继续贯穿，以及贯穿后伤害乘多少。
     * 真正的“贯穿成功”计数在 hm$countPierce 里按方块档位分开记。
     */
    @Redirect(
            method = "handleBlockInteraction",
            at = @At(value = "INVOKE",
                    target = "Lme/muksc/tacztweaks/data/BulletInteraction$Block;getPierce()Lme/muksc/tacztweaks/data/BulletInteraction$Pierce;",
                    ordinal = 0),
            remap = false
    )
    private BulletInteraction.Pierce hm$dynamicPierce(BulletInteraction.Block block) {
        EntityKineticBullet bullet = hm$currentBullet;
        BlockState state = hm$currentState;
        if (bullet == null || state == null) {
            return block.getPierce();
        }

        if (hm$isWool(state)) {
            // 所有子弹直接穿过羊毛，不消耗贯穿次数，也不减伤害
            return new BulletInteraction.Pierce.Default(false, 0.0F, 1.0F, false);
        }

        Double armorIgnore;
        try {
            armorIgnore = hm$armorIgnoreOf(bullet);
        } catch (Throwable t) {
            armorIgnore = null;
        }
        if (armorIgnore == null || armorIgnore <= 0.0D) {
            return block.getPierce();
        }

        int gunTier = hm$tierIndex(hm$tierFor(armorIgnore));
        int blockTier = hm$blockTierIndex(state);
        if (gunTier == HM_TIER_NONE || blockTier == HM_TIER_NONE) {
            return block.getPierce();
        }

        int limit = hm$pierceLimit(gunTier, blockTier);
        if (limit <= 0) {
            return block.getPierce();
        }
        if (hm$counts(bullet)[blockTier] >= limit) {
            // 这一档已经穿满，子弹停在这里
            return block.getPierce();
        }

        float factor = hm$pierceDamageFactor(gunTier, blockTier);
        return new BulletInteraction.Pierce.Default(true, 0.0F, factor, false);
    }

    /** 该子弹档位对某种方块档位最多能穿过几块 */
    @Unique
    private static int hm$pierceLimit(int gunTier, int blockTier) {
        if (gunTier == HM_TIER_STONE) {
            if (blockTier == HM_TIER_WOOD) return 1;
        } else if (gunTier == HM_TIER_IRON) {
            if (blockTier == HM_TIER_STONE) return 1;
            if (blockTier == HM_TIER_WOOD) return 4;
        } else if (gunTier == HM_TIER_DIAMOND) {
            if (blockTier == HM_TIER_IRON) return 3;
            if (blockTier == HM_TIER_STONE) return 5;
            if (blockTier == HM_TIER_WOOD) return 8;
        }
        return 0;
    }

    /** 每贯穿一块该档位方块后，子弹伤害要乘的系数（“每次都乘”） */
    @Unique
    private static float hm$pierceDamageFactor(int gunTier, int blockTier) {
        if (gunTier == HM_TIER_STONE) {
            if (blockTier == HM_TIER_WOOD) return 0.25F;   // -75%
        } else if (gunTier == HM_TIER_IRON) {
            if (blockTier == HM_TIER_STONE) return 0.55F;  // -45%
            if (blockTier == HM_TIER_WOOD) return 0.75F;   // -25%
        } else if (gunTier == HM_TIER_DIAMOND) {
            if (blockTier == HM_TIER_IRON) return 0.67F;   // -33%
            if (blockTier == HM_TIER_STONE) return 0.82F;  // -18%
            if (blockTier == HM_TIER_WOOD) return 0.94F;   // -6%
        }
        return 1.0F;
    }

    @Unique
    private static int hm$tierIndex(Tier tier) {
        if (tier == Tiers.WOOD) return HM_TIER_WOOD;
        if (tier == Tiers.STONE) return HM_TIER_STONE;
        if (tier == Tiers.IRON) return HM_TIER_IRON;
        if (tier == Tiers.DIAMOND) return HM_TIER_DIAMOND;
        return HM_TIER_NONE;
    }

    @Unique
    private static int hm$blockTierIndex(BlockState state) {
        if (TierSortingRegistry.isCorrectTierForDrops(Tiers.WOOD, state)) return HM_TIER_WOOD;
        if (TierSortingRegistry.isCorrectTierForDrops(Tiers.STONE, state)) return HM_TIER_STONE;
        if (TierSortingRegistry.isCorrectTierForDrops(Tiers.IRON, state)) return HM_TIER_IRON;
        if (TierSortingRegistry.isCorrectTierForDrops(Tiers.DIAMOND, state)) return HM_TIER_DIAMOND;
        return HM_TIER_NONE;
    }

    @Unique
    private static int[] hm$counts(EntityKineticBullet bullet) {
        Map<EntityKineticBullet, int[]> map = hm$pierceCounts;
        if (map == null) {
            map = new WeakHashMap<>();
            hm$pierceCounts = map;
        }
        int[] counts = map.get(bullet);
        if (counts == null) {
            counts = new int[4];
            map.put(bullet, counts);
        }
        return counts;
    }

    @Unique
    private static boolean hm$isWool(BlockState state) {
        return state.is(BlockTags.WOOL);
    }

    /**
     * 只保护真正不可破坏的结构方块；黑曜石、矿物块、矿石等交给档位规则。
     */
    @Unique
    private static boolean hm$isProtectedBlock(BlockState state) {
        return state.is(Blocks.BEDROCK)
                || state.is(Blocks.BARRIER)
                || state.is(Blocks.COMMAND_BLOCK)
                || state.is(Blocks.CHAIN_COMMAND_BLOCK)
                || state.is(Blocks.REPEATING_COMMAND_BLOCK)
                || state.is(Blocks.STRUCTURE_BLOCK)
                || state.is(Blocks.JIGSAW);
    }

    @Unique
    private static Double hm$armorIgnoreOf(EntityKineticBullet bullet) {
        if (!(bullet instanceof EntityKineticBulletExtension ext)) {
            return null;
        }
        ItemStack gunStack = ext.tacztweaks$getGunStack();
        if (gunStack == null || gunStack.isEmpty()) {
            return null;
        }
        CommonGunIndex index = TimelessAPI.getCommonGunIndex(bullet.getGunId()).orElse(null);
        if (index == null) {
            return null;
        }
        GunData gunData = index.getGunData();
        if (gunData == null) {
            return null;
        }
        return AttachmentDataUtils.getArmorIgnoreWithAttachment(gunStack, gunData);
    }

    @Unique
    private static Tier hm$tierFor(double armorIgnore) {
        if (armorIgnore >= 0.70D) {
            return Tiers.DIAMOND;
        }
        if (armorIgnore >= 0.50D) {
            return Tiers.IRON;
        }
        if (armorIgnore >= 0.30D) {
            return Tiers.STONE;
        }
        if (armorIgnore >= 0.10D) {
            return Tiers.WOOD;
        }
        return null;
    }
}

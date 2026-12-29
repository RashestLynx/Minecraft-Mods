package dev.flintfall;

import net.minecraft.client.Minecraft;
import java.util.Map;
import net.minecraft.core.*;
import net.minecraft.sounds.*;
import dev.livingseasons.age.Ages;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.*;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.level.*;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

public final class ModEvents {
    /** Which knapping/forming material an item is, or null. */
    static String material(ItemStack s) {
        if (s.is(Items.FLINT)) return "flint";
        if (s.is(Items.CLAY_BALL)) return "clay";
        return s.is(Flintfall.item("loose_stone")) ? "stone" : null;
    }

    /** Everything Flintfall listens to. */
    static void init() {
        Ents e = new Ents(); Story.attributes(e); Frost.attributes(e); Beasts.attributes(e); Beasts.placements(e); Deep.attributes(e); Deep.placements(e); Wilds.Setup.attributes(e); Wilds.Setup.placement(e);
        Deep.payloads();
        CommandRegistrationCallback.EVENT.register((d, r, env) -> Wilds.commands(d));
        ServerTickEvents.END_WORLD_TICK.register(l -> { Wilds.world(l); Deep.rifts(l); });
        ServerTickEvents.END_SERVER_TICK.register(s -> { for (ServerPlayer p : s.getPlayerList().getPlayers()) { Homestead.inventory(p); Deep.second(p); } });
        ServerPlayConnectionEvents.JOIN.register((h, s, server) -> Deep.joined(h.player));
        ServerPlayerEvents.AFTER_RESPAWN.register((was, is, alive) -> Deep.respawned(is, !alive));
        ServerLivingEntityEvents.AFTER_DEATH.register((who, s) -> { Deep.killed(who, s); if (s.getEntity() instanceof Player) Homestead.died(who); });
        UseEntityCallback.EVENT.register((p, l, h, at, hit) -> p.isSpectator() ? InteractionResult.PASS : Cellar.milk(p, l, h, at));
        UseBlockCallback.EVENT.register(ModEvents::rightClick);
        PlayerBlockBreakEvents.AFTER.register((w, p, pos, s, be) -> { if (w instanceof ServerLevel l && !p.isCreative()) { grass(l, p, pos, s); Deep.loot(l, p, pos, s); } if (w instanceof ServerLevel l && p instanceof ServerPlayer sp) scythe(l, sp, pos, s); });
        // In the Stone Age animals leave a raw hide, and leather has to be made of it.
        LootTableEvents.MODIFY_DROPS.register((table, c, drops) -> { if (table.is(k -> k.identifier().getPath().startsWith("entities/")) && c.getOptionalParameter(LootContextParams.LAST_DAMAGE_PLAYER) instanceof Player p && Ages.stone(p)) drops.removeIf(s -> s.is(Items.LEATHER)); });
    }

    static InteractionResult rightClick(Player p, Level l, InteractionHand hand, BlockHitResult hit) {
        ItemStack s = p.getItemInHand(hand); BlockPos on = hit.getBlockPos(); BlockState at = l.getBlockState(on);
        if (p.isSpectator()) return InteractionResult.PASS;
        // Our work blocks need sneak-clicks too, which Minecraft normally keeps from blocks.
        if (at.getBlock() instanceof ModBlocks.Worksite) {
            if (!p.isSecondaryUseActive()) return InteractionResult.PASS;
            InteractionResult r = at.useItemOn(s, l, p, hand, hit);
            return r instanceof InteractionResult.TryEmptyHandInteraction ? hand == InteractionHand.MAIN_HAND ? at.useWithoutItem(l, p, hit) : InteractionResult.PASS : r;
        }
        Deep.inspect(p, l, hand, on);
        if (hand != InteractionHand.MAIN_HAND || !p.isSecondaryUseActive() || s.isEmpty() || hit.getDirection() != Direction.UP || !p.mayBuild()) return InteractionResult.PASS;
        BlockPos pos = on.above();
        if (at.canBeReplaced() || !at.isFaceSturdy(l, on, Direction.UP) || !l.getBlockState(pos).canBeReplaced() || !l.getFluidState(pos).isEmpty()) return InteractionResult.PASS;
        return start(l, p, s, pos) ? InteractionResult.SUCCESS : InteractionResult.PASS;
    }

    static boolean start(Level l, Player p, ItemStack s, BlockPos pos) {
        String mat = material(s);
        BlockState put = mat != null ? Flintfall.WORKPIECE.get().defaultBlockState()
            : s.is(Flintfall.item("dry_grass")) ? Flintfall.FIREPIT.get().defaultBlockState()
            : ModBlocks.fired(s) != null ? Flintfall.KILN.get().defaultBlockState() : null;
        if (put == null) return false;
        if (l.isClientSide()) return true;
        l.setBlock(pos, put, 3);
        l.playSound(null, pos, put.getSoundType().getPlaceSound(), SoundSource.BLOCKS, 0.8f, 1);
        var be = l.getBlockEntity(pos);
        if (be instanceof ModBlocks.WorkpieceBE w) { w.begin(mat); s.consume(1, p); w.tell(p); }
        else if (be instanceof ModBlocks.KilnBE k) k.add(s, p);
        else { s.consume(1, p); p.displayClientMessage(Flintfall.msg("firepit_build", 0), true); }
        return true;
    }

    /** A knife finds flax among the grass, and cuts reeds for weaving. */
    static void grass(ServerLevel l, Player p, BlockPos at, BlockState s) {
        if (!p.getMainHandItem().is(Flintfall.KNIVES)) return;
        if (s.is(Blocks.SUGAR_CANE)) Block.popResource(l, at, new ItemStack(Flintfall.item("dry_grass"), 2));
        else if ((s.is(Blocks.SHORT_GRASS) || s.is(Blocks.FERN) || s.is(Blocks.TALL_GRASS) || s.is(Blocks.LARGE_FERN)) && l.random.nextInt(8) == 0) Block.popResource(l, at, new ItemStack(Flintfall.item("flax_seeds")));
    }

    private static boolean mowing;
    static void scythe(ServerLevel l, ServerPlayer p, BlockPos at, BlockState s) {
        ItemStack t = p.getMainHandItem(); if (mowing || !t.is(Flintfall.SCYTHES) || !plant(s)) return;
        mowing = true;
        try { for (BlockPos q : BlockPos.betweenClosed(at.offset(-1, 0, -1), at.offset(1, 0, 1))) if (!q.equals(at) && plant(l.getBlockState(q))) p.gameMode.destroyBlock(q.immutable()); } finally { mowing = false; }
        if (!p.isCreative()) t.hurtAndBreak(1, p, net.minecraft.world.entity.EquipmentSlot.MAINHAND);
    }
    /** Grass, and crops only once they are ripe. */
    private static boolean plant(BlockState s) { return s.getBlock() instanceof CropBlock c ? c.isMaxAge(s) : s.is(Blocks.SHORT_GRASS) || s.is(Blocks.TALL_GRASS) || s.is(Blocks.FERN) || s.is(Blocks.LARGE_FERN); }
}

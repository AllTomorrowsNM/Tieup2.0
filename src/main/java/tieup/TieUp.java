package tieup;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.ChainBlock;

import java.util.*;

public class TieUp implements ModInitializer {
    public static final Identifier ID = Identifier.fromNamespaceAndPath("tieup", "tied");
    private static final int STRUGGLES_NEEDED = 120;
    private static final int MAX_TICKS = 20 * 60 * 5; // 5 minutes

    public static final Identifier BLINDFOLD = Identifier.fromNamespaceAndPath("tieup", "blindfold");
    public static final Identifier TAPE = Identifier.fromNamespaceAndPath("tieup", "tape");

    public static final Identifier HANG = Identifier.fromNamespaceAndPath("tieup", "hang");

    private static class State {
        BlockPos chain; // set while hanging
        boolean tied;
        boolean blindfolded;
        boolean taped;
        int ticks;
        int struggles;
        boolean wasSneaking;
    }

    private final Map<UUID, State> tied = new HashMap<>();

    private Item blindfold;
    private Item ductTape;

    @Override
    public void onInitialize() {
        blindfold = register("blindfold");
        ductTape = register("duct_tape");

        // Muffle the chat of taped players
        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, sender, params) -> {
            State s = tied.get(sender.getUUID());
            if (s == null || !s.taped) return true;
            StringBuilder muffled = new StringBuilder();
            for (String word : message.signedContent().trim().split("\\s+")) {
                muffled.append(word.length() > 4 ? "mmmph " : "mmph ");
            }
            sender.level().getServer().getPlayerList().broadcastSystemMessage(Component.literal(
                    "<" + sender.getName().getString() + "> " + muffled.toString().trim() + "!"), false);
            return false;
        });

        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (isTied(player)) return InteractionResult.FAIL;
            if (level.isClientSide() || hand != InteractionHand.MAIN_HAND
                    || !(entity instanceof ServerPlayer target)) {
                return InteractionResult.PASS;
            }
            if (putOn(player.getMainHandItem().getItem(), target)) return InteractionResult.SUCCESS;
            if (player.getMainHandItem().is(Items.LEAD) && player.isShiftKeyDown() && !isTied(target)) {
                tie(target);
                player.displayClientMessage(Component.literal("Tied up " + target.getName().getString()), true);
                return InteractionResult.SUCCESS;
            }
            if (player.getMainHandItem().is(Items.SHEARS) && tied.containsKey(target.getUUID())) {
                release(target);
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });

        // Tied players can't use items or blocks, or attack
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (isTied(player)) return InteractionResult.FAIL;
            if (player instanceof ServerPlayer self && hand == InteractionHand.MAIN_HAND
                    && self.isShiftKeyDown() && putOn(self.getMainHandItem().getItem(), self)) {
                return InteractionResult.SUCCESS;
            }
            // Sneak + right-click the air with a lead to tie yourself up
            if (player instanceof ServerPlayer self && hand == InteractionHand.MAIN_HAND
                    && self.getMainHandItem().is(Items.LEAD) && self.isShiftKeyDown()) {
                tie(self);
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });
        // Sneak + right-click a chain with a lead to hang from your tied wrists
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (isTied(player)) return InteractionResult.FAIL;
            if (!(player instanceof ServerPlayer self) || hand != InteractionHand.MAIN_HAND
                    || !self.getMainHandItem().is(Items.LEAD) || !self.isShiftKeyDown()
                    || !(level.getBlockState(hit.getBlockPos()).getBlock() instanceof ChainBlock)) {
                return InteractionResult.PASS;
            }
            BlockPos chain = hit.getBlockPos();
            for (int i = 1; i <= 3; i++) {
                if (!level.getBlockState(chain.below(i)).getCollisionShape(level, chain.below(i)).isEmpty()) {
                    self.displayClientMessage(Component.literal("Need 3 empty blocks under the chain."), true);
                    return InteractionResult.FAIL;
                }
            }
            tie(self);
            tied.get(self.getUUID()).chain = chain.immutable();
            mark(self, HANG);
            self.setNoGravity(true);
            hold(self, chain);
            return InteractionResult.SUCCESS;
        });
        AttackBlockCallback.EVENT.register((player, level, hand, pos, dir) -> block(player));
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> block(player));

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (UUID uuid : new ArrayList<>(tied.keySet())) {
                ServerPlayer p = server.getPlayerList().getPlayer(uuid);
                State s = tied.get(uuid);
                if (p == null || !p.isAlive()) {
                    tied.remove(uuid);
                    continue;
                }
                if (s.chain != null) {
                    if (!(p.level().getBlockState(s.chain).getBlock() instanceof ChainBlock)) {
                        release(p);
                        continue;
                    }
                    if (p.distanceToSqr(s.chain.getX() + 0.5, s.chain.getY() - 2.6, s.chain.getZ() + 0.5) > 0.01) {
                        hold(p, s.chain);
                    }
                }
                boolean sneaking = p.isShiftKeyDown();
                if (sneaking && !s.wasSneaking) {
                    s.struggles++;
                    p.displayClientMessage(Component.literal(
                            "Struggling... " + s.struggles + "/" + STRUGGLES_NEEDED), true);
                }
                s.wasSneaking = sneaking;
                if (s.struggles >= STRUGGLES_NEEDED || ++s.ticks >= MAX_TICKS) {
                    release(p);
                }
            }
        });

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> release(handler.player));
    }

    private Item register(String name) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM,
                Identifier.fromNamespaceAndPath("tieup", name));
        return Registry.register(BuiltInRegistries.ITEM, key, new Item(new Item.Properties().setId(key)));
    }

    private boolean putOn(Item item, ServerPlayer p) {
        if (item != blindfold && item != ductTape) return false;
        State s = tied.computeIfAbsent(p.getUUID(), id -> new State());
        s.wasSneaking = p.isShiftKeyDown();
        s.struggles = 0;
        s.ticks = 0;
        if (item == blindfold) s.blindfolded = true;
        else s.taped = true;
        mark(p, item == blindfold ? BLINDFOLD : TAPE);
        p.displayClientMessage(Component.literal("Tap sneak 120 times to get free."), true);
        return true;
    }

    // A zero-strength modifier, synced to clients so they know what to draw
    private void mark(ServerPlayer p, Identifier id) {
        AttributeInstance speed = p.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.addOrUpdateTransientModifier(new AttributeModifier(
                    id, 0.0, AttributeModifier.Operation.ADD_VALUE));
        }
    }

    public static boolean has(net.minecraft.world.entity.LivingEntity entity, Identifier id) {
        AttributeInstance speed = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        return speed != null && speed.hasModifier(id);
    }

    private void hold(ServerPlayer p, BlockPos chain) {
        p.setDeltaMovement(0, 0, 0);
        p.teleportTo(chain.getX() + 0.5, chain.getY() - 2.6, chain.getZ() + 0.5);
    }

    private boolean isTied(Player player) {
        State s = tied.get(player.getUUID());
        return s != null && s.tied;
    }

    private InteractionResult block(Player player) {
        return isTied(player) ? InteractionResult.FAIL : InteractionResult.PASS;
    }

    private void tie(ServerPlayer p) {
        State state = tied.computeIfAbsent(p.getUUID(), id -> new State());
        state.tied = true;
        state.struggles = 0;
        state.ticks = 0;
        state.wasSneaking = p.isShiftKeyDown(); // the tying sneak isn't a struggle
        freeze(p.getAttribute(Attributes.MOVEMENT_SPEED));
        freeze(p.getAttribute(Attributes.JUMP_STRENGTH));
        p.displayClientMessage(Component.literal("You're tied up! Tap sneak to struggle free."), true);
    }

    private void freeze(AttributeInstance attribute) {
        if (attribute != null) {
            attribute.addOrUpdateTransientModifier(new AttributeModifier(
                    ID, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    private void release(ServerPlayer p) {
        State state = tied.remove(p.getUUID());
        if (state == null) return;
        if (state.chain != null) p.setNoGravity(false);
        AttributeInstance marks = p.getAttribute(Attributes.MOVEMENT_SPEED);
        if (marks != null) {
            marks.removeModifier(BLINDFOLD);
            marks.removeModifier(TAPE);
            marks.removeModifier(HANG);
        }
        AttributeInstance speed = p.getAttribute(Attributes.MOVEMENT_SPEED);
        AttributeInstance jump = p.getAttribute(Attributes.JUMP_STRENGTH);
        if (speed != null) speed.removeModifier(ID);
        if (jump != null) jump.removeModifier(ID);
        p.displayClientMessage(Component.literal("You're free!"), true);
    }
}

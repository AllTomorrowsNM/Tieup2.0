package tieup;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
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

import java.util.*;

public class TieUp implements ModInitializer {
    public static final Identifier ID = Identifier.fromNamespaceAndPath("tieup", "tied");
    private static final int STRUGGLES_NEEDED = 20;
    private static final int MAX_TICKS = 20 * 60 * 5; // 5 minutes

    private static class State {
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
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> block(player));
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
                if (server.getTickCount() % 3 == 0) {
                    if (s.tied) drawRopes(p);
                    drawFace(p, s);
                }
                if (s.blindfolded) {
                    p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0, false, false));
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

    // Brown particle rings around the wrists and ankles
    private void drawRopes(ServerPlayer p) {
        double yaw = Math.toRadians(p.yBodyRot);
        double height = p.isShiftKeyDown() ? 0.65 : 0.82;
        ring(p, yaw, -0.28, height, 0.2); // wrists, behind the back
        ring(p, yaw, 0.0, 0.15, 0.28);    // ankles
    }

    private void ring(ServerPlayer p, double yaw, double forward, double up, double radius) {
        double x = p.getX() - Math.sin(yaw) * forward;
        double z = p.getZ() + Math.cos(yaw) * forward;
        DustParticleOptions rope = new DustParticleOptions(0x8B5A2B, 0.4f);
        for (int i = 0; i < 10; i++) {
            double a = Math.PI * 2 * i / 10;
            p.level().sendParticles(rope, x + Math.cos(a) * radius, p.getY() + up,
                    z + Math.sin(a) * radius, 1, 0, 0, 0, 0);
        }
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
        p.displayClientMessage(Component.literal("Tap sneak 20 times to get free."), true);
        return true;
    }

    // Black band over the eyes, grey tape over the mouth
    private void drawFace(ServerPlayer p, State s) {
        double yaw = Math.toRadians(p.yHeadRot);
        for (int i = -4; i <= 4; i++) {
            if (s.blindfolded) dot(p, yaw + i * 0.22, p.getEyeY(), 0x000000);
            if (s.taped && Math.abs(i) <= 2) dot(p, yaw + i * 0.18, p.getEyeY() - 0.2, 0x999999);
        }
    }

    private void dot(ServerPlayer p, double angle, double y, int color) {
        p.level().sendParticles(new DustParticleOptions(color, 0.4f),
                p.getX() - Math.sin(angle) * 0.3, y, p.getZ() + Math.cos(angle) * 0.3, 1, 0, 0, 0, 0);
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
        if (state.blindfolded) p.removeEffect(MobEffects.BLINDNESS);
        AttributeInstance speed = p.getAttribute(Attributes.MOVEMENT_SPEED);
        AttributeInstance jump = p.getAttribute(Attributes.JUMP_STRENGTH);
        if (speed != null) speed.removeModifier(ID);
        if (jump != null) jump.removeModifier(ID);
        p.displayClientMessage(Component.literal("You're free!"), true);
    }
}

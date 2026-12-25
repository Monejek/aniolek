package pl.aniolek;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.*;

public class AniolekClient implements ClientModInitializer {
    private static final Identifier TEXTURE = Identifier.of("aniolek", "textures/angel.png");
    private static final int LIFE = 60;        // czas lotu w tickach (20 = 1 s)
    private static final float SPEED = 0.06f;  // prędkość w górę
    private static final float SIZE = 1.2f;    // wielkość w blokach

    private final Map<LivingEntity, Integer> attacked = new HashMap<>();
    private final List<Angel> angels = new ArrayList<>();

    private static class Angel {
        final Vec3d start;
        int age;
        Angel(Vec3d start) { this.start = start; }
    }

    @Override
    public void onInitializeClient() {
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (world.isClient && entity instanceof LivingEntity living && living.isAlive()) {
                attacked.put(living, 100); // pamiętaj cel przez 5 s
            }
            return ActionResult.PASS;
        });

        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        WorldRenderEvents.AFTER_ENTITIES.register(this::render);
    }

    private void tick(MinecraftClient client) {
        if (client.world == null) {
            attacked.clear();
            angels.clear();
            return;
        }
        if (client.isPaused()) return;

        Iterator<Map.Entry<LivingEntity, Integer>> it = attacked.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<LivingEntity, Integer> e = it.next();
            LivingEntity target = e.getKey();
            if (target.isDead()) {
                angels.add(new Angel(target.getPos()));
                it.remove();
            } else if (target.getWorld() != client.world || e.getValue() <= 0) {
                it.remove();
            } else {
                e.setValue(e.getValue() - 1);
            }
        }
        angels.removeIf(a -> ++a.age >= LIFE);
    }

    private void render(WorldRenderContext context) {
        MatrixStack matrices = context.matrixStack();
        if (matrices == null || context.consumers() == null || angels.isEmpty()) return;

        VertexConsumer buffer = context.consumers().getBuffer(RenderLayer.getEntityTranslucent(TEXTURE));
        Vec3d cam = context.camera().getPos();
        float delta = context.tickCounter().getTickDelta(false);

        for (Angel angel : angels) {
            float age = angel.age + delta;
            float alpha = MathHelper.clamp((LIFE - age) / 20f, 0f, 1f);

            matrices.push();
            matrices.translate(angel.start.x - cam.x,
                    angel.start.y + 1.0 + age * SPEED - cam.y,
                    angel.start.z - cam.z);
            matrices.multiply(context.camera().getRotation());
            MatrixStack.Entry entry = matrices.peek();

            float h = SIZE / 2;
            vertex(buffer, entry, -h, -h, 0, 1, alpha);
            vertex(buffer, entry, h, -h, 1, 1, alpha);
            vertex(buffer, entry, h, h, 1, 0, alpha);
            vertex(buffer, entry, -h, h, 0, 0, alpha);
            matrices.pop();
        }
    }

    private void vertex(VertexConsumer buffer, MatrixStack.Entry entry,
                        float x, float y, float u, float v, float alpha) {
        buffer.vertex(entry.getPositionMatrix(), x, y, 0)
                .color(1f, 1f, 1f, alpha)
                .texture(u, v)
                .overlay(OverlayTexture.DEFAULT_UV)
                .light(0xF000F0)
                .normal(entry, 0, 1, 0);
    }
}

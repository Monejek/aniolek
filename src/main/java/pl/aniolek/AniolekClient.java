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
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;

import java.util.*;

public class AniolekClient implements ClientModInitializer {
    private static final Identifier TEXTURE = Identifier.of("aniolek", "textures/angel.png");
    private static final int LIFE = 60;        // czas lotu w tickach (20 = 1 s)
    private static final float SPEED = 0.06f;  // prędkość w górę
    private static final float SIZE = 1.0f;    // skala: 1.0 = ok. 2 bloki, 1.5 = większy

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
            int alpha = (int) (255 * MathHelper.clamp((LIFE - age) / 20f, 0f, 1f));
            double x = angel.start.x - cam.x;
            double z = angel.start.z - cam.z;

            matrices.push();
            matrices.translate(x, angel.start.y + 0.5 + age * SPEED - cam.y, z);
            // przodem do Ciebie
            matrices.multiply(RotationAxis.POSITIVE_Y.rotation((float) MathHelper.atan2(-x, -z)));
            matrices.scale(SIZE, SIZE, SIZE);

            // wymiary: x, y, z środka, potem szerokość, wysokość, głębokość
            box(buffer, matrices, 0f, 0.20f, 0f, 0.70f, 0.40f, 0.45f, 0xF2F6FF, alpha);    // dół sukienki
            box(buffer, matrices, 0f, 0.65f, 0f, 0.50f, 0.50f, 0.32f, 0xFFFFFF, alpha);    // tułów
            box(buffer, matrices, 0f, 1.17f, 0f, 0.52f, 0.52f, 0.52f, 0xFFD6AA, alpha);    // głowa
            box(buffer, matrices, 0f, 1.47f, -0.02f, 0.58f, 0.12f, 0.58f, 0xE8B84A, alpha); // włosy góra
            box(buffer, matrices, 0f, 1.20f, -0.27f, 0.58f, 0.50f, 0.08f, 0xE8B84A, alpha); // włosy tył

            for (int side = -1; side <= 1; side += 2) {
                box(buffer, matrices, side * 0.11f, 1.18f, 0.265f, 0.07f, 0.10f, 0.02f, 0x2A2A40, alpha); // oczy
                box(buffer, matrices, side * 0.33f, 0.66f, 0f, 0.14f, 0.45f, 0.18f, 0xFFD6AA, alpha);     // ręce

                matrices.push();
                matrices.translate(side * 0.15f, 0.80f, -0.22f);
                float flap = 0.35f + 0.45f * MathHelper.sin(age * 0.35f);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotation(side * flap));
                box(buffer, matrices, side * 0.25f, 0.05f, 0f, 0.50f, 0.55f, 0.07f, 0xFFFFFF, alpha);
                box(buffer, matrices, side * 0.68f, 0.20f, 0f, 0.38f, 0.45f, 0.06f, 0xEEF4FF, alpha);
                box(buffer, matrices, side * 0.99f, 0.36f, 0f, 0.26f, 0.30f, 0.05f, 0xD9E8FF, alpha);
                matrices.pop();

                box(buffer, matrices, side * 0.24f, 1.72f, 0f, 0.07f, 0.07f, 0.55f, 0xFFD73C, alpha); // aureola
                box(buffer, matrices, 0f, 1.72f, side * 0.24f, 0.41f, 0.07f, 0.07f, 0xFFD73C, alpha);
            }
            matrices.pop();
        }
    }

    private void box(VertexConsumer b, MatrixStack matrices, float cx, float cy, float cz,
                     float w, float h, float d, int color, int alpha) {
        float x1 = cx - w / 2, x2 = cx + w / 2;
        float y1 = cy - h / 2, y2 = cy + h / 2;
        float z1 = cz - d / 2, z2 = cz + d / 2;
        MatrixStack.Entry e = matrices.peek();

        face(b, e, color, alpha, 0, 0, 1,  x1, y1, z2,  x2, y1, z2,  x2, y2, z2,  x1, y2, z2);
        face(b, e, color, alpha, 0, 0, -1, x2, y1, z1,  x1, y1, z1,  x1, y2, z1,  x2, y2, z1);
        face(b, e, color, alpha, 1, 0, 0,  x2, y1, z2,  x2, y1, z1,  x2, y2, z1,  x2, y2, z2);
        face(b, e, color, alpha, -1, 0, 0, x1, y1, z1,  x1, y1, z2,  x1, y2, z2,  x1, y2, z1);
        face(b, e, color, alpha, 0, 1, 0,  x1, y2, z2,  x2, y2, z2,  x2, y2, z1,  x1, y2, z1);
        face(b, e, color, alpha, 0, -1, 0, x1, y1, z1,  x2, y1, z1,  x2, y1, z2,  x1, y1, z2);
    }

    private void face(VertexConsumer b, MatrixStack.Entry e, int color, int alpha,
                      float nx, float ny, float nz, float... p) {
        for (int i = 0; i < 12; i += 3) {
            b.vertex(e.getPositionMatrix(), p[i], p[i + 1], p[i + 2])
                    .color((color >> 16) & 255, (color >> 8) & 255, color & 255, alpha)
                    .texture(15.5f / 32f, 22.5f / 32f) // biały piksel tekstury
                    .overlay(OverlayTexture.DEFAULT_UV)
                    .light(0xF000F0)
                    .normal(e, nx, ny, nz);
        }
    }
}

package tytoo.grapheneui.internal.nativeui;

import com.google.gson.JsonObject;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import tytoo.grapheneui.internal.bundle.GrapheneBundleEntityHandles;
import tytoo.grapheneui.internal.mc.McClient;
import tytoo.grapheneui.internal.mixin.GuiGraphicsExtractorStateAccessor;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

final class GrapheneVanillaEntitySlotRenderer implements GrapheneNativeSlotRenderer {
    private static final Identifier PLAYER_IDENTIFIER = Identifier.fromNamespaceAndPath("minecraft", "player");

    private static final int FULL_BRIGHT = 0xF000F0;
    // Vanilla arms sway outward by 0.05 + 0.05 cos(0.09 age), which is nothing here.
    private static final float STILL_AGE_TICKS = (float) (Math.PI / 0.09);

    private final Map<Identifier, Entity> entitiesByIdentifier = new HashMap<>();
    private ClientLevel cachedLevel;

    @Override
    public Set<String> kinds() {
        return Set.of("entity", "minecraft:entity", "vanilla:entity");
    }

    @Override
    public void render(GrapheneNativeSlotRenderContext context) {
        // Server bundle pages name live entities only by session-issued handles, never by UUID or type.
        Entity entity = GrapheneBundleEntityHandles.governs(context.owner())
                ? GrapheneBundleEntityHandles.entity(context.owner(), context.payload())
                : entity(context.payload());
        if (entity == null) {
            return;
        }

        GrapheneNativeSlotScreenRect bounds = context.bounds();
        JsonObject renderOptions = context.renderOptions();
        float scale = GrapheneNativeSlotJson.floatValue(
                renderOptions,
                Math.max(1.0F, Math.min(bounds.width(), bounds.height()) * 0.55F),
                "scale",
                "size"
        );
        float offsetY = GrapheneNativeSlotJson.floatValue(renderOptions, 0.0F, "offsetY");
        boolean followAlways = "always".equalsIgnoreCase(GrapheneNativeSlotJson.stringValue(renderOptions, null, "followMouse"));
        boolean followMouse = followAlways || GrapheneNativeSlotJson.booleanValue(renderOptions, true, "followMouse");
        boolean pointerActive = followAlways ? context.pointerAvailable() : context.hasPointerInside();
        boolean facesViewer = "viewer".equalsIgnoreCase(GrapheneNativeSlotJson.stringValue(renderOptions, null, "facing"));

        context.withScissor(() -> {
            if (facesViewer && entity instanceof LivingEntity) {
                drawFacingViewer(context, entity, scale, offsetY);
                return;
            }

            if (followMouse && pointerActive && entity instanceof LivingEntity livingEntity) {
                drawFollowingPointer(context, livingEntity, Math.round(scale), offsetY);
                return;
            }

            EntityRenderState state = McClient.mc().getEntityRenderDispatcher().extractEntity(entity, 1.0F);
            state.shadowPieces.clear();
            state.outlineColor = EntityRenderState.NO_OUTLINE;
            float rotationX = (float) Math.toRadians(GrapheneNativeSlotJson.floatValue(renderOptions, 0.0F, "rotationX"));
            float rotationY = (float) Math.toRadians(GrapheneNativeSlotJson.floatValue(renderOptions, 0.0F, "rotationY"));
            Quaternionf rotation = new Quaternionf().rotateZ((float) Math.PI).rotateX(rotationX).rotateY(rotationY);
            Vector3f translation = new Vector3f(0.0F, state.boundingBoxHeight / 2.0F + offsetY, 0.0F);

            context.graphics().entity(state, scale, translation, rotation, null, bounds.x(), bounds.y(), bounds.right(), bounds.bottom());
        });
    }

    /**
     * The entity turns towards the pointer from the slot's middle. The game's own portrait now turns from the entity's
     * eyes and only follows the real mouse.
     */
    private static void drawFollowingPointer(GrapheneNativeSlotRenderContext context, LivingEntity entity, int scale, float offsetY) {
        GrapheneNativeSlotScreenRect bounds = context.bounds();
        float turnX = (float) Math.atan(((bounds.x() + bounds.right()) / 2.0F - context.pointerX()) / 40.0F);
        float turnY = (float) Math.atan(((bounds.y() + bounds.bottom()) / 2.0F - context.pointerY()) / 40.0F);
        EntityRenderer<? super LivingEntity, ?> renderer = McClient.mc().getEntityRenderDispatcher().getRenderer(entity);
        EntityRenderState state = renderer.createRenderState(entity, 1.0F);
        state.shadowPieces.clear();
        state.outlineColor = EntityRenderState.NO_OUTLINE;
        if (state instanceof LivingEntityRenderState living) {
            living.bodyRot = 180.0F + turnX * 20.0F;
            living.yRot = turnX * 20.0F;
            living.xRot = living.pose == Pose.FALL_FLYING ? 0.0F : -turnY * 20.0F;
            living.boundingBoxWidth /= living.scale;
            living.boundingBoxHeight /= living.scale;
            living.scale = 1.0F;
        }

        Quaternionf camera = new Quaternionf().rotateX((float) Math.toRadians(turnY * 20.0F));
        Quaternionf rotation = new Quaternionf().rotateZ((float) Math.PI).mul(camera);
        Vector3f translation = new Vector3f(0.0F, state.boundingBoxHeight / 2.0F + offsetY, 0.0F);
        context.graphics().entity(state, scale, translation, rotation, camera, bounds.x(), bounds.y(), bounds.right(), bounds.bottom());
    }

    /**
     * {@code facing: "viewer"}: the entity stands straight and looks at the viewer wherever the pointer is, at exactly
     * {@code scale} screen pixels per block (not rounded) around the slot's exact middle. Like the inventory, it is
     * drawn at its type's own size, whatever its scale attribute.
     */
    private static void drawFacingViewer(GrapheneNativeSlotRenderContext context, Entity entity, float scale, float offsetY) {
        EntityRenderState state = McClient.mc().getEntityRenderDispatcher().extractEntity(entity, 1.0F);
        state.shadowPieces.clear();
        state.outlineColor = EntityRenderState.NO_OUTLINE;
        state.nameTag = null;
        if (state instanceof LivingEntityRenderState living) {
            faceViewer(living);
        }
        if (!GrapheneNativeSlotJson.booleanValue(context.renderOptions(), true, "idle")) {
            standStill(state);
        }

        GrapheneNativeSlotScreenRect bounds = context.bounds();
        Vector3f translation = new Vector3f(
                (float) (context.centreX() - (bounds.x() + bounds.right()) / 2.0) / scale,
                state.boundingBoxHeight / 2.0F + offsetY + (float) (context.centreY() - (bounds.y() + bounds.bottom()) / 2.0) / scale,
                0.0F
        );
        Quaternionf rotation = new Quaternionf().rotateZ((float) Math.PI);
        if ("front".equalsIgnoreCase(GrapheneNativeSlotJson.stringValue(context.renderOptions(), null, "light"))) {
            drawFrontLit(context, state, scale, translation, rotation);
            return;
        }
        context.graphics().entity(state, scale, translation, rotation, null, bounds.x(), bounds.y(), bounds.right(), bounds.bottom());
    }

    /** {@code light: "front"}: the texture's own colours on what faces the viewer. */
    private static void drawFrontLit(
            GrapheneNativeSlotRenderContext context,
            EntityRenderState state,
            float scale,
            Vector3f translation,
            Quaternionf rotation
    ) {
        GrapheneNativeSlotScreenRect bounds = context.bounds();
        GrapheneNativeSlotScreenRect visible = context.visibleBounds();
        ScreenRectangle scissor = new ScreenRectangle(visible.x(), visible.y(), visible.width(), visible.height());
        state.lightCoords = FULL_BRIGHT;
        ((GuiGraphicsExtractorStateAccessor) context.graphics()).graphene$guiRenderState().addPicturesInPictureState(
                new GrapheneFrontLitEntityState(
                        state, translation, rotation,
                        bounds.x(), bounds.y(), bounds.right(), bounds.bottom(), scale, scissor,
                        PictureInPictureRenderState.getBounds(bounds.x(), bounds.y(), bounds.right(), bounds.bottom(), scissor)
                ));
    }

    /** {@code idle: false}: no idle sway, with the arms against the body, where the sway passes every cycle. */
    static void standStill(EntityRenderState state) {
        state.ageInTicks = STILL_AGE_TICKS;
    }

    static void faceViewer(LivingEntityRenderState state) {
        state.bodyRot = 180.0F;
        state.yRot = 0.0F;
        state.xRot = 0.0F;
        state.walkAnimationSpeed = 0.0F;
        state.boundingBoxWidth /= state.scale;
        state.boundingBoxHeight /= state.scale;
        state.scale = 1.0F;
    }

    private Entity entity(JsonObject payload) {
        ClientLevel level = McClient.mc().level;
        if (level == null) {
            cachedLevel = null;
            entitiesByIdentifier.clear();
            return null;
        }

        if (cachedLevel != level) {
            cachedLevel = level;
            entitiesByIdentifier.clear();
        }

        Entity player = player(payload, level);
        if (player != null) {
            return player;
        }

        Identifier identifier = GrapheneNativeSlotJson.identifierValue(payload, "entity", "type", "id");
        if (identifier == null) {
            return null;
        }

        if (PLAYER_IDENTIFIER.equals(identifier)) {
            return McClient.mc().player;
        }

        EntityType<?> entityType = BuiltInRegistries.ENTITY_TYPE.getOptional(identifier).orElse(null);
        if (entityType == null) {
            return null;
        }

        return entitiesByIdentifier.computeIfAbsent(identifier, ignored -> entityType.create(level, EntitySpawnReason.COMMAND));
    }

    private Entity player(JsonObject payload, ClientLevel level) {
        UUID playerUuid = GrapheneNativeSlotJson.uuidValue(payload, "playerUuid", "player");
        if (playerUuid != null) {
            return level.getPlayerByUUID(playerUuid);
        }

        String player = GrapheneNativeSlotJson.stringValue(payload, null, "player");
        if ("self".equalsIgnoreCase(player) || "local".equalsIgnoreCase(player)) {
            return McClient.mc().player;
        }

        return null;
    }
}

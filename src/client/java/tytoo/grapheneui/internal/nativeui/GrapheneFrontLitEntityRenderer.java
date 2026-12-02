package tytoo.grapheneui.internal.nativeui;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Vector3f;

/**
 * Draws an entity as the inventory does, with the light in front of it instead of above: what faces the viewer shows
 * its texture's own colours ({@code light: "front"}).
 */
public final class GrapheneFrontLitEntityRenderer extends PictureInPictureRenderer<GrapheneFrontLitEntityState> {
    public GrapheneFrontLitEntityRenderer(MultiBufferSource.BufferSource bufferSource) {
        super(bufferSource);
    }

    @Override
    public Class<GrapheneFrontLitEntityState> getRenderStateClass() {
        return GrapheneFrontLitEntityState.class;
    }

    @Override
    protected void renderToTexture(GrapheneFrontLitEntityState state, PoseStack pose) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.gameRenderer.getLighting().setupFor(Lighting.Entry.ENTITY_IN_UI);
        // The inventory's lights shine from above (GUI y grows downwards), so what faces the viewer is shaded as
        // what faces up.
        Matrix3f normal = pose.last().normal();
        normal.set(new Matrix3f().rotationX(Mth.HALF_PI).mul(normal));
        Vector3f translation = state.translation();
        pose.translate(translation.x, translation.y, translation.z);
        pose.mulPose(state.rotation());
        FeatureRenderDispatcher features = minecraft.gameRenderer.getFeatureRenderDispatcher();
        EntityRenderDispatcher entities = minecraft.getEntityRenderDispatcher();
        entities.submit(state.renderState(), new CameraRenderState(), 0.0, 0.0, 0.0, pose, features.getSubmitNodeStorage());
        features.renderAllFeatures();
    }

    /** The entity's origin is measured from the middle of its box, as the inventory measures it. */
    @Override
    protected float getTranslateY(int height, int guiScale) {
        return height / 2.0F;
    }

    @Override
    protected String getTextureLabel() {
        return "graphene front-lit entity";
    }
}

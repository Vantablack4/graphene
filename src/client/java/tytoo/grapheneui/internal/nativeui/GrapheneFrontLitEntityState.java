package tytoo.grapheneui.internal.nativeui;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** One frame of an entity drawn by {@link GrapheneFrontLitEntityRenderer}. */
public record GrapheneFrontLitEntityState(
        EntityRenderState renderState,
        Vector3f translation,
        Quaternionf rotation,
        int x0,
        int y0,
        int x1,
        int y1,
        float scale,
        ScreenRectangle scissorArea,
        ScreenRectangle bounds
) implements PictureInPictureRenderState {
}

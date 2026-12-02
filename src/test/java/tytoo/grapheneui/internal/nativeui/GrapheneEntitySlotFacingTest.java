package tytoo.grapheneui.internal.nativeui;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

final class GrapheneEntitySlotFacingTest {
    @Test
    void facingTheViewerStandsStraightAtTheTypesOwnSize() {
        LivingEntityRenderState state = new LivingEntityRenderState();
        state.bodyRot = 35.0F;
        state.yRot = 12.0F;
        state.xRot = -40.0F;
        state.walkAnimationSpeed = 0.8F;
        state.scale = 0.75F;
        state.boundingBoxWidth = 0.45F;
        state.boundingBoxHeight = 1.35F;

        GrapheneVanillaEntitySlotRenderer.faceViewer(state);

        assertEquals(180.0F, state.bodyRot);
        assertEquals(0.0F, state.yRot);
        assertEquals(0.0F, state.xRot);
        assertEquals(0.0F, state.walkAnimationSpeed);
        assertEquals(1.0F, state.scale);
        assertEquals(0.6F, state.boundingBoxWidth, 0.0001F);
        assertEquals(1.8F, state.boundingBoxHeight, 0.0001F);
    }

    @Test
    void standingStillLeavesNoSwayInTheArms() {
        LivingEntityRenderState state = new LivingEntityRenderState();
        state.ageInTicks = 1234.0F;

        GrapheneVanillaEntitySlotRenderer.standStill(state);

        assertEquals(0.0, 0.05 + 0.05 * Math.cos(state.ageInTicks * 0.09), 0.0001);
    }

    @Test
    void centreKeepsTheFractionThatTheBoundsRoundAway() {
        GrapheneNativeSlotViewport viewport = new GrapheneNativeSlotViewport(400.0, 400.0, 0.0, 0.0);
        GrapheneNativeSlotRenderTarget target = new GrapheneNativeSlotRenderTarget(0, 0, 100, 100, 400, 400, 0, 0, 400, 400);
        GrapheneNativeSlotDomRect rect = new GrapheneNativeSlotDomRect(10.0, 20.0, 31.0, 50.0, 21.0, 30.0);

        assertEquals(new GrapheneNativeSlotScreenRect(2, 5, 6, 8), GrapheneNativeSlotBoundsMapper.map(rect, viewport, target));
        assertArrayEquals(new double[] {5.125, 8.75}, GrapheneNativeSlotBoundsMapper.centre(rect, viewport, target), 0.0001);
        assertNull(GrapheneNativeSlotBoundsMapper.centre(
                new GrapheneNativeSlotDomRect(10.0, 10.0, 10.0, 20.0, 0.0, 10.0), viewport, target));
    }
}

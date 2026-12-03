package tytoo.grapheneui.api.hud;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.PlayerSkin;

import java.util.List;

/** The pieces {@link HudPart} makes. */
final class HudParts {
    static final HudPart TYPING = new Typing();

    private HudParts() {
    }

    interface Face {
        void draw(HudCanvas canvas, int x, int y);
    }

    static Face faceOf(PlayerSkin skin) {
        return (canvas, x, y) -> canvas.face(skin, x, y, HudPart.FACE);
    }

    static Face faceOf(Identifier image) {
        return (canvas, x, y) -> canvas.image(image, x, y, HudPart.FACE, HudPart.FACE);
    }

    record Text(Component text, int color, boolean outlined) implements HudPart {
        @Override
        public int width(HudCanvas canvas) {
            return canvas.textWidth(text);
        }

        @Override
        public int height() {
            return HudCanvas.LINE;
        }

        @Override
        public void draw(HudCanvas canvas, int x, int y) {
            drawLine(canvas, text.getVisualOrderText(), x, y);
        }

        void drawLine(HudCanvas canvas, FormattedCharSequence line, int x, int y) {
            if (outlined) canvas.outlinedText(line, x, y, color);
            else canvas.text(line, x, y, color);
        }

        @Override
        public String describe() {
            return text.getString();
        }
    }

    record Icon(HudIcon icon, int color) implements HudPart {
        @Override
        public int width(HudCanvas canvas) {
            return icon.width();
        }

        @Override
        public int height() {
            return icon.height();
        }

        @Override
        public void draw(HudCanvas canvas, int x, int y) {
            icon.draw(canvas, x, y, color);
        }
    }

    record Square(int color, boolean pulsing) implements HudPart {
        @Override
        public int width(HudCanvas canvas) {
            return SQUARE;
        }

        @Override
        public int height() {
            return SQUARE;
        }

        @Override
        public void draw(HudCanvas canvas, int x, int y) {
            canvas.fill(x, y, SQUARE, SQUARE, pulsing ? HudColors.faded(color, HudMotion.pulse()) : color);
        }
    }

    record Bar(HudBar bar) implements HudPart {
        @Override
        public int width(HudCanvas canvas) {
            return bar.outerWidth();
        }

        @Override
        public int height() {
            return bar.outerHeight();
        }

        @Override
        public void draw(HudCanvas canvas, int x, int y) {
            bar.draw(canvas, x, y);
        }

        @Override
        public String describe() {
            return bar.describe();
        }
    }

    record Key(HudKey key) implements HudPart {
        @Override
        public int width(HudCanvas canvas) {
            return key.width(canvas);
        }

        @Override
        public int height() {
            return HudKey.HEIGHT;
        }

        @Override
        public void draw(HudCanvas canvas, int x, int y) {
            key.draw(canvas, x, y);
        }

        @Override
        public String describe() {
            return "[" + key.name().getString() + "]";
        }
    }

    record Space(int size) implements HudPart {
        @Override
        public int width(HudCanvas canvas) {
            return size;
        }

        @Override
        public int height() {
            return 0;
        }

        @Override
        public void draw(HudCanvas canvas, int x, int y) {
        }
    }

    record Slider(float position) implements HudPart {
        private static final int WIDTH = 60;
        private static final int HEIGHT = 8;
        private static final int KNOB = 8;
        private static final int REACH = 22;

        @Override
        public int width(HudCanvas canvas) {
            return WIDTH + 4;
        }

        @Override
        public int height() {
            return HEIGHT + 4;
        }

        @Override
        public void draw(HudCanvas canvas, int x, int y) {
            canvas.fill(x, y, WIDTH + 4, HEIGHT + 4, HudColors.TRACK_EDGE);
            canvas.fill(x + 2, y + 2, WIDTH, HEIGHT, HudColors.TRACK);
            canvas.fill(x + 2 + 29, y + 2, 2, HEIGHT, HudColors.TRACK_EDGE);
            int at = (WIDTH - KNOB) / 2 + Math.round(Math.clamp(position, -1.0F, 1.0F) * REACH / 2) * 2;
            canvas.outlinedFill(x + 2 + at, y, KNOB, HEIGHT + 4, HudColors.TEXT);
        }
    }

    record Seat(Face face, boolean own) implements HudPart {
        @Override
        public int width(HudCanvas canvas) {
            return FACE_BOX;
        }

        @Override
        public int height() {
            return FACE_BOX;
        }

        @Override
        public void draw(HudCanvas canvas, int x, int y) {
            if (own) canvas.ring(x, y, FACE_BOX, FACE_BOX, 0, 2, HudColors.GOLD);
            canvas.fill(x, y, FACE_BOX, FACE_BOX, HudColors.OUTLINE);
            canvas.fill(x + 2, y + 2, FACE, FACE, HudColors.TRACK);
            canvas.fill(x + 2, y + 2, FACE, 2, HudColors.INSET);
            canvas.fill(x + 2, y + 4, 2, FACE - 2, HudColors.INSET);
            if (face != null) face.draw(canvas, x + 2, y + 2);
        }
    }

    record Faces(List<Face> faces) implements HudPart {
        private static final int STEP = FACE_BOX - 6;

        @Override
        public int width(HudCanvas canvas) {
            return faces.isEmpty() ? 0 : FACE_BOX + (faces.size() - 1) * STEP;
        }

        @Override
        public int height() {
            return FACE_BOX;
        }

        @Override
        public void draw(HudCanvas canvas, int x, int y) {
            for (int i = 0; i < faces.size(); i++) {
                canvas.fill(x + i * STEP, y, FACE_BOX, FACE_BOX, HudColors.OUTLINE);
                faces.get(i).draw(canvas, x + i * STEP + 2, y + 2);
            }
        }
    }

    private static final class Typing implements HudPart {
        private static final int SIZE = 4;
        private static final int STEP = 8;

        @Override
        public int width(HudCanvas canvas) {
            return 3 * SIZE + 2 * (STEP - SIZE);
        }

        @Override
        public int height() {
            return SIZE;
        }

        @Override
        public void draw(HudCanvas canvas, int x, int y) {
            for (int i = 0; i < 3; i++) {
                HudCanvas faded = canvas.faded(HudMotion.typing(i));
                faded.ring(x + i * STEP, y, SIZE, SIZE, 0, 2, HudColors.OUTLINE);
                faded.fill(x + i * STEP, y, SIZE, SIZE, HudColors.TEXT);
            }
        }
    }
}

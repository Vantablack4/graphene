package tytoo.grapheneui.api.hud;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerSkin;

import java.util.List;

/** A piece of a {@link HudLine}, centred on it: words, an icon, a square, a bar, a key or a face. */
public interface HudPart {
    /** A calm state's square, 8 px. */
    int SQUARE = 8;
    /** A face's own size, and its box in a seat or in a row of typing faces. */
    int FACE = 16;
    int FACE_BOX = 20;

    int width(HudCanvas canvas);

    int height();

    void draw(HudCanvas canvas, int x, int y);

    /** What it says, for tools; empty for pictures. */
    default String describe() {
        return "";
    }

    /** Words. They wrap only as the last part of a line's left side. */
    static HudPart text(Component text, int color) {
        return new HudParts.Text(text, color, false);
    }

    /** Words that stand on the game. */
    static HudPart outlinedText(Component text, int color) {
        return new HudParts.Text(text, color, true);
    }

    static HudPart icon(HudIcon icon, int color) {
        return new HudParts.Icon(icon, color);
    }

    /** A state's square; a pulsing one fades in and out. */
    static HudPart square(int color, boolean pulsing) {
        return new HudParts.Square(color, pulsing);
    }

    static HudPart bar(HudBar bar) {
        return new HudParts.Bar(bar);
    }

    static HudPart key(HudKey key) {
        return new HudParts.Key(key);
    }

    /** Nothing, so wide. Negative to move nearer. */
    static HudPart space(int width) {
        return new HudParts.Space(width);
    }

    /** A slider in a track, such as a rudder: -1 is all the way left, 0 the middle, 1 all the way right. */
    static HudPart slider(float position) {
        return new HudParts.Slider(position);
    }

    /** A seat: a 20 px box, with a face when someone sits there and a gold ring when it is the player's own. */
    static HudPart seat(PlayerSkin skin, boolean own) {
        return new HudParts.Seat(skin == null ? null : HudParts.faceOf(skin), own);
    }

    /** {@link #seat(PlayerSkin, boolean)} with a 16x16 picture instead of a skin. */
    static HudPart seatImage(Identifier image, boolean own) {
        return new HudParts.Seat(image == null ? null : HudParts.faceOf(image), own);
    }

    /** Faces that overlap each other, with a dark edge, as beside who is typing. */
    static HudPart faces(List<PlayerSkin> skins) {
        return new HudParts.Faces(skins.stream().map(HudParts::faceOf).toList());
    }

    /** {@link #faces} with 16x16 pictures instead of skins. */
    static HudPart faceImages(List<Identifier> images) {
        return new HudParts.Faces(images.stream().map(HudParts::faceOf).toList());
    }

    /** Three squares that light up one after another. */
    static HudPart typing() {
        return HudParts.TYPING;
    }
}

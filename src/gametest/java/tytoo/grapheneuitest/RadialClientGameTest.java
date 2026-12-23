package tytoo.grapheneuitest;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import tytoo.grapheneui.api.radial.RadialEntry;
import tytoo.grapheneui.api.radial.RadialGeometry;
import tytoo.grapheneui.api.radial.RadialMenu;
import tytoo.grapheneui.api.radial.RadialScreen;

import java.lang.reflect.Field;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** The radial menu over a world, driven with the real mouse and keys, and pictured at the sizes that matter. */
public final class RadialClientGameTest implements FabricClientGameTest {
    private static final String[] NAMES = {"Greensleeves", "Yeşil Kollar", "Bakır Han", "Gece Nöbeti", "Kervan Yolu",
        "Demirci Ocağı", "Hasat Zamanı", "Kale Kapısında Uzun Bir Bekleyiş", "Sisli Liman", "Son Kadeh", "Şafak"};
    private static final Item[] DISCS = {Items.MUSIC_DISC_CAT, Items.MUSIC_DISC_BLOCKS, Items.MUSIC_DISC_CHIRP,
        Items.MUSIC_DISC_FAR, Items.MUSIC_DISC_MALL, Items.MUSIC_DISC_MELLOHI, Items.MUSIC_DISC_STAL, Items.MUSIC_DISC_STRAD};
    /** Window width, height and GUI scale; the last is smaller than the scale asks for. */
    private static final int[][] SIZES = {{1280, 720, 2}, {854, 480, 2}, {1920, 1080, 3}, {1024, 768, 3}};

    private final List<String> entries = new ArrayList<>();
    private final List<String> actions = new ArrayList<>();

    @Override
    public void runTest(ClientGameTestContext context) {
        Path output = FabricLoader.getInstance().getGameDir().resolve("../../test-evidence/screenshots").normalize().toAbsolutePath();
        int originalScale = context.computeOnClient(client -> client.options.guiScale().get());
        try (TestSingleplayerContext world = context.worldBuilder().setUseConsistentSettings(true).create()) {
            Files.createDirectories(output);
            world.getConnection().waitForChunksRender();
            for (int[] size : SIZES) {
                resize(context, size);
                String name = size[1] + "-gui" + size[2];
                open(context, menu(), false);
                point(context, 2);
                context.waitTicks(2);
                context.takeScreenshot(TestScreenshotOptions.of("radial-" + name).disableCounterPrefix().withDestinationDir(output));
                clickTakesTheTileUnderTheCursor(context, name);
                holdingTheKeyAndLettingGoTakes(context, name);
            }
            resize(context, SIZES[0]);
            tapLeavesItOpen(context);
            missesAndButtons(context);
            aHeldKeyAndAChangedTile(context);
            oneHoldAndRepeats(context);
            releasesThatAreNotChoices(context);
            keysAndPages(context, output);
            context.setScreen(() -> null);
        } catch (IOException failure) {
            throw new AssertionError("Could not save the screenshots", failure);
        } finally {
            context.runOnClient(client -> {
                client.options.guiScale().set(originalScale);
                client.resizeGui();
            });
        }
        System.out.println("GRAPHENE_RADIAL_PASS");
    }

    private void clickTakesTheTileUnderTheCursor(ClientGameTestContext context, String at) {
        for (int slot = 0; slot < RadialGeometry.SLOTS; slot++) {
            open(context, menu(), false);
            point(context, slot);
            context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
            context.waitTick();
            expect(entries, List.of("song" + slot), at + ", click on slot " + slot);
        }
        open(context, menu(), false);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTick();
        expect(entries, List.of(), at + ", click in the hub");
    }

    private void holdingTheKeyAndLettingGoTakes(ClientGameTestContext context, String at) {
        open(context, menu(), true);
        point(context, 5);
        expect(entries, List.of(), at + ", held and pointing");
        context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_RIGHT);
        context.waitTick();
        expect(entries, List.of("song5"), at + ", let go on slot 5");
        open(context, menu(), true);
        context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_RIGHT);
        context.waitTick();
        expect(entries, List.of(), at + ", let go in the hub");
    }

    private void tapLeavesItOpen(ClientGameTestContext context) {
        open(context, menu(), false);
        context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_RIGHT);
        context.waitTick();
        point(context, 3);
        context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_RIGHT);
        context.waitTick();
        // The button was not down when the menu opened, so letting it go takes nothing and the menu stays.
        expect(entries, List.of(), "a release of a button that was not held at opening");
        context.waitFor(client -> client.gui.screen() instanceof RadialScreen);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
        context.waitTick();
        expect(entries, List.of("song3"), "a press afterwards");
    }

    private void missesAndButtons(ClientGameTestContext context) {
        open(context, menu(), false);
        RadialGeometry.Point bottom = context.computeOnClient(client -> ((RadialScreen) client.gui.screen()).tileCentre(4));
        int height = context.computeOnClient(client -> client.getWindow().getHeight());
        context.getInput().setCursorPos(bottom.x(), height - 2);
        context.waitTick();
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTick();
        expect(entries, List.of(), "a click past the ring");
        RadialGeometry.Point button = context.computeOnClient(client -> ((RadialScreen) client.gui.screen()).actionCentre("slower"));
        context.getInput().setCursorPos(button.x(), button.y());
        context.waitTick();
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTick();
        expect(actions, List.of("slower"), "a click on a button");
        expect(entries, List.of(), "a click on a button takes no tile");
    }

    private void aHeldKeyAndAChangedTile(ClientGameTestContext context) {
        context.setScreen(() -> null);
        context.waitTick();
        context.getInput().holdKey(options -> options.keyShift);
        context.waitTick();
        entries.clear();
        context.runOnClient(client -> client.gui.setScreen(new RadialScreen(menu(), (screen, id) -> entries.add(id),
                (screen, id) -> actions.add(id)).holdKey(client.options.keyShift)));
        context.waitTicks(2);
        point(context, 1);
        context.getInput().releaseKey(options -> options.keyShift);
        context.waitTick();
        expect(entries, List.of("song1"), "letting a held keyboard key go");

        open(context, menu(), true);
        point(context, 2);
        context.runOnClient(client -> ((RadialScreen) client.gui.screen()).update(RadialMenu.builder(Component.literal("Müzik"))
                .entry(RadialEntry.of("other", Component.literal("Başka"))).build()));
        context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_RIGHT);
        context.waitTick();
        expect(entries, List.of(), "the tile under a held cursor changed");
    }

    private void oneHoldAndRepeats(ClientGameTestContext context) {
        open(context, menu(), true);
        context.getInput().pressKey(InputConstants.KEY_3);
        context.waitTick();
        point(context, 3);
        context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_RIGHT);
        context.waitTick();
        expect(entries, List.of("song2"), "one hold takes one entry");

        open(context, menu(), false);
        context.getInput().pressKey(InputConstants.KEY_3);
        context.waitTick();
        context.getInput().pressKey(InputConstants.KEY_4);
        context.waitTick();
        expect(entries, List.of("song2", "song3"), "a different choice before the answer");

        // A key kept down repeats for longer than the same choice stays locked.
        open(context, menu(), false);
        press(context, InputConstants.KEY_3);
        context.waitTicks(30);
        press(context, InputConstants.KEY_3);
        expect(entries, List.of("song2"), "a held key's repeat");
        context.runOnClient(client -> client.gui.screen().keyReleased(new KeyEvent(InputConstants.KEY_3, 0, 0, false)));

        open(context, menu(), true);
        point(context, 2);
        context.runOnClient(client -> {
            RadialScreen screen = (RadialScreen) client.gui.screen();
            RadialMenu.Builder changed = RadialMenu.builder(screen.menu().title());
            for (RadialEntry entry : screen.menu().entries()) {
                changed.entry(entry.withDetail(Component.literal("Ba\u015fka bir grup")));
            }
            screen.update(changed.build());
        });
        context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_RIGHT);
        context.waitTick();
        expect(entries, List.of(), "what the tile stands for changed under a held cursor");
    }

    private void releasesThatAreNotChoices(ClientGameTestContext context) {
        // Losing focus lets go of every button and key.
        open(context, menu(), true);
        point(context, 2);
        boolean focused = context.computeOnClient(client -> client.isWindowActive());
        context.runOnClient(client -> focus(client.getWindow(), false));
        context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_RIGHT);
        context.waitTick();
        context.runOnClient(client -> focus(client.getWindow(), focused));
        expect(entries, List.of(), "a release sent because the window lost focus");

        // The button under a held cursor goes away: what is behind it was never pointed at.
        open(context, menu(), true);
        RadialGeometry.Point button = context.computeOnClient(client -> ((RadialScreen) client.gui.screen()).actionCentre("slower"));
        context.getInput().setCursorPos(button.x(), button.y());
        context.waitTick();
        context.runOnClient(client -> ((RadialScreen) client.gui.screen()).update(RadialMenu.builder(Component.literal("M\u00fczik"))
                .entry(RadialEntry.of("a", Component.literal("A"))).entry(RadialEntry.of("b", Component.literal("B")))
                .entry(RadialEntry.of("c", Component.literal("C"))).build()));
        context.waitTicks(2);
        context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_RIGHT);
        context.waitTick();
        expect(entries, List.of(), "a button that went away under a held cursor");

        // A new state leaves the light where the arrow keys put it, not where the mouse rests.
        open(context, menu(), false);
        point(context, 2);
        // Told to the screen directly: an unfocused test window reports no movement of its own.
        context.runOnClient(client -> {
            RadialScreen screen = (RadialScreen) client.gui.screen();
            RadialGeometry.Point at = screen.tileCentre(2);
            double scale = client.getWindow().getGuiScale();
            screen.mouseMoved(at.x() / scale, at.y() / scale);
        });
        context.getInput().pressKey(InputConstants.KEY_RIGHT);
        context.waitTick();
        context.runOnClient(client -> ((RadialScreen) client.gui.screen()).update(menu()));
        String lit = context.computeOnClient(client -> ((RadialScreen) client.gui.screen()).litEntry());
        check(lit.equals("song3"), "arrows keep the light through a new state, but it is on " + lit);

        // The opening key bound to a number: its repeats after a click are not that number.
        context.setScreen(() -> null);
        context.waitTick();
        context.getInput().holdKey(options -> options.keyHotbarSlots[2]);
        context.waitTick();
        entries.clear();
        context.runOnClient(client -> client.gui.setScreen(new RadialScreen(menu(), (screen, id) -> entries.add(id),
                (screen, id) -> actions.add(id)).holdKey(client.options.keyHotbarSlots[2])));
        context.waitTicks(2);
        point(context, 3);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTick();
        press(context, InputConstants.KEY_3);
        expect(entries, List.of("song3"), "the opening key's repeat after a click");
        context.getInput().releaseKey(options -> options.keyHotbarSlots[2]);
        context.waitTick();
    }

    /** What the window reports after SDL's focus event; a test cannot take the desktop's focus away. */
    private static void focus(Window window, boolean focused) {
        try {
            Field field = Window.class.getDeclaredField("focused");
            field.setAccessible(true);
            field.setBoolean(window, focused);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError(failure);
        }
    }

    private static void press(ClientGameTestContext context, int key) {
        context.runOnClient(client -> client.gui.screen().keyPressed(new KeyEvent(key, 0, 0, false)));
        context.waitTick();
    }

    private void keysAndPages(ClientGameTestContext context, Path output) {
        open(context, menu(), false);
        context.getInput().pressKey(InputConstants.KEY_3);
        context.waitTick();
        expect(entries, List.of("song2"), "number key");
        context.getInput().pressKey(InputConstants.KEY_3);
        context.waitTick();
        expect(entries, List.of("song2"), "the same choice again before the answer");
        context.runOnClient(client -> ((RadialScreen) client.gui.screen()).update(menu()));
        context.getInput().pressKey(InputConstants.KEY_Q);
        context.waitTick();
        expect(actions, List.of("leave"), "action key");

        open(context, menu(), false);
        context.getInput().scroll(-1.0D);
        context.waitTicks(2);
        check(context.computeOnClient(client -> ((RadialScreen) client.gui.screen()).page()) == 1, "scrolling turns the page");
        context.takeScreenshot(TestScreenshotOptions.of("radial-page-2").disableCounterPrefix().withDestinationDir(output));
        context.getInput().pressKey(InputConstants.KEY_1);
        context.waitTick();
        expect(entries, List.of("song8"), "first slot of the second page");

        open(context, menu(), false);
        context.getInput().pressKey(InputConstants.KEY_RIGHT);
        context.getInput().pressKey(InputConstants.KEY_RETURN);
        context.waitTick();
        expect(entries, List.of("song1"), "arrow and Enter");
        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        context.waitFor(client -> client.gui.screen() == null);
    }

    private static RadialMenu menu() {
        RadialMenu.Builder menu = RadialMenu.builder(Component.literal("Müzik"));
        for (int i = 0; i < NAMES.length; i++) {
            RadialEntry entry = RadialEntry.of("song" + i, Component.literal(NAMES[i]))
                    .withIcon(new ItemStack(DISCS[i % DISCS.length]))
                    .withDetail(Component.literal("2:14"))
                    .withHint(Component.literal("Tıkla: seç"));
            if (i == 0) entry = entry.withMark(RadialEntry.Mark.CHOSEN);
            if (i == 2) {
                entry = entry.withMark(RadialEntry.Mark.LIVE).withDetail(Component.literal("2 kişi çalıyor"))
                        .withHint(Component.literal("Tıkla: katıl"));
            }
            menu.entry(entry);
        }
        return menu.action("leave", Component.literal("Ayrıl"), InputConstants.KEY_Q)
                .action("slower", Component.literal("Yavaşlat"), InputConstants.KEY_Z)
                .action("faster", Component.literal("Hızlandır"), InputConstants.KEY_X)
                .status(Component.literal("Çalmaya katıldın."), false)
                .build();
    }

    private void open(ClientGameTestContext context, RadialMenu menu, boolean held) {
        context.setScreen(() -> null);
        context.waitTick();
        if (held) {
            context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_RIGHT);
            context.waitTick();
        }
        entries.clear();
        actions.clear();
        context.runOnClient(client -> {
            RadialScreen screen = new RadialScreen(menu, (shown, id) -> entries.add(id), (shown, id) -> actions.add(id));
            if (held) screen.holdKey(client.options.keyUse);
            client.gui.setScreen(screen);
        });
        context.waitForScreen(RadialScreen.class);
        centreCursor(context);
        context.waitTicks(2);
    }

    /**
     * Where Minecraft puts the cursor when a screen opens over the world. GameTests may not move the real cursor, and
     * Minecraft reads its place from the desktop after opening a screen, so a test says it. It counts as no movement.
     */
    private static void centreCursor(ClientGameTestContext context) {
        context.runOnClient(client -> client.mouseHandler.setIgnoreFirstMove());
        context.getInput().setCursorPos(
                context.computeOnClient(client -> client.getWindow().getScreenWidth()) / 2.0D,
                context.computeOnClient(client -> client.getWindow().getScreenHeight()) / 2.0D);
    }

    /** Puts the cursor in the middle of a slot's tile. */
    private static void point(ClientGameTestContext context, int slot) {
        RadialGeometry.Point at = context.computeOnClient(client -> ((RadialScreen) client.gui.screen()).tileCentre(slot));
        context.getInput().setCursorPos(at.x(), at.y());
        context.waitTick();
    }

    private static void resize(ClientGameTestContext context, int[] size) {
        context.runOnClient(client -> {
            client.options.guiScale().set(size[2]);
            client.getWindow().setWindowed(size[0], size[1]);
            client.resizeGui();
        });
        context.waitFor(client -> client.getWindow().getScreenWidth() == size[0]
                && client.getWindow().getScreenHeight() == size[1], 200);
    }

    private static void expect(List<String> got, List<String> wanted, String what) {
        check(got.equals(wanted), what + ": expected " + wanted + " but got " + got);
    }

    private static void check(boolean passed, String what) {
        System.out.println("GRAPHENE_RADIAL " + (passed ? "ok " : "FAIL ") + what);
        if (!passed) throw new AssertionError(what);
    }
}

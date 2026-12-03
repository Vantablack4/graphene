package tytoo.grapheneuitest;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import tytoo.grapheneui.api.hud.HudBar;
import tytoo.grapheneui.api.hud.HudCanvas;
import tytoo.grapheneui.api.hud.HudColors;
import tytoo.grapheneui.api.hud.HudFrame;
import tytoo.grapheneui.api.hud.HudIcon;
import tytoo.grapheneui.api.hud.HudKey;
import tytoo.grapheneui.api.hud.HudLine;
import tytoo.grapheneui.api.hud.HudMarks;
import tytoo.grapheneui.api.hud.HudPanel;
import tytoo.grapheneui.api.hud.HudPart;
import tytoo.grapheneui.api.hud.HudPrompt;
import tytoo.grapheneui.api.hud.HudRow;
import tytoo.grapheneui.api.hud.HudRows;
import tytoo.grapheneui.api.hud.HudSpot;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** The HUD design's artboards, all but the work panel's, drawn with the kit and the design's own sample words. */
final class HudBoards {
    private static final Identifier FACE_A = face("face_a");
    private static final Identifier FACE_B = face("face_b");
    private static final Identifier FACE_C = face("face_c");

    private HudBoards() {
    }

    static Map<String, Consumer<HudFrame>> all() {
        Map<String, Consumer<HudFrame>> boards = new LinkedHashMap<>();
        surgery(boards);
        machine(boards);
        boat(boards);
        net(boards);
        door(boards);
        typing(boards);
        update(boards);
        roads(boards);
        agent(boards);
        return boards;
    }

    private static void surgery(Map<String, Consumer<HudFrame>> boards) {
        boards.put("Ameliyat", frame -> surgery(frame, 0.7F, 0.2F, 0, "Temizlendi", false, HudColors.LABEL, "Bedende değil", -1, 0, null));
        boards.put("AmeliyatYakin", frame -> surgery(frame, 0.7F, 0.2F, 0, "Temizlendi", false, HudColors.GOLD, "Yaraya yakın", -1, 0, null));
        boards.put("AmeliyatTut", frame -> surgery(frame, 0.66F, 0.46F, 2, "Temizlendi, uyuşturuldu", false, HudColors.GREEN,
                "Yaranın üstünde", 0.4F, HudColors.TEXT, null));
        boards.put("AmeliyatBirak", frame -> surgery(frame, 0.64F, 0.54F, 3, "Temizlendi, uyuşturuldu", false, HudColors.GREEN,
                "Yaranın üstünde", 0.76F, HudColors.GREEN, "Bırak"));
        boards.put("AmeliyatFazla", frame -> surgery(frame, 0.6F, 0.54F, 3, "Temizlendi, uyuşturuldu", false, HudColors.GREEN,
                "Yaranın üstünde", 0.94F, HudColors.RED, "Fazla tuttun"));
        boards.put("AmeliyatKritik", frame -> surgery(frame, 0.15F, 0.8F, 5, "Temizlendi, uyuşturuldu, dikildi", true, HudColors.TEXT,
                "Bedende", 1.0F, HudColors.GREEN, "Tamam"));
    }

    private static void surgery(HudFrame frame, float blood, float treated, int stitches, String done, boolean critical, int mark,
            String hand, float held, int heldColor, String order) {
        HudPanel.Builder panel = HudPanel.look().ring(critical ? HudColors.RED : 0)
                .row(HudRows.ends(text("Sol kol"), HudColors.TEXT, text("3 yara"), HudColors.LABEL))
                .row(HudRows.state(text("Derin kesik · ağır"), HudColors.RED, HudColors.RED, false))
                .row(HudRows.bar(text("Kan"), HudBar.smooth(blood).fill(critical ? HudColors.RED : HudColors.TEXT)))
                .row(critical ? HudRows.text(text("Kan kritik seviyede."), HudColors.RED) : null)
                .row(HudRows.bar(text("Tedavi"), HudBar.smooth(treated)))
                .row(HudRows.bar(text("Dikiş"), HudBar.steps(stitches, 5)))
                .row(HudRows.fact(text("Yapılan"), text(done), HudColors.TEXT))
                .row(critical ? HudRows.text(text("Hastayı çevirmen gerek."), HudColors.GOLD) : null);
        frame.panel("test:surgery", HudSpot.LOOK, panel.build());
        HudCanvas canvas = frame.canvas();
        frame.reserve("test:mark", HudMarks.area(canvas, text(hand), held >= 0), () -> List.of(hand));
        HudMarks.brackets(canvas, mark);
        HudMarks.label(canvas, text(hand), mark);
        if (held < 0) return;
        HudMarks.hold(canvas, HudBar.smooth(held).size(HudMarks.HOLD_WIDTH, 8).edge(HudColors.OUTLINE).fill(heldColor)
                .zones(new HudBar.Zone(0.7F, 0.8625F, HudColors.ZONE_GOOD), new HudBar.Zone(0.8625F, 1.0F, HudColors.ZONE_BAD)),
                order == null ? null : text(order), heldColor);
    }

    private static void machine(Map<String, Consumer<HudFrame>> boards) {
        boards.put("Makine", frame -> machine(frame, "Değirmen taşı", HudRows.state(text("Dönüyor"), HudColors.GREEN, HudColors.GREEN, true),
                null, "24 devir", "18 / 32", HudColors.TEXT, HudBar.smooth(18 / 32.0F), 0));
        boards.put("MakineDuruyor", frame -> machine(frame, "Değirmen taşı", HudRows.state(text("Duruyor"), HudColors.GOLD, HudColors.GOLD, false),
                HudRows.text(text("Su kanalı kapalı."), HudColors.GOLD), "0 devir", "0 / 0", HudColors.TEXT, HudBar.smooth(0), 0));
        boards.put("MakineAsiri", frame -> machine(frame, "Hızar", HudRows.state(text("Duruyor"), HudColors.RED, HudColors.RED, false),
                HudRows.text(text("Güç yetmiyor."), HudColors.RED), "0 devir", "40 / 32", HudColors.RED,
                HudBar.smooth(1).fill(HudColors.RED), HudColors.RED));
        boards.put("MakineKanal", frame -> {
            frame.panel("test:machine", HudSpot.LOOK, HudPanel.look().row(HudRows.title(text("Su kanalı")))
                    .row(HudRows.state(text("Açık · doğuya akıyor"), HudColors.STATUS, HudColors.GREEN, false))
                    .row(HudRows.fact(text("Hız"), text("—"), HudColors.LABEL))
                    .row(HudRows.fact(text("Güç"), text("Çarka 32 veriyor"), HudColors.TEXT)).build());
            machineKeys(frame);
        });
    }

    private static void machine(HudFrame frame, String name, HudRow state, HudRow why, String speed, String power, int powerColor,
            HudBar bar, int ring) {
        frame.panel("test:machine", HudSpot.LOOK, HudPanel.look().ring(ring).row(HudRows.title(text(name))).row(state).row(why)
                .row(HudRows.fact(text("Hız"), text(speed), HudColors.TEXT))
                .row(HudRows.bar(text("Güç"), text(power), powerColor, bar)).build());
        machineKeys(frame);
    }

    private static void machineKeys(HudFrame frame) {
        frame.prompts("test:machine", List.of(HudPrompt.of(text("Tam sayfa"), key("E")), HudPrompt.of(text("Kanalı çevir"), HudKey.USE)));
    }

    private static void boat(Map<String, Consumer<HudFrame>> boards) {
        boards.put("Tekne", frame -> {
            boat(frame, state("Yol alıyor"), 0, "Yerin: dümen", List.of(seat(FACE_C, true), seat(FACE_A, false), seat(FACE_B, false), seat(null, false)),
                    "4 düğüm", 1, 1, HudColors.TEXT, "Doğuya · güçlü", "Dalgalı", HudColors.GOLD, "Açık · iyi çekiyor", HudColors.GREEN, "Teknede");
            helm(frame);
        });
        boards.put("TekneDuruyor", frame -> {
            boat(frame, HudRows.state(text("Duruyor: kürekçi yok"), HudColors.GOLD, HudColors.GOLD, true), HudColors.GOLD, "Yerin: dümen",
                    List.of(seat(FACE_C, true), seat(null, false), seat(null, false), seat(null, false)), "0 düğüm", 0, 2, HudColors.TEXT,
                    "Güneye · hafif", "Sakin", HudColors.TEXT, "İnik", HudColors.STATUS, "Kıyıda kaldı");
            helm(frame);
        });
        boards.put("TekneKarsi", frame -> {
            boat(frame, state("Yol alıyor"), 0, "Yerin: dümen", List.of(seat(FACE_C, true), seat(FACE_A, false), seat(FACE_B, false), seat(null, false)),
                    "1 düğüm", -1, 3, HudColors.GOLD, "Batıya · sert", "Sert", HudColors.RED, "Açık · kötü çekiyor", HudColors.RED, "Teknede");
            helm(frame);
        });
        boards.put("TekneKurek", frame -> {
            boat(frame, state("Yol alıyor"), 0, "Yerin: kürek", List.of(seat(FACE_C, false), seat(FACE_A, true), seat(FACE_B, false), seat(null, false)),
                    "2 düğüm", 0, 0, HudColors.TEXT, "Kuzeye · hafif", "Sakin", HudColors.TEXT, "İnik", HudColors.STATUS, "Teknede");
            frame.prompts("test:boat", List.of(HudPrompt.held(text("Kürek çek"), 0.6F, HudKey.ATTACK), HudPrompt.of(text("Yerinden kalk"), key("E"))));
        });
        boards.put("AgTekne", frame -> {
            boat(frame, state("Duruyor: demir atılı"), 0, "Yerin: pruva", List.of(seat(FACE_A, false), seat(FACE_B, false), seat(null, false), seat(FACE_C, true)),
                    "0 düğüm", 0, 1, HudColors.TEXT, "Doğuya · hafif", "Sakin", HudColors.TEXT, "İnik", HudColors.STATUS, "Elinde");
            net(frame, "Boşaltılıyor", 6, false, null, HudRows.fact(text("Ağırlık"), text("Ağır"), HudColors.GOLD, HudIcon.WARNING),
                    HudRows.fact(text("Halat"), text("0 kulaç"), HudColors.TEXT), HudRows.good(text("Balık"), text("7")));
            frame.prompts("test:net", List.of(HudPrompt.of(text("Boşalt"), key("E"))));
        });
    }

    private static void boat(HudFrame frame, HudRow state, int ring, String place, List<HudPart> seats, String speed, float rudder, int wind,
            int windColor, String windText, String sea, int seaColor, String sail, int sailColor, String net) {
        frame.panel("test:boat", HudSpot.TOP_LEFT, HudPanel.corner(320, 4).ring(ring).row(HudRows.heading(text("TEKNE"))).row(state)
                .row(HudLine.of().left(HudPart.text(text(place), HudColors.LABEL)).rightGap(6).right(seats.toArray(HudPart[]::new)))
                .row(HudRows.fact(text("Hız"), text(speed), HudColors.TEXT))
                .row(HudLine.of().left(HudPart.text(text("Dümen"), HudColors.LABEL)).right(HudPart.slider(rudder)))
                .row(HudLine.of().left(HudPart.text(text("Rüzgâr"), HudColors.LABEL))
                        .right(HudPart.icon(HudIcon.ARROW.turned(wind), windColor), HudPart.text(text(windText), windColor)))
                .row(HudRows.fact(text("Deniz"), text(sea), seaColor)).row(HudRows.fact(text("Yelken"), text(sail), sailColor))
                .row(HudRows.fact(text("Ağ"), text(net), HudColors.TEXT)).build());
    }

    private static void helm(HudFrame frame) {
        frame.prompts("test:boat", List.of(HudPrompt.of(text("Sola kır"), key("A")), HudPrompt.of(text("Sağa kır"), key("D")),
                HudPrompt.of(text("Yelkeni aç ya da indir"), key("F"))));
    }

    private static void net(Map<String, Consumer<HudFrame>> boards) {
        HudRow light = HudRows.fact(text("Ağırlık"), text("Hafif"), HudColors.TEXT);
        boards.put("Ag", frame -> {
            net(frame, "Elde", 1, false, null, light);
            frame.prompts("test:net", List.of(HudPrompt.held(text("At"), 0, HudKey.ATTACK)));
        });
        boards.put("AgHazir", frame -> {
            net(frame, "Elde", 1, false, HudRows.bar(text("Atış gücü"), HudBar.smooth(0.6F).marked(0.75F).fill(HudColors.GOLD)), light);
            frame.prompts("test:net", List.of(HudPrompt.held(text("At"), 0.6F, HudKey.ATTACK)));
        });
        boards.put("AgSuda", frame -> {
            net(frame, "Batıyor", 3, false, null, light, HudRows.fact(text("Halat"), text("9 kulaç"), HudColors.TEXT));
            frame.prompts("test:net", List.of(HudPrompt.held(text("Çek"), 0, HudKey.USE)));
        });
        boards.put("AgCekiliyor", frame -> {
            net(frame, "Çekiliyor", 5, true, null, HudRows.fact(text("Ağırlık"), text("Ağır"), HudColors.GOLD, HudIcon.WARNING),
                    HudRows.fact(text("Halat"), text("4 kulaç"), HudColors.TEXT), HudRows.good(text("Balık"), text("7")));
            frame.prompts("test:net", List.of(HudPrompt.held(text("Çek"), 0.5F, HudKey.USE)));
        });
    }

    private static void net(HudFrame frame, String state, int step, boolean important, HudRow power, HudRow... facts) {
        frame.panel("test:net", HudSpot.LOOK, HudPanel.look().ring(important ? HudColors.GOLD : 0).row(HudRows.title(text("Serpme ağ")))
                .row(HudRows.state(text(state), important ? HudColors.GOLD : HudColors.STATUS, important ? HudColors.GOLD : HudColors.LABEL,
                        important, HudBar.steps(step, 6)))
                .row(power).row(HudRows.group(2, facts)).build());
    }

    private static void door(Map<String, Consumer<HudFrame>> boards) {
        boards.put("Main", frame -> door(frame, "Değirmen Sokağı No. 14", "Satılık ev", HudColors.GOLD, HudColors.GOLD,
                HudRows.price(text("1.250"), text("Aur")), HudPrompt.of(text("İlana bak"), key("E"))));
        boards.put("KapiKiralik", frame -> door(frame, "Çarşı İçi No. 3", "Kiralık dükkân", HudColors.GOLD, HudColors.GOLD,
                HudRows.price(text("40"), text("Aur / hafta")), HudPrompt.of(text("İlana bak"), key("E"))));
        boards.put("KapiSenin", frame -> door(frame, "Değirmen Sokağı No. 14", "Senin evin", HudColors.STATUS, HudColors.GREEN, null,
                HudPrompt.of(text("Gir"), key("E")), HudPrompt.of(text("Mülklerim"), key("M"))));
        boards.put("KapiBaska", frame -> door(frame, "Hanönü No. 7", "Ev · ilanda değil", HudColors.STATUS, HudColors.LABEL, null,
                HudPrompt.of(text("Kapıyı çal"), key("E"))));
    }

    private static void door(HudFrame frame, String name, String state, int color, int square, HudRow price, HudPrompt... prompts) {
        frame.panel("test:door", HudSpot.LOOK, HudPanel.look().hug().row(HudRows.title(text(name)))
                .row(HudRows.state(text(state), color, square, false)).row(price).build());
        frame.prompts("test:door", List.of(prompts));
    }

    private static void typing(Map<String, Consumer<HudFrame>> boards) {
        boards.put("Yaziyor", frame -> typing(frame, 0, HudPart.faceImages(List.of(FACE_A)),
                HudPart.outlinedText(text("Bora Taş"), HudColors.TEXT), HudPart.outlinedText(text("yazıyor"), HudColors.STATUS)));
        boards.put("YaziyorIki", frame -> typing(frame, 0, HudPart.faceImages(List.of(FACE_A, FACE_B)),
                HudPart.outlinedText(text("2 kişi yazıyor"), HudColors.STATUS)));
        boards.put("YaziyorCok", frame -> typing(frame, 0, HudPart.faceImages(List.of(FACE_A, FACE_B, FACE_C)),
                HudPart.outlinedText(text("6 kişi yazıyor"), HudColors.STATUS)));
        boards.put("YaziyorAcik", frame -> {
            typing(frame, 44, HudPart.faceImages(List.of(FACE_A)),
                    HudPart.outlinedText(text("Bora Taş"), HudColors.TEXT), HudPart.outlinedText(text("yazıyor"), HudColors.STATUS));
            HudCanvas canvas = frame.canvas();
            int top = canvas.height() - HudFrame.EDGE - 36;
            HudRows.sunken(canvas, HudFrame.EDGE, top, 420, 36);
            canvas.text(text("Tamam, çıkıyorum"), HudFrame.EDGE + 12, top + 9, HudColors.TEXT);
            canvas.fill(HudFrame.EDGE + 12 + canvas.textWidth(text("Tamam, çıkıyorum")) + 2, top + 11, 2, 16, HudColors.TEXT);
        });
    }

    private static void typing(HudFrame frame, int above, HudPart... parts) {
        List<HudPart> all = new ArrayList<>(List.of(parts));
        all.add(HudPart.space(-6));
        all.add(HudPart.typing());
        HudLine line = HudLine.of().height(24).left(all.toArray(HudPart[]::new));
        HudCanvas canvas = frame.canvas();
        line.draw(canvas, HudFrame.EDGE, canvas.height() - HudFrame.EDGE - 24 - above, line.width(canvas));
    }

    private static void update(Map<String, Consumer<HudFrame>> boards) {
        boards.put("Guncelleme", frame -> update(frame, HudIcon.DOWNLOAD, HudColors.TEXT, "Güncelleme iniyor", "%12", HudRows.bar(HudBar.smooth(0.12F))));
        boards.put("GuncellemeYari", frame -> update(frame, HudIcon.DOWNLOAD, HudColors.TEXT, "Güncelleme iniyor", "%64", HudRows.bar(HudBar.smooth(0.64F))));
        boards.put("GuncellemeBitti", frame -> update(frame, HudIcon.DONE, HudColors.GREEN, "Güncelleme tamamlandı", null, null));
        boards.put("GuncellemeHazir", frame -> update(frame, HudIcon.DOWNLOAD, HudColors.GOLD, "Yeni sürüm hazır", null,
                HudRows.note(text("Çıkıp girince kurulur."))));
    }

    private static void update(HudFrame frame, HudIcon icon, int color, String title, String part, HudRow more) {
        HudLine line = HudLine.of().height(22).left(HudPart.icon(icon, color), HudPart.text(text(title), HudColors.TEXT));
        if (part != null) line.right(HudPart.text(text(part), HudColors.LABEL));
        frame.panel("test:update", HudSpot.TOP_RIGHT, HudPanel.corner(300, 8).row(line).row(more).build());
    }

    private static void roads(Map<String, Consumer<HudFrame>> boards) {
        HudRow unchecked = HudLine.of().height(22).left(HudPart.square(HudColors.LABEL, false), HudPart.text(text("Kontrol edilmedi"), HudColors.LABEL));
        boards.put("Yol", frame -> {
            draft(frame, "Taslak v12", "· 7 değişiklik", HudColors.GOLD, "Yayında: v11", unchecked);
            looked(frame, "Yol düğümü 214", HudRows.group(2, HudRows.fact(text("Tür"), text("Ana yol"), HudColors.TEXT),
                    HudRows.fact(text("Bağlantı"), text("3"), HudColors.TEXT)), true);
            tools(frame, 0, text("Seç"));
            said(frame, HudIcon.DONE, HudColors.GREEN, "Çarşı alanı seçildi");
            frame.prompts("test:roads", List.of(HudPrompt.of(text("Seç"), HudKey.ATTACK), HudPrompt.of(text("Seçimi bırak"), HudKey.USE)));
        });
        boards.put("YolCiziliyor", frame -> {
            draft(frame, "Taslak v12", "· 8 değişiklik", HudColors.GOLD, "Yayında: v11", unchecked);
            looked(frame, "Boş zemin", HudRows.fact(text("Eğim"), text("Düz"), HudColors.GREEN), false);
            tools(frame, 1, text("Yol çiziliyor").append(colored(" · 3 nokta · 42 blok", HudColors.STATUS)));
            said(frame, HudIcon.DONE, HudColors.GREEN, "Nokta eklendi");
            frame.prompts("test:roads", List.of(HudPrompt.of(text("Nokta ekle"), HudKey.ATTACK), HudPrompt.of(text("Bitir"), HudKey.USE),
                    HudPrompt.of(text("Geri al"), key("Z"))));
        });
        boards.put("YolHata", frame -> {
            draft(frame, "Taslak v12", "· 9 değişiklik", HudColors.GOLD, "Yayında: v11", HudLine.of().height(22)
                    .left(HudPart.icon(HudIcon.ALERT, HudColors.RED), HudPart.text(colored("2 hata", HudColors.RED)
                            .append(colored(" · ", HudColors.LABEL)).append(colored("3 uyarı", HudColors.GOLD)), HudColors.TEXT)));
            looked(frame, "Patika düğümü 87", HudRows.group(2, HudRows.fact(text("Sorun"), text("Yola bağlı değil"), HudColors.RED),
                    HudRows.fact(text("Bağlantı"), text("0"), HudColors.RED)), false);
            tools(frame, 0, text("Seç"));
            said(frame, HudIcon.ALERT, HudColors.RED, "Kontrol: 2 hata, 3 uyarı");
            frame.prompts("test:roads", List.of(HudPrompt.of(text("Seç"), HudKey.ATTACK), HudPrompt.of(text("Sonraki soruna git"), key("N"))));
        });
        boards.put("YolTemiz", frame -> {
            draft(frame, "Taslak v13", "· değişiklik yok", HudColors.LABEL, "Yayında: v13", HudLine.of().height(22)
                    .left(HudPart.icon(HudIcon.DONE, HudColors.GREEN), HudPart.text(text("Kontrol temiz"), HudColors.GREEN)));
            looked(frame, "Alan köşesi 4", HudRows.group(2, HudRows.fact(text("Alan"), text("Pazar yeri"), HudColors.TEXT),
                    HudRows.fact(text("Köşe"), text("4 / en az 3"), HudColors.GREEN)), false);
            tools(frame, 3, text("Alan çiziliyor").append(colored(" · 4 köşe", HudColors.STATUS)));
            said(frame, HudIcon.DONE, HudColors.GREEN, "Köşe eklendi");
            frame.prompts("test:roads", List.of(HudPrompt.of(text("Köşe ekle"), HudKey.ATTACK), HudPrompt.of(text("Alanı kapat"), HudKey.USE),
                    HudPrompt.of(text("Geri al"), key("Z"))));
        });
    }

    private static void draft(HudFrame frame, String version, String changes, int color, String live, HudRow check) {
        frame.panel("test:draft", HudSpot.TOP_LEFT, HudPanel.corner(0, 4).hug().row(HudRows.heading(text("YOL DUZENLEYICI")))
                .row(HudRows.title(text(version).append(colored(" " + changes, color)))).row(HudRows.note(text(live)))
                .row(HudRows.lower(2, check)).build());
    }

    private static void looked(HudFrame frame, String name, HudRow facts, boolean selected) {
        HudPanel.Builder panel = HudPanel.corner(300, 4).arrow(true).row(HudRows.heading(text("BAKILAN"))).row(HudRows.title(text(name))).row(facts);
        if (selected) {
            panel.row(HudRows.divider()).row(HudRows.heading(text("SECILI")))
                    .row(HudRows.ends(text("Çarşı alanı"), HudColors.TEXT, text("12 köşe"), HudColors.LABEL));
        }
        frame.panel("test:looked", HudSpot.LOOK, panel.build());
    }

    private static void tools(HudFrame frame, int inHand, Component doing) {
        List<HudIcon> icons = List.of(HudIcon.TOOL_SELECT, HudIcon.TOOL_ROAD, HudIcon.TOOL_PATH, HudIcon.TOOL_AREA, HudIcon.TOOL_ERASE);
        List<HudMarks.Slot> slots = new ArrayList<>();
        for (int i = 0; i < icons.size(); i++) slots.add(new HudMarks.Slot(icons.get(i), text(Integer.toString(i + 1)), i == inHand));
        frame.hotbarGone();
        int width = HudMarks.slotsWidth(slots.size());
        int height = 30 + HudMarks.slotsHeight();
        HudFrame.Place place = frame.place("test:tools", HudSpot.BOTTOM_CENTRE, 0, width, height, List::of);
        HudMarks.centred(place.canvas(), doing, place.area().y(), HudColors.TEXT);
        HudMarks.slots(place.canvas(), slots, place.area().x(), place.area().y() + 30);
    }

    private static void said(HudFrame frame, HudIcon icon, int color, String words) {
        HudLine line = HudLine.of().height(28).left(HudPart.icon(icon, color), HudPart.outlinedText(text(words), HudColors.TEXT));
        int width = line.width(frame.canvas());
        HudFrame.Place place = frame.place("test:said", HudSpot.BOTTOM_LEFT, 0, width, 28, () -> List.of(words));
        line.draw(place.canvas(), place.area().x(), place.area().y(), width);
    }

    private static void agent(Map<String, Consumer<HudFrame>> boards) {
        boards.put("Ajan", frame -> agent(frame, null, HudColors.STATUS, HudColors.LABEL, false, "Boşta", "· son: saati gündüze çevirdi"));
        boards.put("AjanCalisiyor", frame -> agent(frame, "02:14", HudColors.TEXT, HudColors.GREEN, true, "Çalışıyor", "· çarşıdaki tabelaları okuyor"));
        boards.put("AjanSohbet", frame -> {
            agent(frame, "02:31", HudColors.TEXT, HudColors.GREEN, true, "Çalışıyor", "· yanıtını bekliyor");
            request(frame, "Sohbete yazmak istiyor", "18 sn", HudColors.GOLD, "Merhaba, pazar yeri bugün açık mı?", 0.6F, "2 istek daha bekliyor");
        });
        boards.put("AjanKomut", frame -> {
            agent(frame, "03:05", HudColors.TEXT, HudColors.GREEN, true, "Çalışıyor", "· yanıtını bekliyor");
            request(frame, "Komut çalıştırmak istiyor", "4 sn", HudColors.RED, "/tp Batuhan 120 64 -88", 0.128F, "");
        });
    }

    private static void agent(HudFrame frame, String recording, int color, int square, boolean pulsing, String state, String more) {
        HudLine title = HudLine.of().height(22).left(HudPart.icon(HudIcon.STAR, HudColors.GOLD), HudPart.text(text("Ajan bağlı"), HudColors.TEXT));
        if (recording != null) title.rightGap(6).right(HudPart.square(HudColors.RED, true), HudPart.text(text(recording), HudColors.RED));
        frame.panel("test:agent", HudSpot.TOP_LEFT, HudPanel.corner(340, 6).row(title)
                .row(HudRows.state(text(state).append(colored(" " + more, HudColors.LABEL)), color, square, pulsing)).build());
    }

    private static void request(HudFrame frame, String what, String left, int color, String words, float time, String waiting) {
        HudRow keys = HudRows.lower(2, HudLine.of().left(HudPart.text(text(waiting), HudColors.LABEL)).right(HudPart.key(key("Y")),
                HudPart.text(text("İzin ver"), HudColors.TEXT), HudPart.space(0), HudPart.key(key("N")), HudPart.text(text("Reddet"), HudColors.TEXT)));
        frame.panel("test:request", HudSpot.BESIDE_TOP_LEFT, HudPanel.corner(500, 8).ring(color)
                .row(HudRows.ends(text(what), HudColors.TEXT, text(left), color)).row(HudRows.box(text(words)))
                .row(HudRows.flushBar(HudBar.smooth(time).size(468, 4).fill(color))).row(keys).build());
    }

    private static HudRow state(String words) {
        return HudRows.state(text(words), HudColors.STATUS, HudColors.LABEL, false);
    }

    private static HudPart seat(Identifier image, boolean own) {
        return HudPart.seatImage(image, own);
    }

    private static HudKey key(String name) {
        return HudKey.label(text(name));
    }

    private static net.minecraft.network.chat.MutableComponent text(String words) {
        return Component.literal(words);
    }

    private static net.minecraft.network.chat.MutableComponent colored(String words, int color) {
        return Component.literal(words).withColor(color & 0xFFFFFF);
    }

    private static Identifier face(String name) {
        return Identifier.fromNamespaceAndPath("graphene_gametest", "textures/hud/" + name + ".png");
    }
}

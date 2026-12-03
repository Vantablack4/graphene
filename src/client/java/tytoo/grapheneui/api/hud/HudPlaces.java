package tytoo.grapheneui.api.hud;

import java.util.List;

/** Finds the nearest free place. Everything is in design pixels; nothing here draws. */
final class HudPlaces {
    private HudPlaces() {
    }

    /**
     * The place nearest to {@code wish} inside {@code room} that keeps {@code gap} from every obstacle, or null when
     * there is none.
     */
    static HudArea nearest(HudArea wish, HudArea room, List<HudArea> obstacles, int gap) {
        if (free(wish, room, obstacles, gap)) return wish;
        int[] xs = new int[2 * obstacles.size() + 3];
        int[] ys = new int[xs.length];
        xs[0] = wish.x();
        ys[0] = wish.y();
        xs[1] = room.x();
        ys[1] = room.y();
        xs[2] = room.right() - wish.width();
        ys[2] = room.bottom() - wish.height();
        int count = 3;
        for (HudArea obstacle : obstacles) {
            xs[count] = obstacle.x() - gap - wish.width();
            ys[count++] = obstacle.y() - gap - wish.height();
            xs[count] = obstacle.right() + gap;
            ys[count++] = obstacle.bottom() + gap;
        }
        HudArea best = null;
        int bestCost = Integer.MAX_VALUE;
        for (int x : xs) {
            if (x < room.x() || x + wish.width() > room.right()) continue;
            for (int y : ys) {
                int cost = Math.abs(x - wish.x()) + Math.abs(y - wish.y());
                if (cost >= bestCost) continue;
                HudArea place = new HudArea(x, y, wish.width(), wish.height());
                if (!free(place, room, obstacles, gap)) continue;
                best = place;
                bestCost = cost;
            }
        }
        return best;
    }

    private static boolean free(HudArea place, HudArea room, List<HudArea> obstacles, int gap) {
        if (place.x() < room.x() || place.y() < room.y() || place.right() > room.right() || place.bottom() > room.bottom()) return false;
        for (HudArea obstacle : obstacles) {
            if (place.touches(obstacle, gap)) return false;
        }
        return true;
    }
}

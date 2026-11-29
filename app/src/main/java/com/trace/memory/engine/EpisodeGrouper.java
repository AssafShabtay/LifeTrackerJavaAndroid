package com.trace.memory.engine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Pure heuristics. Missing geography never implies a shared place or a particular activity. */
public final class EpisodeGrouper {
    public static final long MINUTE = 60_000L;
    public static final class Rules {
        public long gap = 20 * MINUTE;
        public long minimumVisit = 5 * MINUTE;
        public long minimumMovement = 2 * MINUTE;
        public double nearbyMeters = 350;
    }
    public static final class Observation {
        public long id, start, end, owner, place;
        public boolean moving;
        public Double lat, lng, endLat, endLng;
        public String name, activity;
    }
    public static final class Episode {
        public final List<Observation> records = new ArrayList<>();
        public long start, end;
        public String title, category;
        private Observation anchor;

        void append(Observation r) {
            if (records.isEmpty()) start = r.start;
            end = Math.max(end, r.end);
            records.add(r);
            if (anchor == null || rank(r) > rank(anchor) ||
                    (rank(r) == rank(anchor) && r.end - r.start > anchor.end - anchor.start)) anchor = r;
            category = anchor.moving ? "Journey" : "Visit";
            if (!anchor.moving) title = anchor.name == null || anchor.name.trim().isEmpty() ? "A place along the way" : anchor.name;
            else title = movementTitle(anchor.activity);
        }
        private static int rank(Observation o) { return !o.moving && o.name != null ? 3 : o.moving ? 2 : 1; }
    }

    public static List<Episode> group(List<Observation> observations, Rules rules) {
        observations.sort(Comparator.comparingLong((Observation o) -> o.start).thenComparing(o -> o.moving).thenComparingLong(o -> o.id));
        List<Episode> result = new ArrayList<>();
        Episode current = null;
        for (Observation o : observations) {
            if (o.end < o.start) continue;
            if (current == null || !connects(current, o, rules)) {
                current = new Episode();
                result.add(current);
            }
            current.append(o);
        }
        result.removeIf(e -> e.end - e.start < (e.anchor.moving ? rules.minimumMovement : rules.minimumVisit));
        return result;
    }

    private static boolean connects(Episode group, Observation next, Rules rules) {
        Observation last = group.records.get(group.records.size() - 1);
        if (next.start - group.end > rules.gap) return false;
        if (!last.moving && !next.moving && last.place > 0 && last.place == next.place) return true;
        Double lat = last.endLat != null ? last.endLat : last.lat;
        Double lng = last.endLng != null ? last.endLng : last.lng;
        if (lat != null && lng != null && next.lat != null && next.lng != null) {
            if (meters(lat, lng, next.lat, next.lng) > rules.nearbyMeters) return false;
            // A substantial visit followed by departure starts a new episode.
            return last.moving || !next.moving || last.end - last.start < rules.gap;
        }
        return last.moving && next.moving && next.activity != null && next.activity.equals(last.activity)
                && next.start - group.end <= 2 * MINUTE;
    }

    public static double meters(double a, double b, double c, double d) {
        double rad = Math.PI / 180;
        double x = Math.sin((c-a)*rad/2), y = Math.sin((d-b)*rad/2);
        double h = x*x + Math.cos(a*rad)*Math.cos(c*rad)*y*y;
        return 12_742_000 * Math.asin(Math.sqrt(Math.min(1, h)));
    }

    private static String movementTitle(String type) {
        if (type == null) return "On the move";
        return switch (type) {
            case "Walking", "On Foot" -> "A walk";
            case "Cycling" -> "A bicycle ride";
            case "Running" -> "A run";
            case "Driving" -> "A drive";
            default -> type.trim().isEmpty() || type.equals("Unknown") ? "On the move" : type;
        };
    }
}

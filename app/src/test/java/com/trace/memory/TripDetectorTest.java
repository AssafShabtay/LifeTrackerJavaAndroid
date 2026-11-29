package com.trace.memory;

import com.trace.memory.engine.TripDetector;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class TripDetectorTest {

    private TripDetector.Stay stay(int day, int hour, int duration, double km) {
        return stay(day, hour, duration, km, null);
    }

    private TripDetector.Stay stay(int day, int hour, int duration, double km, String name) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(2025, Calendar.MARCH, day, hour, 0);
        TripDetector.Stay s = new TripDetector.Stay();
        s.start = c.getTimeInMillis();
        s.end = s.start + duration * TripDetector.HOUR;
        s.distance = km * 1000;
        s.id = day * 100L + hour;
        s.name = name;
        return s;
    }

    @Test
    public void overnightAwayIsSuggestedButDayVisitIsNot() {
        assertEquals(1, TripDetector.detect(Collections.singletonList(stay(5, 18, 15, 120)), 80000, 12 * TripDetector.HOUR).size());
        assertTrue(TripDetector.detect(Collections.singletonList(stay(5, 7, 12, 120)), 80000, 12 * TripDetector.HOUR).isEmpty());
    }

    @Test
    public void returnHomeBreaksTripAndLargeGapsRemainSeparate() {
        assertTrue(TripDetector.detect(Arrays.asList(stay(5, 17, 2, 110), stay(5, 21, 10, 1), stay(6, 8, 2, 120), stay(12, 8, 2, 120)), 80000, 12 * TripDetector.HOUR).isEmpty());
    }

    @Test
    public void continuousStaysAwayMergeIntoSingleTripCandidate() {
        TripDetector.Stay s1 = stay(10, 14, 10, 150, "Paris Hotel");
        TripDetector.Stay s2 = stay(11, 8, 12, 150, "Louvre Cafe");
        List<TripDetector.Candidate> candidates = TripDetector.detect(Arrays.asList(s1, s2), 80000, 12 * TripDetector.HOUR);

        assertEquals(1, candidates.size());
        TripDetector.Candidate trip = candidates.get(0);
        assertEquals(s1.start, trip.start);
        assertEquals(s2.end, trip.end);
        assertEquals("Paris Hotel", trip.destination);
    }

    @Test
    public void stayBelowAwayThresholdBreaksTrip() {
        TripDetector.Stay s1 = stay(10, 14, 10, 120, "Far Place");
        TripDetector.Stay nearHome = stay(11, 8, 5, 20, "Local Spot"); // inside 80km
        TripDetector.Stay s2 = stay(11, 18, 10, 120, "Far Place");

        // Both s1 and s2 independently do not meet minimum 12-hour duration on their own after being broken by nearHome
        assertTrue(TripDetector.detect(Arrays.asList(s1, nearHome, s2), 80000, 12 * TripDetector.HOUR).isEmpty());
    }

    @Test
    public void destinationNameUsesFirstNamedStay() {
        TripDetector.Stay unnamed = stay(10, 14, 10, 120, null);
        TripDetector.Stay named = stay(11, 8, 12, 120, "Rome Resort");
        List<TripDetector.Candidate> candidates = TripDetector.detect(Arrays.asList(unnamed, named), 80000, 12 * TripDetector.HOUR);

        assertEquals(1, candidates.size());
        assertEquals("Rome Resort", candidates.get(0).destination);
    }

    @Test
    public void gapGreaterThan36HoursCreatesSeparateTrips() {
        TripDetector.Stay trip1 = stay(1, 14, 20, 200, "Tokyo");
        TripDetector.Stay trip2 = stay(6, 14, 20, 200, "Osaka");

        List<TripDetector.Candidate> candidates = TripDetector.detect(Arrays.asList(trip1, trip2), 80000, 12 * TripDetector.HOUR);
        assertEquals(2, candidates.size());
        assertEquals("Tokyo", candidates.get(0).destination);
        assertEquals("Osaka", candidates.get(1).destination);
    }
}


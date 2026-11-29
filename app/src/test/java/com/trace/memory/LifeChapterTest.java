package com.trace.memory;

import com.trace.memory.data.MemoryRepository;
import com.trace.memory.engine.JournalDates;
import java.util.Calendar;
import org.junit.Test;
import static org.junit.Assert.*;

public class LifeChapterTest {

    private long time(int year, int month, int day, int hour) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(year, month - 1, day, hour, 0);
        return c.getTimeInMillis();
    }

    @Test
    public void validChapterTitleIsTrimmed() {
        assertEquals("University Years", MemoryRepository.title("  University Years  "));
    }

    @Test(expected = IllegalArgumentException.class)
    public void emptyChapterTitleIsRejected() {
        MemoryRepository.title("   ");
    }

    @Test(expected = IllegalArgumentException.class)
    public void nullChapterTitleIsRejected() {
        MemoryRepository.title(null);
    }

    @Test
    public void validChapterRangeIsAccepted() {
        long start = time(2020, 1, 1, 0);
        long end = time(2024, 6, 1, 0);
        MemoryRepository.range(start, end); // Should not throw
    }

    @Test(expected = IllegalArgumentException.class)
    public void invertedChapterRangeIsRejected() {
        long start = time(2024, 6, 1, 0);
        long end = time(2020, 1, 1, 0);
        MemoryRepository.range(start, end);
    }

    @Test
    public void chapterTripsOverlapCondition() {
        long chapterStart = time(2023, 6, 1, 0);
        long chapterEnd = time(2023, 8, 31, 23);

        // Trip fully inside chapter
        long t1Start = time(2023, 7, 1, 10);
        long t1End = time(2023, 7, 15, 18);
        assertTrue(t1Start <= chapterEnd && t1End >= chapterStart);

        // Trip straddling chapter start
        long t2Start = time(2023, 5, 20, 0);
        long t2End = time(2023, 6, 5, 0);
        assertTrue(t2Start <= chapterEnd && t2End >= chapterStart);

        // Trip completely before chapter
        long t3Start = time(2023, 1, 1, 0);
        long t3End = time(2023, 5, 30, 0);
        assertFalse(t3Start <= chapterEnd && t3End >= chapterStart);

        // Trip completely after chapter
        long t4Start = time(2023, 9, 1, 0);
        long t4End = time(2023, 9, 10, 0);
        assertFalse(t4Start <= chapterEnd && t4End >= chapterStart);
    }

    @Test
    public void journalDatesDayTruncation() {
        long midnight = time(2025, 3, 15, 0);
        long afternoon = time(2025, 3, 15, 14);
        assertEquals(midnight, JournalDates.day(afternoon));
    }

    @Test
    public void memoryDescriptionJoinFormat() {
        assertEquals("First chapter note", MemoryRepository.join("First chapter note", null));
        assertEquals("Second chapter note", MemoryRepository.join("", "Second chapter note"));
        assertEquals("Part 1\n\nPart 2", MemoryRepository.join("Part 1", "Part 2"));
    }
}

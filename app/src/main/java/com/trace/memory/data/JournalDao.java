package com.trace.memory.data;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;
import java.util.List;

@Dao
public interface JournalDao {
    @androidx.room.RawQuery(observedEntities = {Experience.class, MemoryItem.class, TravelJournal.class,
            MemoryGroup.class, GroupEntry.class, ExperiencePlace.class, ExperienceVisit.class, ExperienceMovement.class,
            com.trace.data.model.Place.class, PlaceDetails.class, CaptureDay.class})
    androidx.lifecycle.LiveData<Integer> changes(@androidx.annotation.NonNull androidx.sqlite.db.SupportSQLiteQuery query);
    @Query("SELECT * FROM experiences WHERE id=:id") Experience stored(long id);

    @Query("SELECT * FROM place_details WHERE placeId=:id") PlaceDetails placeDetails(long id);
    @Insert long insert(Experience value);
    @Update void update(Experience value);
    @Query("SELECT * FROM experiences WHERE id=:id AND hidden=0") Experience experience(long id);

    @Insert long insert(TravelJournal value);
    @Update void update(TravelJournal value);
    @Query("SELECT * FROM trips WHERE id=:id") TravelJournal trip(long id);

    @Insert long insert(MemoryGroup value);
    @Update void update(MemoryGroup value);
    @Query("SELECT * FROM memory_groups WHERE id=:id") MemoryGroup group(long id);

    @Insert(onConflict = OnConflictStrategy.IGNORE) long insert(MemoryItem item);
    @Query("SELECT * FROM memory_items WHERE id=:id") MemoryItem item(long id);
    @Query("SELECT * FROM memory_items WHERE uri=:uri") MemoryItem item(String uri);
    @Query("SELECT * FROM memory_items WHERE experienceId=:id ORDER BY capturedAt, id") List<MemoryItem> items(long id);
    @Query("SELECT bucket FROM capture_days ORDER BY bucket DESC LIMIT 1") Long nextBucket();
    @Query("DELETE FROM capture_days WHERE bucket=:bucket") void finish(long bucket);
}

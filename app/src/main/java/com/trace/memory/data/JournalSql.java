package com.trace.memory.data;

import android.database.Cursor;
import com.trace.data.db.ActivityDatabase;
import java.util.ArrayList;
import java.util.List;

/** All callers use a Room transaction or a background executor. Values are always bound. */
public class JournalSql {
    protected final ActivityDatabase db;
    public JournalSql(ActivityDatabase db) { this.db = db; }

    public interface Mapper<T> { T read(Cursor cursor); }

    public <T> List<T> rows(String sql, Mapper<T> mapper, Object... args) {
        List<T> values = new ArrayList<>();
        try (Cursor cursor = db.query(sql, args)) {
            while (cursor.moveToNext()) values.add(mapper.read(cursor));
        }
        return values;
    }

    public long number(String sql, Object... args) {
        try (Cursor cursor = db.query(sql, args)) {
            return cursor.moveToFirst() ? cursor.getLong(0) : 0;
        }
    }

    public String string(String sql, Object... args) {
        try (Cursor cursor = db.query(sql, args)) {
            return cursor.moveToFirst() ? cursor.getString(0) : null;
        }
    }

    public void execute(String sql, Object... args) {
        db.getOpenHelper().getWritableDatabase().execSQL(sql, args);
    }
}

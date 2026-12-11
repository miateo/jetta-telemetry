package dev.jetta.telemetry;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

final class Trips extends SQLiteOpenHelper {
    Trips(Context c) { super(c, "trips.db", null, 1); }
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE trip(id INTEGER PRIMARY KEY, start_ms INTEGER NOT NULL, end_ms INTEGER)");
        db.execSQL("CREATE UNIQUE INDEX one_open ON trip((1)) WHERE end_ms IS NULL");
    }
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        throw new IllegalStateException("Unknown trip schema");
    }
    void start() {
        getWritableDatabase().execSQL("INSERT OR IGNORE INTO trip(start_ms) VALUES(?)", new Object[]{System.currentTimeMillis()});
    }
    void stop() {
        getWritableDatabase().execSQL("UPDATE trip SET end_ms=? WHERE end_ms IS NULL", new Object[]{System.currentTimeMillis()});
    }
    boolean active() {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT 1 FROM trip WHERE end_ms IS NULL", null)) {
            return c.moveToFirst();
        }
    }
    String recent() {
        StringBuilder lines = new StringBuilder();
        java.text.DateFormat fmt = java.text.DateFormat.getDateTimeInstance();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT start_ms,end_ms FROM trip ORDER BY id DESC LIMIT 10", null)) {
            while (c.moveToNext()) {
                lines.append(fmt.format(new java.util.Date(c.getLong(0)))).append(" → ");
                lines.append(c.isNull(1) ? "In progress" : fmt.format(new java.util.Date(c.getLong(1)))).append("\n");
            }
        }
        return lines.length() == 0 ? "No trips yet" : lines.toString().trim();
    }
}

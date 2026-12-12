package dev.jetta.telemetry;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

final class Trips extends SQLiteOpenHelper {
    Trips(Context c) { super(c, "trips.db", null, 2); }
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE trip(id INTEGER PRIMARY KEY, start_ms INTEGER NOT NULL, end_ms INTEGER)");
        db.execSQL("CREATE UNIQUE INDEX one_open ON trip((1)) WHERE end_ms IS NULL");
        createSamples(db);
    }
    private static void createSamples(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE observation(id INTEGER PRIMARY KEY, trip_id INTEGER NOT NULL REFERENCES trip(id), metric TEXT NOT NULL, value REAL NOT NULL, received_ms INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX observation_trip ON observation(trip_id,metric)");
        db.execSQL("CREATE TRIGGER bound_observations AFTER INSERT ON observation BEGIN DELETE FROM observation WHERE id <= NEW.id - 20000; END");
    }
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion == 1 && newVersion == 2) createSamples(db);
        else throw new IllegalStateException("Unknown trip schema");
    }
    void start() {
        getWritableDatabase().execSQL("INSERT OR IGNORE INTO trip(start_ms) VALUES(?)", new Object[]{System.currentTimeMillis()});
    }
    void stop() {
        getWritableDatabase().execSQL("UPDATE trip SET end_ms=? WHERE end_ms IS NULL", new Object[]{System.currentTimeMillis()});
    }
    void record(VehicleFeed.Metric metric,double value,long receivedMs) {
        if (!metric.valid(value)) return;
        getWritableDatabase().execSQL("INSERT INTO observation(trip_id,metric,value,received_ms) SELECT id,?,?,? FROM trip WHERE end_ms IS NULL",
                new Object[]{metric.name(),value,receivedMs});
    }
    boolean active() {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT 1 FROM trip WHERE end_ms IS NULL", null)) {
            return c.moveToFirst();
        }
    }
    String recent() {
        StringBuilder lines = new StringBuilder();
        java.text.DateFormat fmt = java.text.DateFormat.getDateTimeInstance();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT t.start_ms,t.end_ms,COUNT(o.id),MIN(CASE WHEN o.metric='VOLTAGE' THEN o.value END),MAX(CASE WHEN o.metric='VOLTAGE' THEN o.value END) FROM (SELECT * FROM trip ORDER BY id DESC LIMIT 10) t LEFT JOIN observation o ON o.trip_id=t.id GROUP BY t.id ORDER BY t.id DESC", null)) {
            while (c.moveToNext()) {
                lines.append(fmt.format(new java.util.Date(c.getLong(0)))).append(" → ");
                lines.append(c.isNull(1) ? "In progress" : fmt.format(new java.util.Date(c.getLong(1))));
                lines.append(" · ").append(c.getInt(2)).append(" retained samples");
                if (!c.isNull(3)) lines.append(String.format(java.util.Locale.ROOT," · %.2f–%.2f V",c.getDouble(3),c.getDouble(4)));
                lines.append("\n");
            }
        }
        return lines.length() == 0 ? "No trips yet" : lines.toString().trim();
    }
}

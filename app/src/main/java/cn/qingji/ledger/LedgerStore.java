package cn.qingji.ledger;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.io.File;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 本地 SQLite 账本存储（v5 起支持 pet_state 像素小猫电子宠物状态表）。
 */
public class LedgerStore extends SQLiteOpenHelper {

    private static final String DATABASE_NAME = "ledger.db";
    private static final int DATABASE_VERSION = 8;

    public LedgerStore(Context context) {
        this(context, DATABASE_NAME);
    }

    public LedgerStore(Context context, String name) {
        super(context, name, null, DATABASE_VERSION);
    }

    private void createEntries(SQLiteDatabase db, String table) {
        db.execSQL("CREATE TABLE " + table
                + " (_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + " cents INTEGER NOT NULL CHECK(cents BETWEEN 1 AND 9999999999),"
                + " category INTEGER NOT NULL CHECK(category BETWEEN 0 AND 3),"
                + " necessity INTEGER NOT NULL CHECK(necessity IN (0, 1)),"
                + " date TEXT NOT NULL,"
                + " note TEXT NOT NULL)");
    }

    private void createBudgets(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS budgets"
                + " (year_month TEXT PRIMARY KEY,"
                + " limit_cents INTEGER NOT NULL CHECK(limit_cents >= 0 AND limit_cents <= 9999999999),"
                + " nec_limit_cents INTEGER NOT NULL DEFAULT 0 CHECK(nec_limit_cents >= 0 AND nec_limit_cents <= 9999999999),"
                + " unnec_limit_cents INTEGER NOT NULL DEFAULT 0 CHECK(unnec_limit_cents >= 0 AND unnec_limit_cents <= 9999999999))");
    }

    private void createPetState(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS pet_state"
                + " (id INTEGER PRIMARY KEY CHECK(id=1),"
                + " name TEXT NOT NULL,"
                + " fish INTEGER NOT NULL,"
                + " total_fish INTEGER NOT NULL,"
                + " exp INTEGER NOT NULL,"
                + " fed_count INTEGER NOT NULL,"
                + " pet_count INTEGER NOT NULL,"
                + " last_checkin_date TEXT NOT NULL,"
                + " daily_entries_date TEXT NOT NULL,"
                + " daily_entries_count INTEGER NOT NULL,"
                + " active_month TEXT NOT NULL DEFAULT '',"
                + " costume_override TEXT NOT NULL DEFAULT '',"
                + " species TEXT NOT NULL DEFAULT 'CAT',"
                + " pet_enabled INTEGER NOT NULL DEFAULT 1)");
    }

    private void ensureColumnExists(
            SQLiteDatabase db, String table, String column, String columnDef) {
        boolean found = false;
        try (Cursor c = db.rawQuery("PRAGMA table_info(" + table + ")", null)) {
            int nameIdx = c.getColumnIndex("name");
            while (c.moveToNext()) {
                if (nameIdx >= 0 && column.equals(c.getString(nameIdx))) {
                    found = true;
                    break;
                }
            }
        }
        if (!found) {
            db.execSQL("ALTER TABLE " + table + " ADD COLUMN " + column + " " + columnDef);
        }
    }

    private void ensureLatestSchema(SQLiteDatabase db) {
        createBudgets(db);
        createPetState(db);
        ensureColumnExists(
                db,
                "budgets",
                "nec_limit_cents",
                "INTEGER NOT NULL DEFAULT 0 CHECK(nec_limit_cents >= 0 AND nec_limit_cents <= 9999999999)");
        ensureColumnExists(
                db,
                "budgets",
                "unnec_limit_cents",
                "INTEGER NOT NULL DEFAULT 0 CHECK(unnec_limit_cents >= 0 AND unnec_limit_cents <= 9999999999)");
        ensureColumnExists(
                db,
                "pet_state",
                "active_month",
                "TEXT NOT NULL DEFAULT ''");
        ensureColumnExists(
                db,
                "pet_state",
                "costume_override",
                "TEXT NOT NULL DEFAULT ''");
        ensureColumnExists(
                db,
                "pet_state",
                "species",
                "TEXT NOT NULL DEFAULT 'CAT'");
        ensureColumnExists(
                db,
                "pet_state",
                "pet_enabled",
                "INTEGER NOT NULL DEFAULT 1");
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        createEntries(db, "entries");
        db.execSQL("CREATE INDEX entries_date ON entries(date DESC, _id DESC)");
        createBudgets(db);
        createPetState(db);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (newVersion == DATABASE_VERSION && (oldVersion == 1 || oldVersion == 2)) {
            long seq = 0L;
            try (Cursor cursor = db.rawQuery(
                    "SELECT seq FROM sqlite_sequence WHERE name='entries'", null)) {
                if (cursor.moveToFirst()) {
                    seq = cursor.getLong(0);
                }
            }
            createEntries(db, "entries_v3");
            // 历史版本未记录消费性质：旧“饮食”默认归为必要(1)，其余归为非必要(0)
            db.execSQL("INSERT INTO entries_v3 (_id,cents,category,necessity,date,note) "
                    + "SELECT _id,cents,category,CASE WHEN category=0 THEN 1 ELSE 0 END,date,note FROM entries");
            db.execSQL("DROP TABLE entries");
            db.execSQL("ALTER TABLE entries_v3 RENAME TO entries");
            db.execSQL("UPDATE sqlite_sequence SET seq=MAX(seq,?) WHERE name='entries'",
                    new Object[]{seq});
            db.execSQL("INSERT INTO sqlite_sequence(name,seq) SELECT 'entries',? "
                    + "WHERE NOT EXISTS (SELECT 1 FROM sqlite_sequence WHERE name='entries')",
                    new Object[]{seq});
            db.execSQL("CREATE INDEX entries_date ON entries(date DESC, _id DESC)");
            ensureLatestSchema(db);
            return;
        }
        if (newVersion == DATABASE_VERSION && (oldVersion >= 3 && oldVersion <= 7)) {
            ensureLatestSchema(db);
            return;
        }
        throw new IllegalStateException("暂不支持此账本版本，请保留应用并联系开发者");
    }

    private List<LedgerEntry> queryEntries(String selection, String[] selectionArgs) {
        List<LedgerEntry> result = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.query(
                "entries", null, selection, selectionArgs, null, null, "date DESC, _id DESC")) {
            int idCol = c.getColumnIndexOrThrow("_id");
            int centsCol = c.getColumnIndexOrThrow("cents");
            int categoryCol = c.getColumnIndexOrThrow("category");
            int necessityCol = c.getColumnIndexOrThrow("necessity");
            int dateCol = c.getColumnIndexOrThrow("date");
            int noteCol = c.getColumnIndexOrThrow("note");
            while (c.moveToNext()) {
                result.add(new LedgerEntry(
                        c.getLong(idCol),
                        c.getLong(centsCol),
                        c.getInt(categoryCol),
                        c.getInt(necessityCol),
                        LocalDate.parse(c.getString(dateCol)),
                        c.getString(noteCol)));
            }
        }
        return result;
    }

    public List<LedgerEntry> month(YearMonth yearMonth) {
        String start = yearMonth.atDay(1).toString();
        String end = yearMonth.plusMonths(1).atDay(1).toString();
        return queryEntries("date>=? AND date<?", new String[]{start, end});
    }

    public List<LedgerEntry> all() {
        return queryEntries(null, null);
    }

    public long save(LedgerEntry entry) {
        ContentValues values = new ContentValues();
        values.put("cents", entry.cents);
        values.put("category", entry.category);
        values.put("necessity", entry.necessity);
        values.put("date", entry.date.toString());
        values.put("note", entry.note);

        SQLiteDatabase db = getWritableDatabase();
        if (entry.id == 0L) {
            return db.insertOrThrow("entries", null, values);
        }
        int affected = db.update("entries", values, "_id=?", new String[]{Long.toString(entry.id)});
        if (affected == 1) {
            return entry.id;
        }
        throw new IllegalStateException("这笔账单已不存在，请返回后重试");
    }

    public void delete(long id) {
        SQLiteDatabase db = getWritableDatabase();
        int affected = db.delete("entries", "_id=?", new String[]{Long.toString(id)});
        if (affected != 1) {
            throw new IllegalStateException("这笔账单已不存在，请返回后重试");
        }
    }

    /**
     * 账单导入结果统计。
     */
    public static final class ImportResult {
        public final int added;
        public final int skipped;

        public ImportResult(int added, int skipped) {
            this.added = added;
            this.skipped = skipped;
        }
    }

    /**
     * 批量导入账单（支持合并去重或覆盖现有账本）。
     */
    public ImportResult importEntries(List<LedgerEntry> entries, boolean replaceAll) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            Set<String> existingKeys = new HashSet<>();
            if (replaceAll) {
                db.delete("entries", null, null);
            } else {
                for (LedgerEntry existing : all()) {
                    existingKeys.add(LedgerBackup.dedupKey(existing));
                }
            }
            int added = 0;
            int skipped = 0;
            for (LedgerEntry entry : entries) {
                String key = LedgerBackup.dedupKey(entry);
                if (!replaceAll && existingKeys.contains(key)) {
                    skipped++;
                    continue;
                }
                ContentValues values = new ContentValues();
                values.put("cents", entry.cents);
                values.put("category", entry.category);
                values.put("necessity", entry.necessity);
                values.put("date", entry.date.toString());
                values.put("note", entry.note);
                db.insertOrThrow("entries", null, values);
                existingKeys.add(key);
                added++;
            }
            db.setTransactionSuccessful();
            return new ImportResult(added, skipped);
        } finally {
            db.endTransaction();
        }
    }

    /**
     * 只读读取外部导出的 SQLite 数据库文件（兼容旧版 v1/v2 无 necessity 列及新版 v3）。
     */
    public List<LedgerEntry> readExternalSqlite(File dbFile) {
        SQLiteDatabase external = SQLiteDatabase.openDatabase(
                dbFile.getAbsolutePath(),
                null,
                SQLiteDatabase.OPEN_READONLY | SQLiteDatabase.NO_LOCALIZED_COLLATORS);
        try {
            Set<String> columns = new HashSet<>();
            try (Cursor info = external.rawQuery("PRAGMA table_info(entries)", null)) {
                int nameCol = info.getColumnIndexOrThrow("name");
                while (info.moveToNext()) {
                    columns.add(info.getString(nameCol));
                }
            }
            if (!columns.contains("cents")
                    || !columns.contains("category")
                    || !columns.contains("date")
                    || !columns.contains("note")) {
                throw new IllegalArgumentException("数据库文件不包含有效的轻记账账单表");
            }
            boolean hasNecessity = columns.contains("necessity");
            List<LedgerEntry> result = new ArrayList<>();
            try (Cursor c = external.query(
                    "entries", null, null, null, null, null, "date DESC, _id DESC")) {
                int centsCol = c.getColumnIndexOrThrow("cents");
                int categoryCol = c.getColumnIndexOrThrow("category");
                int necessityCol = hasNecessity ? c.getColumnIndexOrThrow("necessity") : -1;
                int dateCol = c.getColumnIndexOrThrow("date");
                int noteCol = c.getColumnIndexOrThrow("note");
                while (c.moveToNext()) {
                    int category = c.getInt(categoryCol);
                    int necessity = hasNecessity
                            ? c.getInt(necessityCol)
                            : (category == LedgerEntry.CATEGORY_FOOD
                                    ? LedgerEntry.NECESSITY_NECESSARY
                                    : LedgerEntry.NECESSITY_UNNECESSARY);
                    result.add(new LedgerEntry(
                            0L,
                            c.getLong(centsCol),
                            category,
                            necessity,
                            LocalDate.parse(c.getString(dateCol)),
                            c.getString(noteCol)));
                }
            }
            return result;
        } finally {
            external.close();
        }
    }

    public Map<String, Long> allBudgets() {
        Map<String, Long> result = new LinkedHashMap<>();
        for (Map.Entry<String, BudgetLogic.SplitLimit> entry : allSplitBudgets().entrySet()) {
            result.put(entry.getKey(), entry.getValue().effectiveTotal());
        }
        return result;
    }

    public Map<String, BudgetLogic.SplitLimit> allSplitBudgets() {
        Map<String, BudgetLogic.SplitLimit> result = new LinkedHashMap<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.query("budgets", null, null, null, null, null, "year_month ASC")) {
            int keyCol = c.getColumnIndexOrThrow("year_month");
            int valCol = c.getColumnIndexOrThrow("limit_cents");
            int necCol = c.getColumnIndex("nec_limit_cents");
            int unnecCol = c.getColumnIndex("unnec_limit_cents");
            while (c.moveToNext()) {
                long total = c.getLong(valCol);
                long nec = necCol >= 0 ? c.getLong(necCol) : 0L;
                long unnec = unnecCol >= 0 ? c.getLong(unnecCol) : 0L;
                BudgetLogic.SplitLimit limit = (nec > 0L || unnec > 0L)
                        ? BudgetLogic.SplitLimit.ofSplit(nec, unnec)
                        : BudgetLogic.SplitLimit.ofLegacyTotal(total);
                result.put(c.getString(keyCol), limit);
            }
        }
        return result;
    }

    public long getMonthlyBudget(YearMonth ym) {
        return getMonthlySplitBudget(ym).effectiveTotal();
    }

    public BudgetLogic.SplitLimit getMonthlySplitBudget(YearMonth ym) {
        return BudgetLogic.resolveSplitLimit(allSplitBudgets(), ym);
    }

    public long monthTotalCents(YearMonth ym) {
        String start = ym.atDay(1).toString();
        String end = ym.plusMonths(1).atDay(1).toString();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT COALESCE(SUM(cents), 0) FROM entries WHERE date>=? AND date<?",
                new String[]{start, end})) {
            return c.moveToFirst() ? c.getLong(0) : 0L;
        }
    }

    public long monthNecessaryCents(YearMonth ym) {
        return monthCentsByNecessity(ym, LedgerEntry.NECESSITY_NECESSARY);
    }

    public long monthUnnecessaryCents(YearMonth ym) {
        return monthCentsByNecessity(ym, LedgerEntry.NECESSITY_UNNECESSARY);
    }

    private long monthCentsByNecessity(YearMonth ym, int necessity) {
        String start = ym.atDay(1).toString();
        String end = ym.plusMonths(1).atDay(1).toString();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT COALESCE(SUM(cents), 0) FROM entries WHERE date>=? AND date<? AND necessity=?",
                new String[]{start, end, Integer.toString(necessity)})) {
            return c.moveToFirst() ? c.getLong(0) : 0L;
        }
    }

    public int dayEntryCount(LocalDate day) {
        if (day == null) {
            return 0;
        }
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT COUNT(*) FROM entries WHERE date=?",
                new String[]{day.toString()})) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    public long dayNecessaryCents(LocalDate day) {
        if (day == null) {
            return 0L;
        }
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT COALESCE(SUM(cents), 0) FROM entries WHERE date=? AND necessity=?",
                new String[]{day.toString(), Integer.toString(LedgerEntry.NECESSITY_NECESSARY)})) {
            return c.moveToFirst() ? c.getLong(0) : 0L;
        }
    }

    public void setMonthlyBudget(YearMonth ym, long limitCents, boolean applyAsDefault) {
        if (limitCents < 1L || limitCents > LedgerEntry.MAX_CENTS) {
            throw new IllegalArgumentException("金额须在 0.01～99,999,999.99 元之间");
        }
        writeBudgetRows(ym, limitCents, 0L, 0L, applyAsDefault);
    }

    public void setMonthlySplitBudget(
            YearMonth ym, long necCents, long unnecCents, boolean applyAsDefault) {
        if (necCents < 0L || unnecCents < 0L
                || necCents > LedgerEntry.MAX_CENTS || unnecCents > LedgerEntry.MAX_CENTS) {
            throw new IllegalArgumentException("金额须在 0～99,999,999.99 元之间");
        }
        long total = necCents + unnecCents;
        if (total < 1L || total > LedgerEntry.MAX_CENTS) {
            throw new IllegalArgumentException("必要额度与非必要额度合计须大于 0 且不超过 99,999,999.99 元");
        }
        writeBudgetRows(ym, total, necCents, unnecCents, applyAsDefault);
    }

    private void writeBudgetRows(
            YearMonth ym, long totalCents, long necCents, long unnecCents, boolean applyAsDefault) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            if (ym != null) {
                ContentValues v = new ContentValues();
                v.put("year_month", ym.toString());
                v.put("limit_cents", totalCents);
                v.put("nec_limit_cents", necCents);
                v.put("unnec_limit_cents", unnecCents);
                db.insertWithOnConflict("budgets", null, v, SQLiteDatabase.CONFLICT_REPLACE);
            }
            if (applyAsDefault) {
                ContentValues def = new ContentValues();
                def.put("year_month", BudgetLogic.DEFAULT_KEY);
                def.put("limit_cents", totalCents);
                def.put("nec_limit_cents", necCents);
                def.put("unnec_limit_cents", unnecCents);
                db.insertWithOnConflict("budgets", null, def, SQLiteDatabase.CONFLICT_REPLACE);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public void clearMonthlyBudget(YearMonth ym, boolean clearDefault) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            if (clearDefault) {
                db.delete("budgets", "year_month=?", new String[]{BudgetLogic.DEFAULT_KEY});
                if (ym != null) {
                    db.delete("budgets", "year_month=?", new String[]{ym.toString()});
                }
            } else if (ym != null) {
                boolean hasDefault = allSplitBudgets().containsKey(BudgetLogic.DEFAULT_KEY);
                if (hasDefault) {
                    // 存在默认限额时写入 0，表示仅取消本月限额而不影响其他月份
                    ContentValues v = new ContentValues();
                    v.put("year_month", ym.toString());
                    v.put("limit_cents", 0L);
                    v.put("nec_limit_cents", 0L);
                    v.put("unnec_limit_cents", 0L);
                    db.insertWithOnConflict("budgets", null, v, SQLiteDatabase.CONFLICT_REPLACE);
                } else {
                    db.delete("budgets", "year_month=?", new String[]{ym.toString()});
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public void importBudgets(Map<String, Long> budgets, boolean replaceAll) {
        importSplitBudgets(budgets, null, replaceAll);
    }

    public void importSplitBudgets(
            Map<String, Long> legacyBudgets,
            Map<String, BudgetLogic.SplitLimit> splitBudgets,
            boolean replaceAll) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            if (replaceAll) {
                db.delete("budgets", null, null);
            }
            int conflictAlgo = replaceAll
                    ? SQLiteDatabase.CONFLICT_REPLACE
                    : SQLiteDatabase.CONFLICT_IGNORE;
            if (legacyBudgets != null && !legacyBudgets.isEmpty()) {
                for (Map.Entry<String, Long> item : legacyBudgets.entrySet()) {
                    if (splitBudgets != null && splitBudgets.containsKey(item.getKey())) {
                        continue;
                    }
                    long val = item.getValue();
                    if (val < 0L || val > LedgerEntry.MAX_CENTS) {
                        continue;
                    }
                    ContentValues v = new ContentValues();
                    v.put("year_month", item.getKey());
                    v.put("limit_cents", val);
                    v.put("nec_limit_cents", 0L);
                    v.put("unnec_limit_cents", 0L);
                    db.insertWithOnConflict("budgets", null, v, conflictAlgo);
                }
            }
            if (splitBudgets != null && !splitBudgets.isEmpty()) {
                for (Map.Entry<String, BudgetLogic.SplitLimit> item : splitBudgets.entrySet()) {
                    BudgetLogic.SplitLimit sl = item.getValue();
                    if (sl == null || sl.effectiveTotal() > LedgerEntry.MAX_CENTS) {
                        continue;
                    }
                    ContentValues v = new ContentValues();
                    v.put("year_month", item.getKey());
                    v.put("limit_cents", sl.effectiveTotal());
                    v.put("nec_limit_cents", sl.necCents);
                    v.put("unnec_limit_cents", sl.unnecCents);
                    db.insertWithOnConflict("budgets", null, v, conflictAlgo);
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public PetLogic.PetState getOrCreatePetState() {
        SQLiteDatabase db = getWritableDatabase();
        try (Cursor c = db.query("pet_state", null, "id=1", null, null, null, null)) {
            if (c.moveToFirst()) {
                int monthCol = c.getColumnIndex("active_month");
                String activeMonth = monthCol >= 0 ? c.getString(monthCol) : "";
                int costumeCol = c.getColumnIndex("costume_override");
                String costumeOverride = costumeCol >= 0 ? c.getString(costumeCol) : "";
                int speciesCol = c.getColumnIndex("species");
                String species = speciesCol >= 0 ? c.getString(speciesCol) : PetLogic.Species.CAT.id;
                int enabledCol = c.getColumnIndex("pet_enabled");
                boolean enabled = enabledCol < 0 || c.getInt(enabledCol) != 0;
                return new PetLogic.PetState(
                        c.getString(c.getColumnIndexOrThrow("name")),
                        c.getInt(c.getColumnIndexOrThrow("fish")),
                        c.getInt(c.getColumnIndexOrThrow("total_fish")),
                        c.getInt(c.getColumnIndexOrThrow("exp")),
                        c.getInt(c.getColumnIndexOrThrow("fed_count")),
                        c.getInt(c.getColumnIndexOrThrow("pet_count")),
                        c.getString(c.getColumnIndexOrThrow("last_checkin_date")),
                        c.getString(c.getColumnIndexOrThrow("daily_entries_date")),
                        c.getInt(c.getColumnIndexOrThrow("daily_entries_count")),
                        activeMonth,
                        costumeOverride,
                        species,
                        enabled);
            }
        }
        PetLogic.PetState seeded = PetLogic.seedInitialState(all(), YearMonth.now());
        savePetState(seeded);
        return seeded;
    }

    /**
     * 检查并执行月初小猫等级重置，如有月份变更或首次绑定则返回结果并落盘。
     */
    public PetLogic.ResetResult ensurePetMonth(YearMonth currentMonth) {
        PetLogic.PetState cur = getOrCreatePetState();
        PetLogic.ResetResult result = PetLogic.resetIfNewMonth(cur, currentMonth);
        if (result.didReset || !result.state.activeMonth.equals(cur.activeMonth)) {
            savePetState(result.state);
        }
        return result;
    }

    public void savePetState(PetLogic.PetState state) {
        if (state == null) {
            return;
        }
        SQLiteDatabase db = getWritableDatabase();
        ContentValues v = new ContentValues();
        v.put("id", 1);
        v.put("name", state.name);
        v.put("fish", state.fish);
        v.put("total_fish", state.totalFish);
        v.put("exp", state.exp);
        v.put("fed_count", state.fedCount);
        v.put("pet_count", state.petCount);
        v.put("last_checkin_date", state.lastCheckinDate);
        v.put("daily_entries_date", state.dailyEntriesDate);
        v.put("daily_entries_count", state.dailyEntriesCount);
        v.put("active_month", state.activeMonth);
        v.put("costume_override", state.costumeOverride);
        v.put("species", state.species);
        v.put("pet_enabled", state.enabled ? 1 : 0);
        db.insertWithOnConflict("pet_state", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public PetLogic.PetState renamePet(String newName) {
        PetLogic.PetState cur = ensurePetMonth(YearMonth.now()).state;
        PetLogic.PetState renamed = new PetLogic.PetState(
                newName,
                cur.fish,
                cur.totalFish,
                cur.exp,
                cur.fedCount,
                cur.petCount,
                cur.lastCheckinDate,
                cur.dailyEntriesDate,
                cur.dailyEntriesCount,
                cur.activeMonth,
                cur.costumeOverride,
                cur.species,
                cur.enabled);
        savePetState(renamed);
        return renamed;
    }

    public PetLogic.PetState setPetCostumeOverride(String costumeId) {
        PetLogic.PetState cur = ensurePetMonth(YearMonth.now()).state;
        PetLogic.PetState updated = PetLogic.withCostumeOverride(cur, costumeId);
        savePetState(updated);
        return updated;
    }

    public PetLogic.PetState setPetSpecies(PetLogic.Species species) {
        PetLogic.PetState cur = ensurePetMonth(YearMonth.now()).state;
        PetLogic.PetState updated = PetLogic.withSpecies(cur, species);
        savePetState(updated);
        return updated;
    }

    public PetLogic.PetState setPetEnabled(boolean enabled) {
        PetLogic.PetState cur = ensurePetMonth(YearMonth.now()).state;
        PetLogic.PetState updated = PetLogic.withEnabled(cur, enabled);
        savePetState(updated);
        return updated;
    }
}

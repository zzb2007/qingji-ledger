package cn.qingji.ledger;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 账本 JSON 备份序列化/解析、SQLite 文件头识别与合并去重辅助类。
 */
public final class LedgerBackup {

    private static final byte[] SQLITE_MAGIC =
            "SQLite format 3\0".getBytes(StandardCharsets.US_ASCII);

    private LedgerBackup() {
    }

    public static boolean isSqliteHeader(byte[] bytes) {
        if (bytes == null || bytes.length < SQLITE_MAGIC.length) {
            return false;
        }
        for (int i = 0; i < SQLITE_MAGIC.length; i++) {
            if (bytes[i] != SQLITE_MAGIC[i]) {
                return false;
            }
        }
        return true;
    }

    public static String dedupKey(LedgerEntry entry) {
        return entry.date + "|" + entry.cents + "|" + entry.category + "|" + entry.note;
    }

    /**
     * 完整备份数据模型（包含账单、月度限额、拆分限额配置与像素小猫状态）。
     */
    public static final class BackupData {
        public final List<LedgerEntry> entries;
        public final Map<String, Long> budgets;
        public final Map<String, BudgetLogic.SplitLimit> budgetSplits;
        public final PetLogic.PetState pet;

        public BackupData(List<LedgerEntry> entries, Map<String, Long> budgets) {
            this(entries, budgets, Collections.emptyMap(), null);
        }

        public BackupData(
                List<LedgerEntry> entries,
                Map<String, Long> budgets,
                PetLogic.PetState pet) {
            this(entries, budgets, Collections.emptyMap(), pet);
        }

        public BackupData(
                List<LedgerEntry> entries,
                Map<String, Long> budgets,
                Map<String, BudgetLogic.SplitLimit> budgetSplits,
                PetLogic.PetState pet) {
            this.entries = entries;
            this.budgets = budgets;
            this.budgetSplits = budgetSplits == null ? Collections.emptyMap() : budgetSplits;
            this.pet = pet;
        }
    }

    public static String toJson(List<LedgerEntry> entries) {
        return toJson(entries, null, null, null);
    }

    public static String toJson(List<LedgerEntry> entries, Map<String, Long> budgets) {
        return toJson(entries, budgets, null, null);
    }

    public static String toJson(
            List<LedgerEntry> entries,
            Map<String, Long> budgets,
            PetLogic.PetState pet) {
        return toJson(entries, budgets, null, pet);
    }

    public static String toJson(
            List<LedgerEntry> entries,
            Map<String, Long> budgets,
            Map<String, BudgetLogic.SplitLimit> budgetSplits,
            PetLogic.PetState pet) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\n  \"version\": 8,\n  \"entries\": [");
        for (int i = 0; i < entries.size(); i++) {
            LedgerEntry e = entries.get(i);
            if (i > 0) {
                sb.append(',');
            }
            sb.append("\n    {");
            sb.append("\"cents\":").append(e.cents).append(',');
            sb.append("\"category\":").append(e.category).append(',');
            sb.append("\"necessity\":").append(e.necessity).append(',');
            sb.append("\"date\":\"").append(e.date.toString()).append("\",");
            sb.append("\"note\":");
            appendJsonString(sb, e.note);
            sb.append('}');
        }
        if (!entries.isEmpty()) {
            sb.append('\n');
        }
        sb.append("  ]");
        if (budgets != null && !budgets.isEmpty()) {
            sb.append(",\n  \"budgets\": {");
            int idx = 0;
            for (Map.Entry<String, Long> item : budgets.entrySet()) {
                if (idx > 0) {
                    sb.append(',');
                }
                sb.append("\n    ");
                appendJsonString(sb, item.getKey());
                sb.append(':').append(item.getValue());
                idx++;
            }
            sb.append("\n  }");
        }
        if (budgetSplits != null && !budgetSplits.isEmpty()) {
            boolean hasAnySplit = false;
            for (BudgetLogic.SplitLimit sl : budgetSplits.values()) {
                if (sl != null && (sl.hasSplit() || sl.effectiveTotal() == 0L)) {
                    hasAnySplit = true;
                    break;
                }
            }
            if (hasAnySplit) {
                sb.append(",\n  \"budgetSplits\": {");
                int idx = 0;
                for (Map.Entry<String, BudgetLogic.SplitLimit> item : budgetSplits.entrySet()) {
                    BudgetLogic.SplitLimit sl = item.getValue();
                    if (sl == null || (!sl.hasSplit() && sl.effectiveTotal() > 0L)) {
                        continue;
                    }
                    if (idx > 0) {
                        sb.append(',');
                    }
                    sb.append("\n    ");
                    appendJsonString(sb, item.getKey());
                    sb.append(":{\"nec\":").append(sl.necCents)
                            .append(",\"unnec\":").append(sl.unnecCents).append('}');
                    idx++;
                }
                sb.append("\n  }");
            }
        }
        if (pet != null) {
            sb.append(",\n  \"pet\": {");
            sb.append("\"name\":");
            appendJsonString(sb, pet.name);
            sb.append(",\"fish\":").append(pet.fish);
            sb.append(",\"totalFish\":").append(pet.totalFish);
            sb.append(",\"exp\":").append(pet.exp);
            sb.append(",\"fedCount\":").append(pet.fedCount);
            sb.append(",\"petCount\":").append(pet.petCount);
            sb.append(",\"lastCheckinDate\":");
            appendJsonString(sb, pet.lastCheckinDate);
            sb.append(",\"dailyEntriesDate\":");
            appendJsonString(sb, pet.dailyEntriesDate);
            sb.append(",\"dailyEntriesCount\":").append(pet.dailyEntriesCount);
            sb.append(",\"activeMonth\":");
            appendJsonString(sb, pet.activeMonth);
            sb.append(",\"costumeOverride\":");
            appendJsonString(sb, pet.costumeOverride);
            sb.append(",\"species\":");
            appendJsonString(sb, pet.species);
            sb.append(",\"enabled\":").append(pet.enabled);
            sb.append('}');
        }
        sb.append("\n}\n");
        return sb.toString();
    }

    /**
     * 导出标准 UTF-8 BOM CSV 表格，方便在 Excel / WPS 中直接打开对账。
     */
    public static String toCsv(List<LedgerEntry> entries) {
        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF').append("日期,分类,消费性质,金额(元),备注\r\n");
        if (entries != null) {
            for (LedgerEntry e : entries) {
                sb.append(e.date.toString()).append(',');
                sb.append(LedgerEntry.CATEGORIES[e.category]).append(',');
                sb.append(e.necessityLabel()).append(',');
                sb.append(LedgerEntry.amount(e.cents)).append(',');
                sb.append(escapeCsvField(e.note)).append("\r\n");
            }
        }
        return sb.toString();
    }

    private static String escapeCsvField(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        String safe = raw;
        String trimmed = raw.trim();
        if (!trimmed.isEmpty()) {
            char first = trimmed.charAt(0);
            if (first == '=' || first == '+' || first == '-' || first == '@') {
                safe = "'" + safe;
            }
        }
        boolean needsQuotes = safe.indexOf(',') >= 0
                || safe.indexOf('"') >= 0
                || safe.indexOf('\n') >= 0
                || safe.indexOf('\r') >= 0;
        if (!needsQuotes) {
            return safe;
        }
        return '"' + safe.replace("\"", "\"\"") + '"';
    }

    private static void appendJsonString(StringBuilder sb, String s) {
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"':
                    sb.append("\\\"");
                    break;
                case '\\':
                    sb.append("\\\\");
                    break;
                case '\b':
                    sb.append("\\b");
                    break;
                case '\f':
                    sb.append("\\f");
                    break;
                case '\n':
                    sb.append("\\n");
                    break;
                case '\r':
                    sb.append("\\r");
                    break;
                case '\t':
                    sb.append("\\t");
                    break;
                default:
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                    break;
            }
        }
        sb.append('"');
    }

    public static List<LedgerEntry> fromJson(String json) {
        return fromJsonFull(json).entries;
    }

    public static BackupData fromJsonFull(String json) {
        if (json == null || json.trim().isEmpty()) {
            throw new IllegalArgumentException("备份文件格式不正确");
        }
        JsonParser parser = new JsonParser(json);
        Object rootObj = parser.parseRoot();
        if (!(rootObj instanceof Map)) {
            throw new IllegalArgumentException("备份文件格式不正确");
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> root = (Map<String, Object>) rootObj;
        Object rawEntries = root.get("entries");
        if (!(rawEntries instanceof List)) {
            throw new IllegalArgumentException("备份文件格式不正确");
        }
        @SuppressWarnings("unchecked")
        List<Object> items = (List<Object>) rawEntries;
        List<LedgerEntry> result = new ArrayList<>(items.size());
        for (Object item : items) {
            if (!(item instanceof Map)) {
                throw new IllegalArgumentException("备份文件格式不正确");
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> map = (Map<String, Object>) item;
            long cents = requireLong(map, "cents");
            int category = (int) requireLong(map, "category");
            LocalDate date = LocalDate.parse(requireString(map, "date"));
            String note = map.containsKey("note") && map.get("note") != null
                    ? requireString(map, "note")
                    : "";
            int necessity;
            if (map.containsKey("necessity") && map.get("necessity") != null) {
                necessity = (int) requireLong(map, "necessity");
            } else {
                necessity = (category == LedgerEntry.CATEGORY_FOOD)
                        ? LedgerEntry.NECESSITY_NECESSARY
                        : LedgerEntry.NECESSITY_UNNECESSARY;
            }
            result.add(new LedgerEntry(0L, cents, category, necessity, date, note));
        }

        Map<String, Long> budgets = new LinkedHashMap<>();
        Object rawBudgets = root.get("budgets");
        if (rawBudgets != null) {
            if (!(rawBudgets instanceof Map)) {
                throw new IllegalArgumentException("备份文件格式不正确");
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> budgetMap = (Map<String, Object>) rawBudgets;
            for (Map.Entry<String, Object> entry : budgetMap.entrySet()) {
                String key = entry.getKey();
                if (!isValidBudgetKey(key) || !(entry.getValue() instanceof Long)) {
                    throw new IllegalArgumentException("备份文件格式不正确");
                }
                long limit = (Long) entry.getValue();
                if (limit < 0L || limit > LedgerEntry.MAX_CENTS) {
                    throw new IllegalArgumentException("备份文件格式不正确");
                }
                budgets.put(key, limit);
            }
        }
        Map<String, BudgetLogic.SplitLimit> budgetSplits = new LinkedHashMap<>();
        Object rawSplits = root.get("budgetSplits");
        if (rawSplits != null) {
            if (!(rawSplits instanceof Map)) {
                throw new IllegalArgumentException("备份文件格式不正确");
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> splitMap = (Map<String, Object>) rawSplits;
            for (Map.Entry<String, Object> entry : splitMap.entrySet()) {
                String key = entry.getKey();
                if (!isValidBudgetKey(key) || !(entry.getValue() instanceof Map)) {
                    throw new IllegalArgumentException("备份文件格式不正确");
                }
                @SuppressWarnings("unchecked")
                Map<String, Object> sm = (Map<String, Object>) entry.getValue();
                long nec = optLong(sm, "nec", 0L);
                long unnec = optLong(sm, "unnec", 0L);
                if (nec < 0L || unnec < 0L
                        || nec > LedgerEntry.MAX_CENTS || unnec > LedgerEntry.MAX_CENTS
                        || nec + unnec > LedgerEntry.MAX_CENTS) {
                    throw new IllegalArgumentException("备份文件格式不正确");
                }
                budgetSplits.put(key, BudgetLogic.SplitLimit.ofSplit(nec, unnec));
            }
        }
        PetLogic.PetState pet = null;
        Object rawPet = root.get("pet");
        if (rawPet != null) {
            if (!(rawPet instanceof Map)) {
                throw new IllegalArgumentException("备份文件格式不正确");
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> pm = (Map<String, Object>) rawPet;
            pet = new PetLogic.PetState(
                    optString(pm, "name", PetLogic.DEFAULT_NAME),
                    (int) optLong(pm, "fish", 0L),
                    (int) optLong(pm, "totalFish", 0L),
                    (int) optLong(pm, "exp", 0L),
                    (int) optLong(pm, "fedCount", 0L),
                    (int) optLong(pm, "petCount", 0L),
                    optString(pm, "lastCheckinDate", ""),
                    optString(pm, "dailyEntriesDate", ""),
                    (int) optLong(pm, "dailyEntriesCount", 0L),
                    optString(pm, "activeMonth", ""),
                    optString(pm, "costumeOverride", ""),
                    optString(pm, "species", PetLogic.Species.CAT.id),
                    optBoolean(pm, "enabled", true));
        }
        return new BackupData(
                result,
                Collections.unmodifiableMap(budgets),
                Collections.unmodifiableMap(budgetSplits),
                pet);
    }

    private static boolean optBoolean(Map<String, Object> map, String key, boolean fallback) {
        Object v = map.get(key);
        if (v == null) {
            return fallback;
        }
        if (v instanceof Boolean) {
            return (Boolean) v;
        }
        if (v instanceof Long) {
            return ((Long) v) != 0L;
        }
        throw new IllegalArgumentException("备份文件格式不正确");
    }

    private static long optLong(Map<String, Object> map, String key, long fallback) {
        Object v = map.get(key);
        if (v == null) {
            return fallback;
        }
        if (!(v instanceof Long)) {
            throw new IllegalArgumentException("备份文件格式不正确");
        }
        return (Long) v;
    }

    private static String optString(Map<String, Object> map, String key, String fallback) {
        Object v = map.get(key);
        if (v == null) {
            return fallback;
        }
        if (!(v instanceof String)) {
            throw new IllegalArgumentException("备份文件格式不正确");
        }
        return (String) v;
    }

    private static boolean isValidBudgetKey(String key) {
        if (BudgetLogic.DEFAULT_KEY.equals(key)) {
            return true;
        }
        try {
            YearMonth.parse(key);
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }

    private static long requireLong(Map<String, Object> map, String key) {
        Object v = map.get(key);
        if (!(v instanceof Long)) {
            throw new IllegalArgumentException("备份文件格式不正确");
        }
        return (Long) v;
    }

    private static String requireString(Map<String, Object> map, String key) {
        Object v = map.get(key);
        if (!(v instanceof String)) {
            throw new IllegalArgumentException("备份文件格式不正确");
        }
        return (String) v;
    }

    private static final class JsonParser {
        private final String s;
        private int pos;

        JsonParser(String s) {
            this.s = (s.length() > 0 && s.charAt(0) == '\uFEFF') ? s.substring(1) : s;
        }

        Object parseRoot() {
            skipWs();
            Object v = parseValue();
            skipWs();
            if (pos != s.length()) {
                throw new IllegalArgumentException("备份文件格式不正确");
            }
            return v;
        }

        private void skipWs() {
            while (pos < s.length()) {
                char c = s.charAt(pos);
                if (c == ' ' || c == '\t' || c == '\r' || c == '\n') {
                    pos++;
                } else {
                    break;
                }
            }
        }

        private Object parseValue() {
            skipWs();
            if (pos >= s.length()) {
                throw new IllegalArgumentException("备份文件格式不正确");
            }
            char c = s.charAt(pos);
            if (c == '{') {
                return parseObject();
            }
            if (c == '[') {
                return parseArray();
            }
            if (c == '"') {
                return parseString();
            }
            if (c == 't' && s.startsWith("true", pos)) {
                pos += 4;
                return Boolean.TRUE;
            }
            if (c == 'f' && s.startsWith("false", pos)) {
                pos += 5;
                return Boolean.FALSE;
            }
            if (c == 'n' && s.startsWith("null", pos)) {
                pos += 4;
                return null;
            }
            if (c == '-' || (c >= '0' && c <= '9')) {
                return parseInteger();
            }
            throw new IllegalArgumentException("备份文件格式不正确");
        }

        private Map<String, Object> parseObject() {
            expect('{');
            Map<String, Object> map = new HashMap<>();
            skipWs();
            if (peek('}')) {
                pos++;
                return map;
            }
            while (true) {
                skipWs();
                String key = parseString();
                skipWs();
                expect(':');
                Object val = parseValue();
                map.put(key, val);
                skipWs();
                if (peek('}')) {
                    pos++;
                    return map;
                }
                expect(',');
            }
        }

        private List<Object> parseArray() {
            expect('[');
            List<Object> list = new ArrayList<>();
            skipWs();
            if (peek(']')) {
                pos++;
                return list;
            }
            while (true) {
                list.add(parseValue());
                skipWs();
                if (peek(']')) {
                    pos++;
                    return list;
                }
                expect(',');
            }
        }

        private String parseString() {
            expect('"');
            StringBuilder sb = new StringBuilder();
            while (pos < s.length()) {
                char c = s.charAt(pos++);
                if (c == '"') {
                    return sb.toString();
                }
                if (c == '\\') {
                    if (pos >= s.length()) {
                        throw new IllegalArgumentException("备份文件格式不正确");
                    }
                    char esc = s.charAt(pos++);
                    switch (esc) {
                        case '"':
                            sb.append('"');
                            break;
                        case '\\':
                            sb.append('\\');
                            break;
                        case '/':
                            sb.append('/');
                            break;
                        case 'b':
                            sb.append('\b');
                            break;
                        case 'f':
                            sb.append('\f');
                            break;
                        case 'n':
                            sb.append('\n');
                            break;
                        case 'r':
                            sb.append('\r');
                            break;
                        case 't':
                            sb.append('\t');
                            break;
                        case 'u':
                            if (pos + 4 > s.length()) {
                                throw new IllegalArgumentException("备份文件格式不正确");
                            }
                            String hex = s.substring(pos, pos + 4);
                            pos += 4;
                            try {
                                sb.append((char) Integer.parseInt(hex, 16));
                            } catch (NumberFormatException e) {
                                throw new IllegalArgumentException("备份文件格式不正确");
                            }
                            break;
                        default:
                            throw new IllegalArgumentException("备份文件格式不正确");
                    }
                } else {
                    sb.append(c);
                }
            }
            throw new IllegalArgumentException("备份文件格式不正确");
        }

        private Long parseInteger() {
            int start = pos;
            if (s.charAt(pos) == '-') {
                pos++;
            }
            int digitsStart = pos;
            while (pos < s.length()) {
                char c = s.charAt(pos);
                if (c >= '0' && c <= '9') {
                    pos++;
                } else {
                    break;
                }
            }
            if (pos == digitsStart) {
                throw new IllegalArgumentException("备份文件格式不正确");
            }
            if (pos < s.length() && (s.charAt(pos) == '.' || s.charAt(pos) == 'e' || s.charAt(pos) == 'E')) {
                throw new IllegalArgumentException("备份文件格式不正确");
            }
            try {
                return Long.parseLong(s.substring(start, pos));
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("备份文件格式不正确");
            }
        }

        private boolean peek(char expected) {
            return pos < s.length() && s.charAt(pos) == expected;
        }

        private void expect(char expected) {
            if (pos >= s.length() || s.charAt(pos) != expected) {
                throw new IllegalArgumentException("备份文件格式不正确");
            }
            pos++;
        }
    }
}

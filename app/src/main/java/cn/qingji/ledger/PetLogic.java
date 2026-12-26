package cn.qingji.ledger;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/**
 * 像素小猫电子宠物纯逻辑层：十级成长阶段、月初重置、每日必要额度达标赚鱼干与互动反馈。
 */
public final class PetLogic {

    public static final int EXP_PER_FEED = 20;
    public static final String DEFAULT_NAME = "小橘";

    private PetLogic() {
    }

    /**
     * 5 种可选像素电子宠物物种（共享 10 级成长体系、小鱼干与 49 套节气/节日限定装扮）。
     */
    public enum Species {
        CAT("CAT", "橘猫", "小橘", "经典暖橘小奶猫", "小橘猫", "猫"),
        SHIBA("SHIBA", "柴犬", "柴柴", "元气笑脸小柴犬", "小柴犬", "柴"),
        RABBIT("RABBIT", "垂耳兔", "团团", "软萌垂耳小白兔", "垂耳兔", "兔"),
        HAMSTER("HAMSTER", "小仓鼠", "豆豆", "圆滚滚鼓腮小仓鼠", "小仓鼠", "鼠"),
        RED_PANDA("RED_PANDA", "小熊猫", "团宝", "赤棕条纹尾小熊猫", "小熊猫", "熊");

        public final String id;
        public final String displayName;
        public final String defaultPetName;
        public final String tagline;
        public final String fullNoun;
        public final String shortChar;

        Species(
                String id,
                String displayName,
                String defaultPetName,
                String tagline,
                String fullNoun,
                String shortChar) {
            this.id = id;
            this.displayName = displayName;
            this.defaultPetName = defaultPetName;
            this.tagline = tagline;
            this.fullNoun = fullNoun;
            this.shortChar = shortChar;
        }

        public static Species fromId(String id) {
            if (id != null) {
                String trimmed = id.trim();
                for (Species s : values()) {
                    if (s.id.equals(trimmed)) {
                        return s;
                    }
                }
            }
            return CAT;
        }
    }

    /**
     * 小猫实时情绪（随记账活跃度、月度限额与交互更新）。
     */
    public enum Mood {
        ECSTATIC("超开心"),
        HAPPY("开心"),
        SLEEPY("打盹中"),
        NERVOUS("紧张省钱"),
        DIZZY("超支晕晕");

        public final String label;

        Mood(String label) {
            this.label = label;
        }
    }

    /**
     * 10 个可解锁的像素小猫成长形态（面向单月严格挑战节奏 calibrated：满级需 27 天达标 = 540 EXP）。
     */
    public enum Stage {
        KITTEN(1, 0, "奶团小奶猫", "刚住进账本的小橘猫，对每一笔花销都很好奇"),
        BELL(2, 20, "铃铛小橘猫", "挂上金色小铃铛，每天叮当提醒你守住必要额度"),
        SCARF(3, 60, "围巾小橘猫", "围上暖赤陶小围巾，稳稳控住每日日常开支"),
        BERET(4, 100, "贝雷文艺猫", "戴上焦糖贝雷帽，认真分辨必要与非必要消费"),
        SCHOLAR(5, 160, "眼镜学霸猫", "架上金丝小眼镜，一眼算清每日必要剩余额度"),
        STEWARD(6, 220, "算盘管家猫", "提上松绿小钱袋，精打细算守住每一分预算"),
        RANGER(7, 300, "披风侠客猫", "披上省钱侠客披风，轻松挡住冲动消费诱惑"),
        GENTLEMAN(8, 380, "绅士礼帽猫", "戴上复古高礼帽，从容掌控每月必要与非必要节奏"),
        KING(9, 460, "招财皇冠猫王", "戴上黄金小皇冠，月度自律守财的专属猫王"),
        CELESTIAL(10, 540, "星辰招财猫神", "满级星辰招财猫神！连续守住每日必要额度的最高荣耀");

        public final int level;
        public final int minExp;
        public final String title;
        public final String desc;

        Stage(int level, int minExp, String title, String desc) {
            this.level = level;
            this.minExp = minExp;
            this.title = title;
            this.desc = desc;
        }

        public String titleFor(Species species) {
            if (species == null || species == Species.CAT) {
                return title;
            }
            switch (this) {
                case KITTEN:
                    return "奶团" + species.fullNoun;
                case BELL:
                    return "铃铛" + species.fullNoun;
                case SCARF:
                    return "围巾" + species.fullNoun;
                case BERET:
                    return "贝雷文艺" + species.shortChar;
                case SCHOLAR:
                    return "眼镜学霸" + species.shortChar;
                case STEWARD:
                    return "算盘管家" + species.shortChar;
                case RANGER:
                    return "披风侠客" + species.shortChar;
                case GENTLEMAN:
                    return "绅士礼帽" + species.shortChar;
                case KING:
                    return "招财皇冠" + species.shortChar + "王";
                case CELESTIAL:
                default:
                    return "星辰招财" + species.shortChar + "神";
            }
        }
    }

    /**
     * 持久化宠物状态。
     */
    public static final class PetState {
        public final String name;
        public final int fish;
        public final int totalFish;
        public final int exp;
        public final int fedCount;
        public final int petCount;
        public final String lastCheckinDate;
        public final String dailyEntriesDate;
        public final int dailyEntriesCount;
        public final String activeMonth;
        public final String costumeOverride;
        public final String species;
        public final boolean enabled;

        public PetState(
                String name,
                int fish,
                int totalFish,
                int exp,
                int fedCount,
                int petCount,
                String lastCheckinDate,
                String dailyEntriesDate,
                int dailyEntriesCount) {
            this(name, fish, totalFish, exp, fedCount, petCount, lastCheckinDate,
                    dailyEntriesDate, dailyEntriesCount, "", "", Species.CAT.id, true);
        }

        public PetState(
                String name,
                int fish,
                int totalFish,
                int exp,
                int fedCount,
                int petCount,
                String lastCheckinDate,
                String dailyEntriesDate,
                int dailyEntriesCount,
                String activeMonth) {
            this(name, fish, totalFish, exp, fedCount, petCount, lastCheckinDate,
                    dailyEntriesDate, dailyEntriesCount, activeMonth, "", Species.CAT.id, true);
        }

        public PetState(
                String name,
                int fish,
                int totalFish,
                int exp,
                int fedCount,
                int petCount,
                String lastCheckinDate,
                String dailyEntriesDate,
                int dailyEntriesCount,
                String activeMonth,
                String costumeOverride) {
            this(name, fish, totalFish, exp, fedCount, petCount, lastCheckinDate,
                    dailyEntriesDate, dailyEntriesCount, activeMonth, costumeOverride, Species.CAT.id, true);
        }

        public PetState(
                String name,
                int fish,
                int totalFish,
                int exp,
                int fedCount,
                int petCount,
                String lastCheckinDate,
                String dailyEntriesDate,
                int dailyEntriesCount,
                String activeMonth,
                String costumeOverride,
                String species,
                boolean enabled) {
            Species sp = Species.fromId(species);
            String trimmed = (name == null) ? "" : name.trim();
            this.species = sp.id;
            this.name = trimmed.isEmpty() ? sp.defaultPetName : trimmed;
            this.fish = Math.max(0, fish);
            this.totalFish = Math.max(0, totalFish);
            this.exp = Math.max(0, exp);
            this.fedCount = Math.max(0, fedCount);
            this.petCount = Math.max(0, petCount);
            this.lastCheckinDate = lastCheckinDate == null ? "" : lastCheckinDate;
            this.dailyEntriesDate = dailyEntriesDate == null ? "" : dailyEntriesDate;
            this.dailyEntriesCount = Math.max(0, dailyEntriesCount);
            this.activeMonth = activeMonth == null ? "" : activeMonth.trim();
            FestivalLogic.Costume valid = FestivalLogic.byId(costumeOverride);
            this.costumeOverride = valid != null ? valid.id : "";
            this.enabled = enabled;
        }
    }

    /**
     * 月初重置检查结果。
     */
    public static final class ResetResult {
        public final boolean didReset;
        public final int previousLevel;
        public final PetState state;

        public ResetResult(boolean didReset, int previousLevel, PetState state) {
            this.didReset = didReset;
            this.previousLevel = previousLevel;
            this.state = state;
        }
    }

    /**
     * 每日结算或喂食后的状态变更结果。
     */
    public static final class RewardResult {
        public final int fishEarned;
        public final int expEarned;
        public final boolean leveledUp;
        public final Stage newStage;
        public final PetState updatedState;

        public RewardResult(
                int fishEarned,
                int expEarned,
                boolean leveledUp,
                Stage newStage,
                PetState updatedState) {
            this.fishEarned = fishEarned;
            this.expEarned = expEarned;
            this.leveledUp = leveledUp;
            this.newStage = newStage;
            this.updatedState = updatedState;
        }
    }

    public static Stage maxStage() {
        return Stage.CELESTIAL;
    }

    public static boolean isMaxStage(Stage s) {
        return s == Stage.CELESTIAL;
    }

    public static Stage stageForExp(int exp) {
        Stage current = Stage.KITTEN;
        for (Stage s : Stage.values()) {
            if (exp >= s.minExp) {
                current = s;
            }
        }
        return current;
    }

    public static int nextStageMinExp(int exp) {
        for (Stage s : Stage.values()) {
            if (exp < s.minExp) {
                return s.minExp;
            }
        }
        return Stage.CELESTIAL.minExp;
    }

    public static float stageProgressRatio(int exp) {
        Stage current = stageForExp(exp);
        if (current == Stage.CELESTIAL) {
            return 1f;
        }
        int nextMin = nextStageMinExp(exp);
        int span = nextMin - current.minExp;
        if (span <= 0) {
            return 1f;
        }
        return Math.max(0f, Math.min(1f, (float) (exp - current.minExp) / span));
    }

    /**
     * 初始化新用户宠物状态：提高获取难度，初始为 0 条小鱼干、0 经验（Lv.1），需先设必要额度并每日达标赚取。
     */
    public static PetState seedInitialState(List<LedgerEntry> existingEntries) {
        return seedInitialState(existingEntries, YearMonth.now());
    }

    public static PetState seedInitialState(List<LedgerEntry> existingEntries, YearMonth currentMonth) {
        String monthStr = currentMonth != null ? currentMonth.toString() : "";
        return new PetState(DEFAULT_NAME, 0, 0, 0, 0, 0, "", "", 0, monthStr);
    }

    /**
     * 每个月月初重置小猫当月等级（exp=0 -> Lv.1）并清空未投喂的囤积小鱼干（fish=0），
     * 同时保留小猫昵称与历史累计总鱼干、喂食和摸摸头次数。
     */
    public static ResetResult resetIfNewMonth(PetState cur, YearMonth currentMonth) {
        if (cur == null) {
            PetState seeded = seedInitialState(null, currentMonth);
            return new ResetResult(false, 1, seeded);
        }
        if (currentMonth == null) {
            return new ResetResult(false, stageForExp(cur.exp).level, cur);
        }
        String curMonthStr = currentMonth.toString();
        String prevMonth = cur.activeMonth;
        if (prevMonth.isEmpty() && cur.lastCheckinDate.length() >= 7) {
            prevMonth = cur.lastCheckinDate.substring(0, 7);
        }
        if (prevMonth.isEmpty() && cur.dailyEntriesDate.length() >= 7) {
            prevMonth = cur.dailyEntriesDate.substring(0, 7);
        }

        if (prevMonth.isEmpty()) {
            PetState bound = new PetState(
                    cur.name, cur.fish, cur.totalFish, cur.exp, cur.fedCount, cur.petCount,
                    cur.lastCheckinDate, cur.dailyEntriesDate, cur.dailyEntriesCount,
                    curMonthStr, cur.costumeOverride, cur.species, cur.enabled);
            return new ResetResult(false, stageForExp(cur.exp).level, bound);
        }

        boolean shouldReset = false;
        if (!prevMonth.equals(curMonthStr)) {
            try {
                YearMonth prevYm = YearMonth.parse(prevMonth);
                shouldReset = prevYm.isBefore(currentMonth);
            } catch (Exception ignored) {
                shouldReset = true;
            }
        }

        if (!shouldReset) {
            PetState synced = prevMonth.equals(cur.activeMonth) ? cur : new PetState(
                    cur.name, cur.fish, cur.totalFish, cur.exp, cur.fedCount, cur.petCount,
                    cur.lastCheckinDate, cur.dailyEntriesDate, cur.dailyEntriesCount,
                    curMonthStr, cur.costumeOverride, cur.species, cur.enabled);
            return new ResetResult(false, stageForExp(cur.exp).level, synced);
        }

        int prevLevel = stageForExp(cur.exp).level;
        PetState reset = new PetState(
                cur.name,
                0,
                cur.totalFish,
                0,
                cur.fedCount,
                cur.petCount,
                "",
                "",
                0,
                curMonthStr,
                cur.costumeOverride,
                cur.species,
                cur.enabled);
        return new ResetResult(true, prevLevel, reset);
    }

    /**
     * 按每日必要额度规则重算今日小鱼干资格（每天至多 +1 条，且当必要支出达标被破坏时自动收回今日已发奖励）：
     * <ul>
     *   <li>必须先设置本月必要额度（dailyNecLimitCents > 0）</li>
     *   <li>今日至少记过 1 笔账（todayCount > 0）</li>
     *   <li>今日必要累计花销严格低于每日必要额度（todayNecSpentCents &lt; dailyNecLimitCents）</li>
     * </ul>
     */
    public static RewardResult reconcileDailyNecessaryReward(
            PetState cur,
            long dailyNecLimitCents,
            long todayNecSpentCents,
            int todayCount,
            LocalDate today) {
        YearMonth month = YearMonth.from(today);
        PetState base = resetIfNewMonth(cur, month).state;
        String todayStr = today.toString();
        boolean alreadyRewardedToday = todayStr.equals(base.dailyEntriesDate) && base.dailyEntriesCount > 0;
        boolean qualified = dailyNecLimitCents > 0L && todayCount > 0 && todayNecSpentCents < dailyNecLimitCents;

        Stage beforeStage = stageForExp(base.exp);
        if (qualified && !alreadyRewardedToday) {
            PetState next = new PetState(
                    base.name,
                    base.fish + 1,
                    base.totalFish + 1,
                    base.exp,
                    base.fedCount,
                    base.petCount,
                    todayStr,
                    todayStr,
                    1,
                    month.toString(),
                    base.costumeOverride,
                    base.species,
                    base.enabled);
            return new RewardResult(1, 0, false, beforeStage, next);
        }

        if (!qualified && alreadyRewardedToday) {
            int nextFish = base.fish;
            int nextExp = base.exp;
            int nextFed = base.fedCount;
            if (nextFish > 0) {
                nextFish -= 1;
            } else if (nextExp >= EXP_PER_FEED) {
                nextExp -= EXP_PER_FEED;
                nextFed = Math.max(0, nextFed - 1);
            } else {
                nextExp = 0;
            }
            int nextTotal = Math.max(0, base.totalFish - 1);
            Stage afterStage = stageForExp(nextExp);
            PetState next = new PetState(
                    base.name,
                    nextFish,
                    nextTotal,
                    nextExp,
                    nextFed,
                    base.petCount,
                    base.lastCheckinDate,
                    "",
                    0,
                    month.toString(),
                    base.costumeOverride,
                    base.species,
                    base.enabled);
            return new RewardResult(-1, nextExp - base.exp, false, afterStage, next);
        }

        return new RewardResult(0, 0, false, beforeStage, base);
    }

    /**
     * 投喂 1 条小鱼干，增加 20 点经验。
     */
    public static RewardResult feed(PetState cur) {
        if (cur.fish < 1) {
            throw new IllegalArgumentException("小鱼干不够啦！保持今日必要支出低于每日额度且记账满 1 笔即可获得 +1 鱼干喵~");
        }
        Stage beforeStage = stageForExp(cur.exp);
        int nextExp = cur.exp + EXP_PER_FEED;
        Stage afterStage = stageForExp(nextExp);

        PetState next = new PetState(
                cur.name,
                cur.fish - 1,
                cur.totalFish,
                nextExp,
                cur.fedCount + 1,
                cur.petCount,
                cur.lastCheckinDate,
                cur.dailyEntriesDate,
                cur.dailyEntriesCount,
                cur.activeMonth,
                cur.costumeOverride,
                cur.species,
                cur.enabled);

        return new RewardResult(
                0,
                EXP_PER_FEED,
                afterStage.level > beforeStage.level,
                afterStage,
                next);
    }

    /**
     * 摸摸头免费互动。
     */
    public static PetState pet(PetState cur) {
        return new PetState(
                cur.name,
                cur.fish,
                cur.totalFish,
                cur.exp,
                cur.fedCount,
                cur.petCount + 1,
                cur.lastCheckinDate,
                cur.dailyEntriesDate,
                cur.dailyEntriesCount,
                cur.activeMonth,
                cur.costumeOverride,
                cur.species,
                cur.enabled);
    }

    /**
     * 切换宠物衣橱装扮偏好（传入空串或无效 ID 时恢复自动跟随当日节气/节日）。
     */
    public static PetState withCostumeOverride(PetState cur, String costumeId) {
        FestivalLogic.Costume valid = FestivalLogic.byId(costumeId);
        String nextOverride = valid != null ? valid.id : "";
        return new PetState(
                cur.name,
                cur.fish,
                cur.totalFish,
                cur.exp,
                cur.fedCount,
                cur.petCount,
                cur.lastCheckinDate,
                cur.dailyEntriesDate,
                cur.dailyEntriesCount,
                cur.activeMonth,
                nextOverride,
                cur.species,
                cur.enabled);
    }

    /**
     * 切换电子宠物物种（若当前昵称仍是旧物种默认昵称，则平滑切换为新物种默认昵称）。
     */
    public static PetState withSpecies(PetState cur, Species nextSpecies) {
        Species target = nextSpecies != null ? nextSpecies : Species.CAT;
        Species prev = Species.fromId(cur.species);
        String nextName = cur.name.equals(prev.defaultPetName) ? target.defaultPetName : cur.name;
        return new PetState(
                nextName,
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
                target.id,
                cur.enabled);
    }

    /**
     * 切换首页电子宠物显示开关（隐藏时仍保留全部成长进度、小鱼干与限定装扮）。
     */
    public static PetState withEnabled(PetState cur, boolean enabled) {
        return new PetState(
                cur.name,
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
                enabled);
    }

    /**
     * 结合月度限额与今日记账情况评估小猫情绪。
     */
    public static Mood evaluateMood(
            BudgetLogic.BudgetStatus budget, int todayCount, boolean recentInteract) {
        if (recentInteract) {
            return Mood.ECSTATIC;
        }
        if (budget != null && budget.enabled) {
            if (budget.overspent) {
                return Mood.DIZZY;
            }
            if (budget.usedPercent >= 85) {
                return Mood.NERVOUS;
            }
            if (budget.usedPercent <= 60 && todayCount > 0) {
                return Mood.ECSTATIC;
            }
            return todayCount > 0 ? Mood.HAPPY : Mood.SLEEPY;
        }
        return todayCount > 0 ? Mood.HAPPY : Mood.SLEEPY;
    }

    /**
     * 根据情绪、预算和随机种子生成趣味台词。
     */
    public static String pickDialogue(
            PetState state,
            Mood mood,
            BudgetLogic.BudgetStatus budget,
            int todayCount,
            String moneyRemaining,
            String moneyOver,
            int seed) {
        int idx = Math.abs(seed);
        switch (mood) {
            case DIZZY: {
                String[] lines = {
                        "喵呜…本月已超支 ¥" + moneyOver + " 了，快捂紧钱包呀！",
                        "必要额度告警中！稳住每日必要支出才能保住今日小鱼干~",
                        "超支警报嘀嘀嘀！削减几笔非必要好物就能慢慢回血喵"
                };
                return lines[idx % lines.length];
            }
            case NERVOUS: {
                String[] lines = {
                        "本月总额只剩 ¥" + moneyRemaining + " 啦，一起省着花！",
                        "预算进度条快见底了喵，非必要消费先忍一忍~",
                        "加油守住今日每日必要额度，每天至多能赢 1 条小鱼干！"
                };
                return lines[idx % lines.length];
            }
            case SLEEPY: {
                String[] lines = {
                        "打个盹…记得先设好必要额度，记账且低于每日必要额度就送 +1 小鱼干~",
                        "喵~ 今天还没记账，记下一笔并守住每日必要额度叫醒我吧",
                        state.fish > 0
                                ? "Zzz…背包里有 " + state.fish + " 条小鱼干，趁月底重置前喂我升级吧"
                                : "Zzz…每日必要支出低于日额度就能拿 +1 鱼干，月初会重置等级哦"
                };
                return lines[idx % lines.length];
            }
            case ECSTATIC: {
                String[] lines = {
                        "呼噜噜~ 今日必要额度守得超稳！继续冲刺满级 Lv.10 猫神~",
                        budget != null && budget.enabled
                                ? "预算还剩 ¥" + moneyRemaining + "，稳稳拿捏本月 10 级挑战！"
                                : "今天已经记录 " + todayCount + " 笔账，小猫给你比心喵！",
                        "蹭蹭~ 1 条小鱼干 = +20 EXP，每月重置前都能一起向上攀登哦"
                };
                return lines[idx % lines.length];
            }
            case HAPPY:
            default: {
                String[] lines = {
                        budget != null && budget.enabled
                                ? "本月还有 ¥" + moneyRemaining + " 可用，每天守住每日必要额度吧~"
                                : "今天已经记账啦，去设一个必要与非必要额度就能解锁每日小鱼干哦",
                        "喵~ 点我摸摸头，或者把今日达标赚来的小鱼干喂给我吧",
                        "每月月初会重置到 Lv.1，这个月你打算把小猫养到几级呢？"
                };
                return lines[idx % lines.length];
            }
        }
    }
}

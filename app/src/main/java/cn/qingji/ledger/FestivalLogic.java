package cn.qingji.ledger;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 二十四节气与传统/公历节日历法计算及像素小猫 49 套限定装扮目录（纯 Java 11 实现）。
 */
public final class FestivalLogic {

    private FestivalLogic() {
    }

    public enum Category {
        SOLAR_TERM("节气"),
        FESTIVAL("节日");

        public final String label;

        Category(String label) {
            this.label = label;
        }
    }

    public enum HeadStyle {
        NONE,
        SPROUT,
        UMBRELLA,
        BOLT_BLOSSOM,
        FLOWER_CROWN,
        PETAL,
        PEONY,
        STRAW_HAT,
        LOTUS_LEAF,
        SUNGLASSES,
        MAPLE,
        CLOUD,
        OSMANTHUS,
        CRAB_HAT,
        CHRYSANTHEMUM,
        PERSIMMON,
        WARM_CAP,
        BEANIE,
        EARMUFF,
        LION_HAT,
        LANTERN_HEAD,
        DRAGON_HORNS,
        ZONGZI_HAT,
        RABBIT_EARS,
        PARTY_HAT,
        HEART_BAND,
        FLOWER_HAIRPIN,
        JESTER_HAT,
        PROPELLER,
        GRAD_CAP,
        STAR_CAP,
        WITCH_HAT,
        SANTA_HAT,
        FORTUNE_HAT
    }

    public enum NeckStyle {
        NONE,
        SCARF,
        BELL,
        BOWTIE,
        TIE_MUSTACHE,
        SAILOR,
        EGG_BIB,
        ROSETTE,
        COLLAR
    }

    public enum PropStyle {
        NONE,
        SPRING_ROLL,
        KITE_EGG,
        QINGTUAN,
        TEA_CUP,
        CHERRY_WHEAT,
        PLUM_CUP,
        WATERMELON_FAN,
        ICE_DRINK,
        PEACH,
        LOTUS_LAMP,
        DUMPLING,
        TANGYUAN,
        RICE_CAKE,
        FIRECRACKER,
        INGOT,
        ZONGZI,
        MOONCAKE,
        CAKE,
        LABA_BOWL,
        CANDY_GUA,
        GIFT_BOX,
        FLOWER_POT,
        LOLLIPOP,
        BOOK,
        FLAG,
        PUMPKIN
    }

    public enum ParticleStyle {
        NONE,
        RAIN,
        SPARK,
        PETAL,
        SNOW_LIGHT,
        SNOW_HEAVY,
        HEART,
        STEAM,
        MOON_STAR,
        DEW,
        CONFETTI,
        SPOOKY,
        GOLD_STAR
    }

    /**
     * 完整 49 套限定装扮枚举（前 24 项为二十四节气，后 25 项为节日限定）。
     */
    public enum Costume {
        // ==================== 24 节气 ====================
        LICHUN("LICHUN", Category.SOLAR_TERM, "立春", "咬春迎春花环", "约每年 2 月 4 日",
                "立春到啦！戴上迎春花环咬口脆春卷，记下新春第一笔账~",
                HeadStyle.FLOWER_CROWN, NeckStyle.SCARF, PropStyle.SPRING_ROLL, ParticleStyle.PETAL,
                0xFF72B043, 0xFFF4B942, 0xFFF29C9C),
        YUSHUI("YUSHUI", Category.SOLAR_TERM, "雨水", "青瓷雨伞装", "约每年 2 月 19 日",
                "春雨润无声，小猫撑起青瓷小伞为你遮风挡雨，花销也细水长流喵~",
                HeadStyle.UMBRELLA, NeckStyle.SCARF, PropStyle.NONE, ParticleStyle.RAIN,
                0xFF4F8E9B, 0xFF8CC5CE, 0xFFFFF3E2),
        JINGZHE("JINGZHE", Category.SOLAR_TERM, "惊蛰", "春雷梨花帽", "约每年 3 月 5 日",
                "一声春雷醒万物！梨花落肩头，提醒你今天也要记一笔哦~",
                HeadStyle.BOLT_BLOSSOM, NeckStyle.COLLAR, PropStyle.NONE, ParticleStyle.SPARK,
                0xFFF4B942, 0xFFFFF3E2, 0xFFE58E52),
        CHUNFEN("CHUNFEN", Category.SOLAR_TERM, "春分", "纸鸢立蛋装", "约每年 3 月 20 日",
                "春分昼夜平分！收支也要像春分立蛋一样稳稳平衡喵~",
                HeadStyle.PETAL, NeckStyle.SAILOR, PropStyle.KITE_EGG, ParticleStyle.PETAL,
                0xFF5FA67A, 0xFFE97451, 0xFFF4B942),
        QINGMING("QINGMING", Category.SOLAR_TERM, "清明", "柳枝青团装", "约每年 4 月 5 日",
                "清明时节插柳踏青，捧颗软糯青团陪你理性安排出游预算~",
                HeadStyle.PETAL, NeckStyle.SCARF, PropStyle.QINGTUAN, ParticleStyle.RAIN,
                0xFF4D8A57, 0xFFA2CFA0, 0xFFEBE5DE),
        GUYU("GUYU", Category.SOLAR_TERM, "谷雨", "牡丹茶杯装", "约每年 4 月 20 日",
                "谷雨春茶香正浓，戴上牡丹花帽品茗，今天也要精打细算~",
                HeadStyle.PEONY, NeckStyle.BOWTIE, PropStyle.TEA_CUP, ParticleStyle.PETAL,
                0xFFD45B7A, 0xFF42735C, 0xFFF7C9D4),
        LIXIA("LIXIA", Category.SOLAR_TERM, "立夏", "立夏斗蛋兜", "约每年 5 月 5 日",
                "立夏系上彩线立夏蛋兜，夏天也要守住每日必要额度不超支~",
                HeadStyle.SPROUT, NeckStyle.EGG_BIB, PropStyle.NONE, ParticleStyle.DEW,
                0xFFB5492B, 0xFF72B043, 0xFFF4B942),
        XIAOMAN("XIAOMAN", Category.SOLAR_TERM, "小满", "金穗麦芽帽", "约每年 5 月 21 日",
                "麦穗微黄将满未满，余额留点富余才是小满好时光喵~",
                HeadStyle.SPROUT, NeckStyle.SCARF, PropStyle.CHERRY_WHEAT, ParticleStyle.GOLD_STAR,
                0xFFE3A83B, 0xFF699E4E, 0xFFFFF3E2),
        MANGZHONG("MANGZHONG", Category.SOLAR_TERM, "芒种", "草帽青梅装", "约每年 6 月 5 日",
                "忙种之时戴好草帽煮杯青梅饮，小步攒鱼干最踏实~",
                HeadStyle.STRAW_HAT, NeckStyle.SAILOR, PropStyle.PLUM_CUP, ParticleStyle.PETAL,
                0xFFD9B25F, 0xFF4F8756, 0xFFB5492B),
        XIAZHI("XIAZHI", Category.SOLAR_TERM, "夏至", "凉扇西瓜装", "约每年 6 月 21 日",
                "夏至日长昼热，摇着小团扇啃口冰西瓜，非必要饮品少点一单~",
                HeadStyle.STRAW_HAT, NeckStyle.COLLAR, PropStyle.WATERMELON_FAN, ParticleStyle.DEW,
                0xFFE0524E, 0xFF458B58, 0xFF7AB8BF),
        XIAOSHU("XIAOSHU", Category.SOLAR_TERM, "小暑", "荷叶清凉帽", "约每年 7 月 7 日",
                "头顶碧绿荷叶帽纳凉，心静自然省下不少消暑预算喵~",
                HeadStyle.LOTUS_LEAF, NeckStyle.BOWTIE, PropStyle.PLUM_CUP, ParticleStyle.DEW,
                0xFF3E8E63, 0xFFF29C9C, 0xFF8CC5CE),
        DASHU("DASHU", Category.SOLAR_TERM, "大暑", "墨镜冰饮装", "约每年 7 月 23 日",
                "一年最热大暑天，小猫戴上酷酷墨镜端起冰饮提醒你控制预算~",
                HeadStyle.SUNGLASSES, NeckStyle.SCARF, PropStyle.ICE_DRINK, ParticleStyle.GOLD_STAR,
                0xFF2D2A32, 0xFF56B4D3, 0xFFF4B942),
        LIQIU("LIQIU", Category.SOLAR_TERM, "立秋", "红枫秋桃装", "约每年 8 月 7 日",
                "立秋啃口清甜秋桃，第一片红枫已停在猫耳边啦~",
                HeadStyle.MAPLE, NeckStyle.SCARF, PropStyle.PEACH, ParticleStyle.PETAL,
                0xFFC9532D, 0xFFF29C9C, 0xFFF4B942),
        CHUSHU("CHUSHU", Category.SOLAR_TERM, "处暑", "云朵河灯装", "约每年 8 月 23 日",
                "出暑迎爽秋，朵朵白云伴小灯漂过，记录今天的小确幸吧~",
                HeadStyle.CLOUD, NeckStyle.COLLAR, PropStyle.LOTUS_LAMP, ParticleStyle.MOON_STAR,
                0xFF6E9BC5, 0xFFFFF3E2, 0xFFF4B942),
        BAILU("BAILU", Category.SOLAR_TERM, "白露", "晨露桂花装", "约每年 9 月 7 日",
                "白露凝露缀花梢，沾满甜香桂花的猫猫为你守好钱包~",
                HeadStyle.OSMANTHUS, NeckStyle.SCARF, PropStyle.TEA_CUP, ParticleStyle.DEW,
                0xFFF2B830, 0xFF6D9B6B, 0xFFAEE0EA),
        QIUFEN("QIUFEN", Category.SOLAR_TERM, "秋分", "金秋丰收蟹装", "约每年 9 月 23 日",
                "秋分蟹肥稻香，戴上萌萌小螃蟹帽庆祝记账大丰收~",
                HeadStyle.CRAB_HAT, NeckStyle.BOWTIE, PropStyle.CHERRY_WHEAT, ParticleStyle.GOLD_STAR,
                0xFFD85C33, 0xFFF4B942, 0xFFFFF3E2),
        HANLU("HANLU", Category.SOLAR_TERM, "寒露", "赏菊秋帽装", "约每年 10 月 8 日",
                "露寒菊黄天气转凉，记得添衣也别忘了记录日常必需花销~",
                HeadStyle.CHRYSANTHEMUM, NeckStyle.SCARF, PropStyle.TEA_CUP, ParticleStyle.PETAL,
                0xFFE0A426, 0xFF8C4E32, 0xFFC9532D),
        SHUANGJIANG("SHUANGJIANG", Category.SOLAR_TERM, "霜降", "柿柿如意装", "约每年 10 月 23 日",
                "霜降霜染红柿挂枝头，祝你本月攒钱柿柿如意喵~",
                HeadStyle.PERSIMMON, NeckStyle.SCARF, PropStyle.NONE, ParticleStyle.PETAL,
                0xFFE86A28, 0xFF42735C, 0xFFFFF3E2),
        LIDONG("LIDONG", Category.SOLAR_TERM, "立冬", "补冬饺子装", "约每年 11 月 7 日",
                "立冬要端碗热腾腾的饺子！暖胃又省钱才是真幸福~",
                HeadStyle.WARM_CAP, NeckStyle.SCARF, PropStyle.DUMPLING, ParticleStyle.STEAM,
                0xFFB5492B, 0xFFFFF3E2, 0xFF3E3532),
        XIAOXUE("XIAOXUE", Category.SOLAR_TERM, "小雪", "雪花毛帽装", "约每年 11 月 22 日",
                "初雪点点飘落，小猫织好了蓝白毛线帽陪你过冬喵~",
                HeadStyle.BEANIE, NeckStyle.SCARF, PropStyle.NONE, ParticleStyle.SNOW_LIGHT,
                0xFF5D89B3, 0xFFFFF3E2, 0xFF8CC5CE),
        DAXUE("DAXUE", Category.SOLAR_TERM, "大雪", "厚雪耳罩装", "约每年 12 月 7 日",
                "鹅毛大雪纷飞日，戴上毛茸茸暖耳罩也能稳稳坚持记账！",
                HeadStyle.EARMUFF, NeckStyle.SCARF, PropStyle.TEA_CUP, ParticleStyle.SNOW_HEAVY,
                0xFF8C4E32, 0xFFFFF3E2, 0xFFB5492B),
        DONGZHI("DONGZHI", Category.SOLAR_TERM, "冬至", "汤圆暖锅装", "约每年 12 月 22 日",
                "冬至大如年！端一碗白胖甜汤圆，和像素小猫一起团圆升级~",
                HeadStyle.WARM_CAP, NeckStyle.COLLAR, PropStyle.TANGYUAN, ParticleStyle.STEAM,
                0xFFB5492B, 0xFFFFF3E2, 0xFFF4B942),
        XIAOHAN("XIAOHAN", Category.SOLAR_TERM, "小寒", "腊梅棉帽装", "约每年 1 月 5 日",
                "小寒腊梅暗香飘，厚棉帽保暖又体面，守住每日额度不打折~",
                HeadStyle.BOLT_BLOSSOM, NeckStyle.SCARF, PropStyle.TEA_CUP, ParticleStyle.SNOW_LIGHT,
                0xFFC44D58, 0xFF5B4036, 0xFFFFF3E2),
        DAHAN("DAHAN", Category.SOLAR_TERM, "大寒", "红炉年糕装", "约每年 1 月 20 日",
                "大寒岁末年味近，烘块甜年糕围炉记账，年年步步高~",
                HeadStyle.WARM_CAP, NeckStyle.SCARF, PropStyle.RICE_CAKE, ParticleStyle.STEAM,
                0xFFC83E2B, 0xFFF4B942, 0xFFFFF3E2),

        // ==================== 25 节日 ====================
        CHUXI("CHUXI", Category.FESTIVAL, "除夕", "除夕守岁红袄", "农历腊月最后一天",
                "爆竹辞旧岁！穿上除夕大红袄一起守岁迎新年喵~",
                HeadStyle.FORTUNE_HAT, NeckStyle.COLLAR, PropStyle.FIRECRACKER, ParticleStyle.SPARK,
                0xFFD4382C, 0xFFF4B942, 0xFFFFF3E2),
        SPRING_FESTIVAL("SPRING_FESTIVAL", Category.FESTIVAL, "春节", "醒狮招财拜年装", "农历正月初一至初三",
                "恭喜发财，小鱼干拿来！小猫换上醒狮头套给你拜大年~",
                HeadStyle.LION_HAT, NeckStyle.COLLAR, PropStyle.INGOT, ParticleStyle.GOLD_STAR,
                0xFFD4382C, 0xFFF4B942, 0xFFFFF3E2),
        LANTERN_FESTIVAL("LANTERN_FESTIVAL", Category.FESTIVAL, "元宵节", "花灯汤圆夜游装", "农历正月十五",
                "正月十五赏花灯吃元宵，祝你新一年花好月圆钱包鼓鼓！",
                HeadStyle.LANTERN_HEAD, NeckStyle.BELL, PropStyle.TANGYUAN, ParticleStyle.MOON_STAR,
                0xFFE0524E, 0xFFF4B942, 0xFFFFF3E2),
        LONGTAITOU("LONGTAITOU", Category.FESTIVAL, "龙抬头", "青龙角鸿运装", "农历二月初二",
                "二月二龙抬头！小猫戴上袖珍青龙角，一年鸿运当头起好步~",
                HeadStyle.DRAGON_HORNS, NeckStyle.SCARF, PropStyle.INGOT, ParticleStyle.GOLD_STAR,
                0xFF3A8E7E, 0xFFF4B942, 0xFFFFF3E2),
        DRAGON_BOAT("DRAGON_BOAT", Category.FESTIVAL, "端午节", "艾草粽子安康装", "农历五月初五",
                "粽叶飘香端午安康！戴上小粽帽吃颗甜粽子，消费稳中求胜~",
                HeadStyle.ZONGZI_HAT, NeckStyle.SAILOR, PropStyle.ZONGZI, ParticleStyle.DEW,
                0xFF42735C, 0xFFFFF3E2, 0xFFD9B25F),
        QIXI("QIXI", Category.FESTIVAL, "七夕节", "鹊桥巧果星河装", "农历七月初七",
                "七夕星河亮晶晶，祝你的每一份心动都预算充裕不超标~",
                HeadStyle.FLOWER_CROWN, NeckStyle.BELL, PropStyle.GIFT_BOX, ParticleStyle.HEART,
                0xFF7B57C9, 0xFFF29C9C, 0xFFF4B942),
        ZHONGYUAN("ZHONGYUAN", Category.FESTIVAL, "中元节", "莲花河灯祈福装", "农历七月十五",
                "河灯点点寄思念，小猫捧一盏莲花灯伴你岁月安澜。",
                HeadStyle.CLOUD, NeckStyle.COLLAR, PropStyle.LOTUS_LAMP, ParticleStyle.MOON_STAR,
                0xFF4D648D, 0xFFF29C9C, 0xFFF4B942),
        MID_AUTUMN("MID_AUTUMN", Category.FESTIVAL, "中秋节", "玉兔月饼团圆装", "农历八月十五",
                "但愿人长久，千里共婵娟！玉兔耳配甜月饼祝你中秋团圆快乐~",
                HeadStyle.RABBIT_EARS, NeckStyle.BELL, PropStyle.MOONCAKE, ParticleStyle.MOON_STAR,
                0xFFFFF3E2, 0xFFF4B942, 0xFFF29C9C),
        DOUBLE_NINTH("DOUBLE_NINTH", Category.FESTIVAL, "重阳节", "赏菊重阳糕礼装", "农历九月初九",
                "九九重阳登高望远，插朵金菊端盒重阳糕祝全家安康！",
                HeadStyle.CHRYSANTHEMUM, NeckStyle.SCARF, PropStyle.CAKE, ParticleStyle.PETAL,
                0xFFE0A426, 0xFFB5492B, 0xFF42735C),
        LABA("LABA", Category.FESTIVAL, "腊八节", "暖香腊八粥碗装", "农历腊月初八",
                "过了腊八就是年！喝碗热乎乎的腊八粥继续冲击年终预算吧~",
                HeadStyle.BEANIE, NeckStyle.SCARF, PropStyle.LABA_BOWL, ParticleStyle.STEAM,
                0xFF8C4E32, 0xFFD99B52, 0xFFFFF3E2),
        XIAONIAN("XIAONIAN", Category.FESTIVAL, "小年", "灶糖甜瓜迎福装", "农历腊月廿三",
                "小年祭灶嘴甜甜！年货清单先列好必要预算再下单喵~",
                HeadStyle.FORTUNE_HAT, NeckStyle.SCARF, PropStyle.CANDY_GUA, ParticleStyle.GOLD_STAR,
                0xFFC83E2B, 0xFFF4B942, 0xFFFFF3E2),
        NEW_YEAR("NEW_YEAR", Category.FESTIVAL, "元旦", "新年派对礼帽装", "公历 1 月 1 日",
                "元旦快乐！新月重启从 Lv.1 出发，今年也要当自律守财冠军！",
                HeadStyle.PARTY_HAT, NeckStyle.BOWTIE, PropStyle.GIFT_BOX, ParticleStyle.CONFETTI,
                0xFF4F698D, 0xFFF4B942, 0xFFE05A47),
        VALENTINE("VALENTINE", Category.FESTIVAL, "情人节", "爱心玫瑰甜蜜装", "公历 2 月 14 日",
                "浪漫也要量力而行哦~ 送你爱心礼盒和甜甜呼噜声喵！",
                HeadStyle.HEART_BAND, NeckStyle.BOWTIE, PropStyle.GIFT_BOX, ParticleStyle.HEART,
                0xFFE05A47, 0xFFF29C9C, 0xFFFFF3E2),
        WOMENS_DAY("WOMENS_DAY", Category.FESTIVAL, "妇女节", "繁花优雅致敬装", "公历 3 月 8 日",
                "愿你光芒万丈、自在悦己！买喜欢的花也要记下这一笔小美好~",
                HeadStyle.FLOWER_HAIRPIN, NeckStyle.ROSETTE, PropStyle.FLOWER_POT, ParticleStyle.PETAL,
                0xFFD45B7A, 0xFFF4B942, 0xFF42735C),
        ARBOR_DAY("ARBOR_DAY", Category.FESTIVAL, "植树节", "春芽小园丁装", "公历 3 月 12 日",
                "种下一棵小树苗，也像每天存下一条小鱼干一样慢慢成长~",
                HeadStyle.SPROUT, NeckStyle.SAILOR, PropStyle.FLOWER_POT, ParticleStyle.DEW,
                0xFF5A9E47, 0xFF8C4E32, 0xFFA2CFA0),
        APRIL_FOOLS("APRIL_FOOLS", Category.FESTIVAL, "愚人节", "彩虹小丑顽皮装", "公历 4 月 1 日",
                "今天是愚人节，但记账金额绝对不骗人哦！喵哈哈哈~",
                HeadStyle.JESTER_HAT, NeckStyle.BOWTIE, PropStyle.LOLLIPOP, ParticleStyle.CONFETTI,
                0xFF7B57C9, 0xFFF4B942, 0xFFE05A47),
        LABOR_DAY("LABOR_DAY", Category.FESTIVAL, "劳动节", "大红花劳动标兵装", "公历 5 月 1 日",
                "致敬每一位认真生活的劳动者！五一戴上大红花开心放个假~",
                HeadStyle.STAR_CAP, NeckStyle.ROSETTE, PropStyle.FLAG, ParticleStyle.GOLD_STAR,
                0xFFC83E2B, 0xFFF4B942, 0xFFFFF3E2),
        YOUTH_DAY("YOUTH_DAY", Category.FESTIVAL, "青年节", "青春蝴蝶结学院装", "公历 5 月 4 日",
                "青春正当时，朝气满满奔赴所爱，每笔开支都清清楚楚~",
                HeadStyle.NONE, NeckStyle.SAILOR, PropStyle.BOOK, ParticleStyle.SPARK,
                0xFF395676, 0xFFC83E2B, 0xFFFFF3E2),
        MOTHERS_DAY("MOTHERS_DAY", Category.FESTIVAL, "母亲节", "康乃馨礼盒暖心装", "5 月第 2 个星期日",
                "记得给妈妈说声辛苦啦，别忘了在必要心意栏留出这份预算~",
                HeadStyle.PEONY, NeckStyle.COLLAR, PropStyle.GIFT_BOX, ParticleStyle.HEART,
                0xFFD96B84, 0xFFFFF3E2, 0xFF42735C),
        CHILDRENS_DAY("CHILDRENS_DAY", Category.FESTIVAL, "儿童节", "竹蜻蜓糖果童趣装", "公历 6 月 1 日",
                "六一快乐！头顶竹蜻蜓手拿大波板糖，谁还不是只快乐小猫咪~",
                HeadStyle.PROPELLER, NeckStyle.BELL, PropStyle.LOLLIPOP, ParticleStyle.CONFETTI,
                0xFFF4B942, 0xFF5FA6E0, 0xFFE05A47),
        FATHERS_DAY("FATHERS_DAY", Category.FESTIVAL, "父亲节", "绅士领带小胡子装", "6 月第 3 个星期日",
                "贴上绅士小胡子系好蓝领带，祝酷酷的老爸父亲节快乐！",
                HeadStyle.NONE, NeckStyle.TIE_MUSTACHE, PropStyle.TEA_CUP, ParticleStyle.GOLD_STAR,
                0xFF395676, 0xFF3E3532, 0xFFF4B942),
        TEACHERS_DAY("TEACHERS_DAY", Category.FESTIVAL, "教师节", "学士帽书香致敬装", "公历 9 月 10 日",
                "桃李芬芳教师节快乐，感谢传道授业的老师们，今日满怀敬意~",
                HeadStyle.GRAD_CAP, NeckStyle.BOWTIE, PropStyle.BOOK, ParticleStyle.PETAL,
                0xFF3E3532, 0xFFF4B942, 0xFF42735C),
        NATIONAL_DAY("NATIONAL_DAY", Category.FESTIVAL, "国庆节", "国庆红星礼兵装", "公历 10 月 1 日至 3 日",
                "盛世华诞国庆快乐！举起小红旗，假期出游也要合理分配额度哦~",
                HeadStyle.STAR_CAP, NeckStyle.SAILOR, PropStyle.FLAG, ParticleStyle.CONFETTI,
                0xFFC83E2B, 0xFFF4B942, 0xFFFFF3E2),
        HALLOWEEN("HALLOWEEN", Category.FESTIVAL, "万圣节", "南瓜巫师糖果装", "公历 10 月 31 日",
                "不给小鱼干就捣蛋喵！巫师尖帽加南瓜灯已经点亮啦~",
                HeadStyle.WITCH_HAT, NeckStyle.BOWTIE, PropStyle.PUMPKIN, ParticleStyle.SPOOKY,
                0xFF6B3FA0, 0xFFE8702A, 0xFFF4B942),
        CHRISTMAS("CHRISTMAS", Category.FESTIVAL, "圣诞节", "圣诞铃铛红帽装", "公历 12 月 24 日至 25 日",
                "Jingle Bells~ 圣诞红帽配金铃铛，祝你拆礼不超支快乐过冬！",
                HeadStyle.SANTA_HAT, NeckStyle.BELL, PropStyle.GIFT_BOX, ParticleStyle.SNOW_LIGHT,
                0xFFC83E2B, 0xFFFFF3E2, 0xFF42735C);

        public final String id;
        public final Category category;
        public final String occasionName;
        public final String costumeTitle;
        public final String dateRule;
        public final String greeting;
        public final HeadStyle headStyle;
        public final NeckStyle neckStyle;
        public final PropStyle propStyle;
        public final ParticleStyle particleStyle;
        public final int primaryColor;
        public final int secondaryColor;
        public final int accentColor;

        Costume(
                String id,
                Category category,
                String occasionName,
                String costumeTitle,
                String dateRule,
                String greeting,
                HeadStyle headStyle,
                NeckStyle neckStyle,
                PropStyle propStyle,
                ParticleStyle particleStyle,
                int primaryColor,
                int secondaryColor,
                int accentColor) {
            this.id = id;
            this.category = category;
            this.occasionName = occasionName;
            this.costumeTitle = costumeTitle;
            this.dateRule = dateRule;
            this.greeting = greeting;
            this.headStyle = headStyle;
            this.neckStyle = neckStyle;
            this.propStyle = propStyle;
            this.particleStyle = particleStyle;
            this.primaryColor = primaryColor;
            this.secondaryColor = secondaryColor;
            this.accentColor = accentColor;
        }
    }

    /**
     * 农历日期结构体。
     */
    public static final class LunarDate {
        public final int year;
        public final int month;
        public final int day;
        public final boolean isLeap;

        public LunarDate(int year, int month, int day, boolean isLeap) {
            this.year = year;
            this.month = month;
            this.day = day;
            this.isLeap = isLeap;
        }
    }

    /**
     * 当前生效的限定装扮状态（自动跟随或手动试穿）。
     */
    public static final class ActiveCostume {
        public final Costume costume;
        public final boolean isOverride;

        public ActiveCostume(Costume costume, boolean isOverride) {
            this.costume = costume;
            this.isOverride = isOverride;
        }
    }

    /**
     * 下一个即将到来的节气/节日倒计时。
     */
    public static final class NextOccasion {
        public final Costume costume;
        public final LocalDate date;
        public final int daysUntil;

        public NextOccasion(Costume costume, LocalDate date, int daysUntil) {
            this.costume = costume;
            this.date = date;
            this.daysUntil = daysUntil;
        }
    }

    private static final Map<String, Costume> BY_ID;
    static {
        Map<String, Costume> map = new LinkedHashMap<>();
        for (Costume c : Costume.values()) {
            map.put(c.id, c);
        }
        BY_ID = Collections.unmodifiableMap(map);
    }

    // 与 Meeus 太阳视黄经扇区 (0..23，每 15° 一节气，0° 起于春分) 一一对应
    private static final Costume[] SOLAR_TERMS_BY_SECTOR = {
            Costume.CHUNFEN,
            Costume.QINGMING,
            Costume.GUYU,
            Costume.LIXIA,
            Costume.XIAOMAN,
            Costume.MANGZHONG,
            Costume.XIAZHI,
            Costume.XIAOSHU,
            Costume.DASHU,
            Costume.LIQIU,
            Costume.CHUSHU,
            Costume.BAILU,
            Costume.QIUFEN,
            Costume.HANLU,
            Costume.SHUANGJIANG,
            Costume.LIDONG,
            Costume.XIAOXUE,
            Costume.DAXUE,
            Costume.DONGZHI,
            Costume.XIAOHAN,
            Costume.DAHAN,
            Costume.LICHUN,
            Costume.YUSHUI,
            Costume.JINGZHE
    };

    // 1999-2100 年（共 102 项）经校验的中国传统农历压缩位图，基准 1999-02-16 为己卯年正月初一
    private static final LocalDate LUNAR_BASE = LocalDate.of(1999, 2, 16);
    private static final int LUNAR_MIN_YEAR = 1999;
    private static final int LUNAR_MAX_YEAR = 2100;
    private static final int[] LUNAR_INFO = {
            0x092E0, 0x0C960, 0x0D954, 0x0D4A0, 0x0DA50, 0x07552, 0x056A0, 0x0ABB7, 0x025D0, 0x092D0,
            0x0CAB5, 0x0A950, 0x0B4A0, 0x0BAA4, 0x0AD50, 0x055D9, 0x04BA0, 0x0A5B0, 0x15176, 0x052B0,
            0x0A930, 0x07954, 0x06AA0, 0x0AD50, 0x05B52, 0x04B60, 0x0A6E6, 0x0A4E0, 0x0D260, 0x0EA65,
            0x0D530, 0x05AA0, 0x076A3, 0x096D0, 0x04AFB, 0x04AD0, 0x0A4D0, 0x1D0B6, 0x0D250, 0x0D520,
            0x0DD45, 0x0B5A0, 0x056D0, 0x055B2, 0x049B0, 0x0A577, 0x0A4B0, 0x0AA50, 0x1B255, 0x06D20,
            0x0ADA0, 0x14B63, 0x09370, 0x049F8, 0x04970, 0x064B0, 0x168A6, 0x0EA50, 0x06B20, 0x1A6C4,
            0x0AAE0, 0x092E0, 0x0D2E3, 0x0C960, 0x0D557, 0x0D4A0, 0x0DA50, 0x05D55, 0x056A0, 0x0A6D0,
            0x055D4, 0x052D0, 0x0A9B8, 0x0A950, 0x0B4A0, 0x0B6A6, 0x0AD50, 0x055A0, 0x0ABA4, 0x0A5B0,
            0x052B0, 0x0B273, 0x06930, 0x07337, 0x06AA0, 0x0AD50, 0x14B55, 0x04B60, 0x0A570, 0x054E4,
            0x0D260, 0x0E968, 0x0D520, 0x0DAA0, 0x16AA6, 0x056D0, 0x04AE0, 0x0A9D4, 0x0A4D0, 0x0D150,
            0x0F252, 0x0D520
    };

    public static Costume byId(String id) {
        if (id == null || id.trim().isEmpty()) {
            return null;
        }
        return BY_ID.get(id.trim());
    }

    public static List<Costume> costumesByCategory(Category category) {
        List<Costume> result = new ArrayList<>();
        for (Costume c : Costume.values()) {
            if (c.category == category) {
                result.add(c);
            }
        }
        return result;
    }

    /**
     * 公历转农历（支持 1999-02-16 至 2100-12-31；超出范围返回 null）。
     */
    public static LunarDate toLunar(LocalDate date) {
        if (date == null || date.isBefore(LUNAR_BASE)) {
            return null;
        }
        int offset = (int) (date.toEpochDay() - LUNAR_BASE.toEpochDay());
        int year = LUNAR_MIN_YEAR;
        while (year <= LUNAR_MAX_YEAR) {
            int yearDays = lunarYearDays(LUNAR_INFO[year - LUNAR_MIN_YEAR]);
            if (offset < yearDays) {
                break;
            }
            offset -= yearDays;
            year++;
        }
        if (year > LUNAR_MAX_YEAR) {
            return null;
        }
        int code = LUNAR_INFO[year - LUNAR_MIN_YEAR];
        int leapMonth = code & 0xF;
        boolean isLeap = false;
        int month = 1;
        while (month <= 12) {
            int monthDays;
            if (isLeap) {
                monthDays = (code & 0x10000) != 0 ? 30 : 29;
            } else {
                monthDays = (code & (0x10000 >> month)) != 0 ? 30 : 29;
            }
            if (offset < monthDays) {
                break;
            }
            offset -= monthDays;
            if (leapMonth > 0 && month == leapMonth && !isLeap) {
                isLeap = true;
            } else {
                if (isLeap) {
                    isLeap = false;
                }
                month++;
            }
        }
        return new LunarDate(year, month, offset + 1, isLeap);
    }

    private static int lunarYearDays(int code) {
        int sum = 348;
        for (int bit = 0x8000; bit > 0x8; bit >>= 1) {
            if ((code & bit) != 0) {
                sum++;
            }
        }
        if ((code & 0xF) != 0) {
            sum += ((code & 0x10000) != 0) ? 30 : 29;
        }
        return sum;
    }

    /**
     * 判断公历日期是否为二十四节气之一（采用北京时间 UTC+8 当日零点到次日零点跨度太阳视黄经整 15° 跃迁）。
     */
    public static Costume solarTermForDate(LocalDate date) {
        if (date == null) {
            return null;
        }
        double jd0 = 2451545.0 + (date.toEpochDay() - 10957L) - 5.0 / 6.0;
        double jd1 = jd0 + 1.0;
        int s0 = (int) Math.floor(sunApparentLongitude(jd0) / 15.0);
        int s1 = (int) Math.floor(sunApparentLongitude(jd1) / 15.0);
        if (s0 != s1) {
            return SOLAR_TERMS_BY_SECTOR[(s1 % 24 + 24) % 24];
        }
        return null;
    }

    private static double sunApparentLongitude(double jd) {
        double t = (jd - 2451545.0) / 36525.0;
        double l0 = 280.46646 + 36000.76983 * t + 0.0003032 * t * t;
        double m = Math.toRadians(357.52911 + 35999.05029 * t - 0.0001537 * t * t);
        double c = (1.914602 - 0.004817 * t - 0.000014 * t * t) * Math.sin(m)
                + (0.019993 - 0.000101 * t) * Math.sin(2.0 * m)
                + 0.000289 * Math.sin(3.0 * m);
        double omega = Math.toRadians(125.04 - 1934.136 * t);
        double lon = (l0 + c - 0.00569 - 0.00478 * Math.sin(omega)) % 360.0;
        if (lon < 0.0) {
            lon += 360.0;
        }
        return lon;
    }

    /**
     * 判断指定日期命中的传统农历或公历/浮动节日（不含清明，清明统一以节气 QINGMING 表达）。
     */
    public static Costume festivalForDate(LocalDate date) {
        if (date == null) {
            return null;
        }
        Costume lunar = lunarFestivalForDate(date);
        if (lunar != null) {
            return lunar;
        }
        return gregorianFestivalForDate(date);
    }

    private static Costume lunarFestivalForDate(LocalDate date) {
        LunarDate nextDay = toLunar(date.plusDays(1));
        if (nextDay != null && !nextDay.isLeap && nextDay.month == 1 && nextDay.day == 1) {
            return Costume.CHUXI;
        }
        LunarDate lunar = toLunar(date);
        if (lunar == null || lunar.isLeap) {
            return null;
        }
        if (lunar.month == 1 && lunar.day >= 1 && lunar.day <= 3) {
            return Costume.SPRING_FESTIVAL;
        }
        if (lunar.month == 1 && lunar.day == 15) {
            return Costume.LANTERN_FESTIVAL;
        }
        if (lunar.month == 2 && lunar.day == 2) {
            return Costume.LONGTAITOU;
        }
        if (lunar.month == 5 && lunar.day == 5) {
            return Costume.DRAGON_BOAT;
        }
        if (lunar.month == 7 && lunar.day == 7) {
            return Costume.QIXI;
        }
        if (lunar.month == 7 && lunar.day == 15) {
            return Costume.ZHONGYUAN;
        }
        if (lunar.month == 8 && lunar.day == 15) {
            return Costume.MID_AUTUMN;
        }
        if (lunar.month == 9 && lunar.day == 9) {
            return Costume.DOUBLE_NINTH;
        }
        if (lunar.month == 12 && lunar.day == 8) {
            return Costume.LABA;
        }
        if (lunar.month == 12 && lunar.day == 23) {
            return Costume.XIAONIAN;
        }
        return null;
    }

    private static Costume gregorianFestivalForDate(LocalDate date) {
        int m = date.getMonthValue();
        int d = date.getDayOfMonth();
        if (m == 1 && d == 1) {
            return Costume.NEW_YEAR;
        }
        if (m == 2 && d == 14) {
            return Costume.VALENTINE;
        }
        if (m == 3 && d == 8) {
            return Costume.WOMENS_DAY;
        }
        if (m == 3 && d == 12) {
            return Costume.ARBOR_DAY;
        }
        if (m == 4 && d == 1) {
            return Costume.APRIL_FOOLS;
        }
        if (m == 5 && d == 1) {
            return Costume.LABOR_DAY;
        }
        if (m == 5 && d == 4) {
            return Costume.YOUTH_DAY;
        }
        if (m == 5 && date.equals(
                LocalDate.of(date.getYear(), 5, 1).with(TemporalAdjusters.dayOfWeekInMonth(2, DayOfWeek.SUNDAY)))) {
            return Costume.MOTHERS_DAY;
        }
        if (m == 6 && d == 1) {
            return Costume.CHILDRENS_DAY;
        }
        if (m == 6 && date.equals(
                LocalDate.of(date.getYear(), 6, 1).with(TemporalAdjusters.dayOfWeekInMonth(3, DayOfWeek.SUNDAY)))) {
            return Costume.FATHERS_DAY;
        }
        if (m == 9 && d == 10) {
            return Costume.TEACHERS_DAY;
        }
        if (m == 10 && d >= 1 && d <= 3) {
            return Costume.NATIONAL_DAY;
        }
        if (m == 10 && d == 31) {
            return Costume.HALLOWEEN;
        }
        if (m == 12 && (d == 24 || d == 25)) {
            return Costume.CHRISTMAS;
        }
        return null;
    }

    /**
     * 解析指定日期应自动穿戴的主装扮（节日优先于节气；若都无则返回 null）。
     */
    public static Costume resolveForDate(LocalDate date) {
        Costume festival = festivalForDate(date);
        if (festival != null) {
            return festival;
        }
        return solarTermForDate(date);
    }

    /**
     * 返回指定日期命中的所有节日与节气列表（已去重，先节日后节气）。
     */
    public static List<Costume> resolveAllForDate(LocalDate date) {
        List<Costume> list = new ArrayList<>(3);
        if (date == null) {
            return list;
        }
        Costume lunar = lunarFestivalForDate(date);
        if (lunar != null) {
            list.add(lunar);
        }
        Costume greg = gregorianFestivalForDate(date);
        if (greg != null && !list.contains(greg)) {
            list.add(greg);
        }
        Costume term = solarTermForDate(date);
        if (term != null && !list.contains(term)) {
            list.add(term);
        }
        return list;
    }

    /**
     * 结合宠物衣橱手动试穿偏好，解析当前实际展示装扮（有效 override 优先，否则自动跟随 today）。
     */
    public static ActiveCostume resolveActiveCostume(String overrideId, LocalDate today) {
        Costume overridden = byId(overrideId);
        if (overridden != null) {
            return new ActiveCostume(overridden, true);
        }
        return new ActiveCostume(resolveForDate(today), false);
    }

    /**
     * 查找 fromDate 之后最近的一个节气或节日及剩余天数（从次日起向后最多扫描 366 天）。
     */
    public static NextOccasion findNextOccasion(LocalDate fromDate) {
        if (fromDate == null) {
            return null;
        }
        for (int i = 1; i <= 366; i++) {
            LocalDate d = fromDate.plusDays(i);
            Costume hit = resolveForDate(d);
            if (hit != null) {
                return new NextOccasion(hit, d, i);
            }
        }
        return null;
    }

    /**
     * 查找某套限定装扮在 fromDate（含当日）起 370 天内的最近触发日期。
     */
    public static LocalDate findNextDateFor(Costume target, LocalDate fromDate) {
        if (target == null || fromDate == null) {
            return null;
        }
        for (int i = 0; i <= 370; i++) {
            LocalDate d = fromDate.plusDays(i);
            if (resolveAllForDate(d).contains(target)) {
                return d;
            }
        }
        return null;
    }
}

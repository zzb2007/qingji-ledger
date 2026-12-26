package cn.qingji.ledger;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/**
 * 纯原生 Canvas 16×16 复古像素电子宠物动画视图（支持 5 种宠物物种、Lv.1~Lv.10 十级成长装扮、49 套节气/节日限定装扮与 5 种情绪特效）。
 */
public class PixelCatView extends View {

    private static final int COL_OUTLINE = 0xFF3A2B24;
    private static final int COL_FUR = 0xFFE58E52;
    private static final int COL_STRIPE = 0xFFC86D3B;
    private static final int COL_CREAM = 0xFFFFF3E2;
    private static final int COL_PINK = 0xFFF29C9C;
    private static final int COL_SCARF = 0xFFB5492B;
    private static final int COL_GREEN = 0xFF42735C;
    private static final int COL_GOLD = 0xFFF4B942;
    private static final int COL_BLUE = 0xFF6E9BC5;
    private static final int COL_INDIGO = 0xFF395676;
    private static final int COL_HAT = 0xFF3E3532;
    private static final int COL_BERET = 0xFF8C4E32;
    private static final int COL_PURPLE = 0xFF7B57C9;
    private static final int COL_HEART = 0xFFE05A47;
    private static final int COL_FLOOR = 0xFFEBE5DE;
    private static final int COL_SKY_DEW = 0xFF9CD8EA;

    private static final String[] CAT_GRID = {
            "................",
            "...KK......KK...",
            "..KOPK....KPOK..",
            "..KODKKKKKKDOK..",
            ".KOOODDDDDDOOOK.",
            ".KOOOOOOOOOOOOK.",
            ".KOOOOOOOOOOOOK.",
            ".KPOOWWKKWWOOPK.",
            "..KOOOWWWWOOOK..",
            "...KKKKKKKKKK...",
            "..KOOOWWWWOOOK..",
            "..KOOOWWWWOOOK..",
            ".KDOOOWWWWOOODK.",
            ".KOOOOWWWWOOOOK.",
            "..KWWKOOOOKWWK..",
            "...KK......KK..."
    };

    private static final String[] SHIBA_GRID = {
            "................",
            "..KK........KK..",
            "..KPK......KPK..",
            "..KOOKKKKKKOOK..",
            ".KOOOWODDOWOOOK.",
            ".KOOOOOOOOOOOOK.",
            ".KOOOOOWWOOOOOK.",
            ".KPOOWWKKWWOOPK.",
            "..KWWWWWWWWWWK..",
            "...KKKKKKKKKK...",
            "..KOOOWWWWOOOK..",
            "..KOOOWWWWOOOK..",
            ".KDOOOWWWWOOODK.",
            ".KOOOOWWWWOOOOK.",
            "..KWWKOOOOKWWK..",
            "...KK......KK..."
    };

    private static final String[] RABBIT_GRID = {
            "................",
            "................",
            "....KKKKKKKK....",
            "..KKOOOOOOOOKK..",
            ".KPKOOOOOOOOKPK.",
            ".KPKOOOOOOOOKPK.",
            ".KDKOOOOOOOOKDK.",
            ".KDKOWWPPWWOKDK.",
            "..KKOOWWWWOOKK..",
            "...KKKKKKKKKK...",
            "..KOOOWWWWOOOK..",
            "..KOOOWWWWOOOK..",
            ".KDOOOWWWWOOODK.",
            ".KOOOOWWWWOOOOK.",
            "..KWWKOOOOKWWK..",
            "...KK......KK..."
    };

    private static final String[] HAMSTER_GRID = {
            "................",
            "...KK......KK...",
            "..KPOK....KOPK..",
            "..KOOKKKKKKOOK..",
            ".KOOOOODDOOOOOK.",
            ".KOOOOOOOOOOOOK.",
            ".KOOOOOOOOOOOOK.",
            "KPWWWWWWWWWWWWPK",
            ".KWWWWWWWWWWWWK.",
            "...KKKKKKKKKK...",
            "..KOOOWWWWOOOK..",
            "..KOOOWWWWOOOK..",
            ".KOOOWWWWWWOOOK.",
            ".KOOOWWWWWWOOOK.",
            "..KWWKOOOOKWWK..",
            "...KK......KK..."
    };

    private static final String[] RED_PANDA_GRID = {
            "................",
            "..KKK......KKK..",
            ".KWWPK....KPWWK.",
            "..KOOOKKKKOOOK..",
            ".KOWWOOOOOOWWOK.",
            ".KOOOOOOOOOOOOK.",
            ".KOOODWKKWDOOOK.",
            ".KWWWDWWWWDWWWK.",
            "..KDDDDWWDDDDK..",
            "...KKKKKKKKKK...",
            "..KDDDOOOODDDK..",
            "..KDDDDDDDDDDK..",
            ".KODDDDDDDDDDOK.",
            ".KDDDDDDDDDDDDK.",
            "..KDDK....KDDK..",
            "...KK......KK..."
    };

    private final Paint pixelPaint = new Paint();
    private PetLogic.Species species = PetLogic.Species.CAT;
    private int stageLevel = 1;
    private PetLogic.Mood mood = PetLogic.Mood.HAPPY;
    private FestivalLogic.Costume activeCostume = null;
    private boolean compactMode = false;
    private boolean staticPreview = false;

    private int tick = 0;
    private long effectEndAt = 0L;
    private int effectType = 0; // 0=无, 1=喂小鱼干, 2=摸摸头

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (staticPreview) {
                return;
            }
            tick = (tick + 1) % 8;
            if (effectType != 0 && System.currentTimeMillis() >= effectEndAt) {
                effectType = 0;
            }
            invalidate();
            postDelayed(this, effectType != 0 ? 220L : 450L);
        }
    };

    public PixelCatView(Context context) {
        super(context);
        pixelPaint.setAntiAlias(false);
        pixelPaint.setStyle(Paint.Style.FILL);
    }

    public void setCompactMode(boolean compact) {
        this.compactMode = compact;
        invalidate();
    }

    public void setStaticPreview(boolean staticPreview) {
        this.staticPreview = staticPreview;
        if (staticPreview) {
            removeCallbacks(ticker);
            tick = 0;
            effectType = 0;
        } else if (isAttachedToWindow()) {
            removeCallbacks(ticker);
            postDelayed(ticker, 450L);
        }
        invalidate();
    }

    public void setSpecies(PetLogic.Species species) {
        this.species = species == null ? PetLogic.Species.CAT : species;
        invalidate();
    }

    public void setPetAppearance(int stageLevel, PetLogic.Mood mood) {
        setPetAppearance(this.species, stageLevel, mood, null);
    }

    public void setPetAppearance(
            int stageLevel, PetLogic.Mood mood, FestivalLogic.Costume costume) {
        setPetAppearance(this.species, stageLevel, mood, costume);
    }

    public void setPetAppearance(
            PetLogic.Species species,
            int stageLevel,
            PetLogic.Mood mood,
            FestivalLogic.Costume costume) {
        this.species = species == null ? PetLogic.Species.CAT : species;
        this.stageLevel = Math.max(1, Math.min(10, stageLevel));
        this.mood = mood == null ? PetLogic.Mood.HAPPY : mood;
        this.activeCostume = costume;
        invalidate();
    }

    public void playFeedAnimation() {
        if (staticPreview) {
            return;
        }
        effectType = 1;
        effectEndAt = System.currentTimeMillis() + 1800L;
        removeCallbacks(ticker);
        post(ticker);
    }

    public void playPetAnimation() {
        if (staticPreview) {
            return;
        }
        effectType = 2;
        effectEndAt = System.currentTimeMillis() + 1400L;
        removeCallbacks(ticker);
        post(ticker);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        removeCallbacks(ticker);
        if (!staticPreview) {
            postDelayed(ticker, 450L);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(ticker);
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth() - getPaddingLeft() - getPaddingRight();
        float h = getHeight() - getPaddingTop() - getPaddingBottom();
        if (w <= 0f || h <= 0f) {
            return;
        }
        float size = Math.min(w, h);
        float px = size / 16f;
        float ox = getPaddingLeft() + (w - size) * 0.5f;
        float oy = getPaddingTop() + (h - size) * 0.5f;

        if (!compactMode) {
            pixelPaint.setColor(COL_FLOOR);
            canvas.drawRect(ox + px * 1f, oy + px * 15f, ox + px * 15f, oy + px * 16f, pixelPaint);
        }

        float bounceOffsetPx = (!staticPreview && effectType != 0 && (tick % 2 == 1)) ? -px * 0.5f : 0f;
        float cyOffset = oy + bounceOffsetPx;

        // 等级模式且处于 Lv.7 / Lv.10 时，披风先于猫体绘制
        if (activeCostume == null) {
            if (stageLevel == 7) {
                drawCape(canvas, ox, cyOffset, px, COL_INDIGO, COL_GREEN);
            } else if (stageLevel >= 10) {
                drawCape(canvas, ox, cyOffset, px, COL_PURPLE, COL_GOLD);
            }
        }

        // 1. 基础 16x16 宠物身体（按物种选择像素点阵与毛色）
        String[] grid = gridForSpecies(species);
        for (int r = 0; r < 16; r++) {
            String row = grid[r];
            for (int c = 0; c < 16; c++) {
                char ch = row.charAt(c);
                int color = colorForChar(ch, species);
                if (color != 0) {
                    drawPx(canvas, ox, cyOffset, px, c, r, color);
                }
            }
        }

        // 2. 物种专属尾巴摆动动画
        drawTail(canvas, ox, cyOffset, px);

        // 3. 装扮饰品：限定节日/节气优先，否则按 Lv.1~Lv.10 等级饰品绘制
        if (activeCostume != null) {
            drawFestivalHeadAndNeck(canvas, ox, cyOffset, px, activeCostume);
        } else {
            drawStageAccessories(canvas, ox, cyOffset, px);
        }

        // 4. 根据情绪绘制眼睛
        PetLogic.Mood activeMood = (effectType != 0) ? PetLogic.Mood.ECSTATIC : mood;
        drawEyesAndEffects(canvas, ox, cyOffset, px, activeMood);

        // 5. 大暑墨镜需要覆盖在眼睛图层之上，同时绘制手持道具与氛围粒子
        if (activeCostume != null) {
            if (activeCostume.headStyle == FestivalLogic.HeadStyle.SUNGLASSES) {
                drawSunglasses(canvas, ox, cyOffset, px, activeCostume.primaryColor, activeCostume.secondaryColor);
            }
            drawFestivalProp(canvas, ox, cyOffset, px, activeCostume);
            drawFestivalParticles(canvas, ox, cyOffset, px, activeCostume);
        }

        // 6. 互动特效（吃小鱼干 / 摸头冒爱心）
        if (!staticPreview) {
            if (effectType == 1) {
                int fy = (tick % 2 == 0) ? 8 : 7;
                drawPx(canvas, ox, cyOffset, px, 1, fy, COL_BLUE);
                drawPx(canvas, ox, cyOffset, px, 2, fy, COL_BLUE);
                drawPx(canvas, ox, cyOffset, px, 3, fy, COL_CREAM);
                drawPx(canvas, ox, cyOffset, px, 0, fy - 1, COL_BLUE);
                drawPx(canvas, ox, cyOffset, px, 0, fy + 1, COL_BLUE);
                drawHeart(canvas, ox, cyOffset, px, 12, (tick % 2 == 0) ? 1 : 0);
            } else if (effectType == 2) {
                drawHeart(canvas, ox, cyOffset, px, 1, (tick % 2 == 0) ? 1 : 0);
                drawHeart(canvas, ox, cyOffset, px, 12, (tick % 2 == 1) ? 1 : 0);
            }
        }
    }

    // ==================== 49 套节气/节日装扮绘制器 ====================

    private void drawFestivalHeadAndNeck(
            Canvas canvas, float ox, float oy, float px, FestivalLogic.Costume c) {
        int p1 = c.primaryColor;
        int p2 = c.secondaryColor;
        int p3 = c.accentColor;

        switch (c.headStyle) {
            case SPROUT:
                drawPx(canvas, ox, oy, px, 7, 2, p1);
                drawPx(canvas, ox, oy, px, 8, 2, p1);
                drawPx(canvas, ox, oy, px, 6, 1, p1);
                drawPx(canvas, ox, oy, px, 9, 1, p1);
                drawPx(canvas, ox, oy, px, 7, 1, p3);
                break;
            case UMBRELLA:
                for (int col = 2; col <= 13; col++) {
                    drawPx(canvas, ox, oy, px, col, 1, (col % 3 == 0) ? p2 : p1);
                }
                for (int col = 4; col <= 11; col++) {
                    drawPx(canvas, ox, oy, px, col, 0, p1);
                }
                drawPx(canvas, ox, oy, px, 7, 2, COL_HAT);
                drawPx(canvas, ox, oy, px, 2, 2, p2);
                drawPx(canvas, ox, oy, px, 13, 2, p2);
                break;
            case BOLT_BLOSSOM:
                for (int col = 5; col <= 10; col++) {
                    drawPx(canvas, ox, oy, px, col, 1, p2);
                }
                for (int col = 4; col <= 11; col++) {
                    drawPx(canvas, ox, oy, px, col, 2, p1);
                }
                drawPx(canvas, ox, oy, px, 3, 2, p3);
                drawPx(canvas, ox, oy, px, 12, 1, p1);
                break;
            case FLOWER_CROWN:
                for (int col = 4; col <= 11; col++) {
                    drawPx(canvas, ox, oy, px, col, 2, p1);
                }
                drawPx(canvas, ox, oy, px, 4, 1, p2);
                drawPx(canvas, ox, oy, px, 7, 1, p3);
                drawPx(canvas, ox, oy, px, 8, 1, p2);
                drawPx(canvas, ox, oy, px, 11, 1, p3);
                break;
            case PETAL:
                drawPx(canvas, ox, oy, px, 4, 1, p1);
                drawPx(canvas, ox, oy, px, 5, 2, p1);
                drawPx(canvas, ox, oy, px, 6, 1, p2);
                drawPx(canvas, ox, oy, px, 10, 1, p2);
                drawPx(canvas, ox, oy, px, 11, 2, p1);
                drawPx(canvas, ox, oy, px, 12, 1, p3);
                break;
            case PEONY:
                for (int col = 5; col <= 10; col++) {
                    drawPx(canvas, ox, oy, px, col, 1, p1);
                }
                for (int col = 6; col <= 9; col++) {
                    drawPx(canvas, ox, oy, px, col, 0, p3);
                }
                drawPx(canvas, ox, oy, px, 7, 1, COL_GOLD);
                drawPx(canvas, ox, oy, px, 8, 1, COL_GOLD);
                drawPx(canvas, ox, oy, px, 4, 2, p2);
                drawPx(canvas, ox, oy, px, 11, 2, p2);
                break;
            case STRAW_HAT:
                for (int col = 5; col <= 10; col++) {
                    drawPx(canvas, ox, oy, px, col, 0, p1);
                    drawPx(canvas, ox, oy, px, col, 1, (col == 7 || col == 8) ? p3 : p2);
                }
                for (int col = 2; col <= 13; col++) {
                    drawPx(canvas, ox, oy, px, col, 2, p1);
                }
                break;
            case LOTUS_LEAF:
                for (int col = 5; col <= 10; col++) {
                    drawPx(canvas, ox, oy, px, col, 0, p1);
                }
                for (int col = 3; col <= 12; col++) {
                    drawPx(canvas, ox, oy, px, col, 1, p1);
                }
                drawPx(canvas, ox, oy, px, 7, 1, p3);
                drawPx(canvas, ox, oy, px, 3, 2, p2);
                break;
            case MAPLE:
                drawPx(canvas, ox, oy, px, 3, 0, p1);
                drawPx(canvas, ox, oy, px, 2, 1, p1);
                drawPx(canvas, ox, oy, px, 3, 1, p3);
                drawPx(canvas, ox, oy, px, 4, 1, p1);
                drawPx(canvas, ox, oy, px, 3, 2, p1);
                drawPx(canvas, ox, oy, px, 11, 1, p1);
                drawPx(canvas, ox, oy, px, 12, 2, p3);
                break;
            case CLOUD:
                for (int col = 4; col <= 7; col++) {
                    drawPx(canvas, ox, oy, px, col, 1, p2);
                }
                drawPx(canvas, ox, oy, px, 5, 0, p2);
                drawPx(canvas, ox, oy, px, 6, 0, p1);
                for (int col = 9; col <= 12; col++) {
                    drawPx(canvas, ox, oy, px, col, 1, p2);
                }
                drawPx(canvas, ox, oy, px, 10, 0, p2);
                break;
            case OSMANTHUS:
                drawPx(canvas, ox, oy, px, 2, 1, p1);
                drawPx(canvas, ox, oy, px, 4, 1, p1);
                drawPx(canvas, ox, oy, px, 3, 2, p2);
                drawPx(canvas, ox, oy, px, 11, 1, p1);
                drawPx(canvas, ox, oy, px, 13, 1, p1);
                drawPx(canvas, ox, oy, px, 12, 2, p2);
                break;
            case CRAB_HAT:
                drawPx(canvas, ox, oy, px, 4, 0, p1);
                drawPx(canvas, ox, oy, px, 6, 0, p3);
                drawPx(canvas, ox, oy, px, 9, 0, p3);
                drawPx(canvas, ox, oy, px, 11, 0, p1);
                for (int col = 5; col <= 10; col++) {
                    drawPx(canvas, ox, oy, px, col, 1, p1);
                    drawPx(canvas, ox, oy, px, col, 2, p2);
                }
                break;
            case CHRYSANTHEMUM:
                for (int col = 6; col <= 9; col++) {
                    drawPx(canvas, ox, oy, px, col, 0, p1);
                    drawPx(canvas, ox, oy, px, col, 2, p1);
                }
                for (int col = 5; col <= 10; col++) {
                    drawPx(canvas, ox, oy, px, col, 1, p1);
                }
                drawPx(canvas, ox, oy, px, 7, 1, p2);
                drawPx(canvas, ox, oy, px, 8, 1, p2);
                drawPx(canvas, ox, oy, px, 4, 2, p3);
                break;
            case PERSIMMON:
                drawPx(canvas, ox, oy, px, 7, 0, p2);
                drawPx(canvas, ox, oy, px, 8, 0, p2);
                for (int col = 6; col <= 9; col++) {
                    drawPx(canvas, ox, oy, px, col, 1, p1);
                    drawPx(canvas, ox, oy, px, col, 2, p1);
                }
                drawPx(canvas, ox, oy, px, 8, 1, p3);
                break;
            case WARM_CAP:
                for (int col = 5; col <= 10; col++) {
                    drawPx(canvas, ox, oy, px, col, 0, p1);
                    drawPx(canvas, ox, oy, px, col, 1, p1);
                }
                for (int col = 4; col <= 11; col++) {
                    drawPx(canvas, ox, oy, px, col, 2, p2);
                }
                drawPx(canvas, ox, oy, px, 7, 1, p3);
                drawPx(canvas, ox, oy, px, 8, 1, p3);
                break;
            case BEANIE:
                drawPx(canvas, ox, oy, px, 7, 0, p2);
                drawPx(canvas, ox, oy, px, 8, 0, p2);
                for (int col = 5; col <= 10; col++) {
                    drawPx(canvas, ox, oy, px, col, 1, p1);
                }
                for (int col = 4; col <= 11; col++) {
                    drawPx(canvas, ox, oy, px, col, 2, (col % 2 == 0) ? p2 : p1);
                }
                break;
            case EARMUFF:
                for (int col = 4; col <= 11; col++) {
                    drawPx(canvas, ox, oy, px, col, 1, p1);
                }
                for (int r = 2; r <= 4; r++) {
                    drawPx(canvas, ox, oy, px, 1, r, p2);
                    drawPx(canvas, ox, oy, px, 2, r, p3);
                    drawPx(canvas, ox, oy, px, 13, r, p3);
                    drawPx(canvas, ox, oy, px, 14, r, p2);
                }
                break;
            case LION_HAT:
                drawPx(canvas, ox, oy, px, 7, 0, p2);
                drawPx(canvas, ox, oy, px, 8, 0, p2);
                for (int col = 4; col <= 11; col++) {
                    drawPx(canvas, ox, oy, px, col, 1, p1);
                }
                for (int col = 3; col <= 12; col++) {
                    drawPx(canvas, ox, oy, px, col, 2, (col == 7 || col == 8) ? p1 : p3);
                }
                break;
            case LANTERN_HEAD:
                for (int col = 4; col <= 11; col++) {
                    drawPx(canvas, ox, oy, px, col, 2, p1);
                }
                drawPx(canvas, ox, oy, px, 7, 2, p2);
                drawPx(canvas, ox, oy, px, 8, 2, p2);
                drawPx(canvas, ox, oy, px, 1, 1, p2);
                drawPx(canvas, ox, oy, px, 1, 2, p1);
                drawPx(canvas, ox, oy, px, 1, 3, p1);
                drawPx(canvas, ox, oy, px, 1, 4, p2);
                drawPx(canvas, ox, oy, px, 14, 1, p2);
                drawPx(canvas, ox, oy, px, 14, 2, p1);
                drawPx(canvas, ox, oy, px, 14, 3, p1);
                drawPx(canvas, ox, oy, px, 14, 4, p2);
                break;
            case DRAGON_HORNS:
                drawPx(canvas, ox, oy, px, 4, 0, p1);
                drawPx(canvas, ox, oy, px, 5, 1, p1);
                drawPx(canvas, ox, oy, px, 5, 2, p2);
                drawPx(canvas, ox, oy, px, 11, 0, p1);
                drawPx(canvas, ox, oy, px, 10, 1, p1);
                drawPx(canvas, ox, oy, px, 10, 2, p2);
                drawPx(canvas, ox, oy, px, 7, 2, p2);
                drawPx(canvas, ox, oy, px, 8, 2, p2);
                break;
            case ZONGZI_HAT:
                drawPx(canvas, ox, oy, px, 7, 0, p1);
                drawPx(canvas, ox, oy, px, 8, 0, p1);
                for (int col = 6; col <= 9; col++) {
                    drawPx(canvas, ox, oy, px, col, 1, p1);
                }
                for (int col = 5; col <= 10; col++) {
                    drawPx(canvas, ox, oy, px, col, 2, (col == 7 || col == 8) ? p2 : p1);
                }
                break;
            case RABBIT_EARS:
                for (int r = 0; r <= 2; r++) {
                    drawPx(canvas, ox, oy, px, 4, r, p1);
                    drawPx(canvas, ox, oy, px, 5, r, r == 1 ? p3 : p1);
                    drawPx(canvas, ox, oy, px, 10, r, r == 1 ? p3 : p1);
                    drawPx(canvas, ox, oy, px, 11, r, p1);
                }
                drawPx(canvas, ox, oy, px, 7, 2, p2);
                drawPx(canvas, ox, oy, px, 8, 2, p2);
                break;
            case PARTY_HAT:
                drawPx(canvas, ox, oy, px, 7, 0, p2);
                for (int col = 6; col <= 9; col++) {
                    drawPx(canvas, ox, oy, px, col, 1, (col == 7 || col == 8) ? p3 : p1);
                }
                for (int col = 5; col <= 10; col++) {
                    drawPx(canvas, ox, oy, px, col, 2, p1);
                }
                break;
            case HEART_BAND:
                for (int col = 4; col <= 11; col++) {
                    drawPx(canvas, ox, oy, px, col, 2, p2);
                }
                drawPx(canvas, ox, oy, px, 5, 0, p1);
                drawPx(canvas, ox, oy, px, 6, 1, p1);
                drawPx(canvas, ox, oy, px, 7, 0, p1);
                drawPx(canvas, ox, oy, px, 9, 0, p1);
                drawPx(canvas, ox, oy, px, 10, 1, p1);
                drawPx(canvas, ox, oy, px, 11, 0, p1);
                break;
            case FLOWER_HAIRPIN:
                drawPx(canvas, ox, oy, px, 2, 1, p1);
                drawPx(canvas, ox, oy, px, 3, 1, p2);
                drawPx(canvas, ox, oy, px, 4, 1, p1);
                drawPx(canvas, ox, oy, px, 3, 2, p3);
                drawPx(canvas, ox, oy, px, 7, 2, p2);
                drawPx(canvas, ox, oy, px, 8, 2, p2);
                break;
            case JESTER_HAT:
                drawPx(canvas, ox, oy, px, 3, 0, p1);
                drawPx(canvas, ox, oy, px, 7, 0, p2);
                drawPx(canvas, ox, oy, px, 8, 0, p2);
                drawPx(canvas, ox, oy, px, 12, 0, p3);
                for (int col = 4; col <= 11; col++) {
                    int colFill = (col % 3 == 0) ? p3 : ((col % 2 == 0) ? p1 : p2);
                    drawPx(canvas, ox, oy, px, col, 1, colFill);
                    drawPx(canvas, ox, oy, px, col, 2, colFill);
                }
                break;
            case PROPELLER:
                for (int col = 4; col <= 11; col++) {
                    drawPx(canvas, ox, oy, px, col, 0, (col == 7 || col == 8) ? COL_HAT : p1);
                }
                drawPx(canvas, ox, oy, px, 7, 1, COL_HAT);
                drawPx(canvas, ox, oy, px, 8, 1, COL_HAT);
                for (int col = 5; col <= 10; col++) {
                    drawPx(canvas, ox, oy, px, col, 2, (col % 2 == 0) ? p2 : p3);
                }
                break;
            case GRAD_CAP:
                for (int col = 3; col <= 12; col++) {
                    drawPx(canvas, ox, oy, px, col, 1, p1);
                }
                for (int col = 5; col <= 10; col++) {
                    drawPx(canvas, ox, oy, px, col, 2, p1);
                }
                drawPx(canvas, ox, oy, px, 12, 2, p2);
                drawPx(canvas, ox, oy, px, 12, 3, p2);
                drawPx(canvas, ox, oy, px, 12, 4, p2);
                break;
            case STAR_CAP:
                for (int col = 5; col <= 10; col++) {
                    drawPx(canvas, ox, oy, px, col, 0, p1);
                }
                for (int col = 4; col <= 11; col++) {
                    drawPx(canvas, ox, oy, px, col, 1, p1);
                    drawPx(canvas, ox, oy, px, col, 2, p1);
                }
                drawPx(canvas, ox, oy, px, 7, 1, p2);
                drawPx(canvas, ox, oy, px, 8, 1, p2);
                break;
            case WITCH_HAT:
                drawPx(canvas, ox, oy, px, 7, 0, p1);
                drawPx(canvas, ox, oy, px, 8, 0, p1);
                for (int col = 6; col <= 9; col++) {
                    drawPx(canvas, ox, oy, px, col, 1, (col == 7 || col == 8) ? p2 : p1);
                }
                for (int col = 3; col <= 12; col++) {
                    drawPx(canvas, ox, oy, px, col, 2, (col == 7 || col == 8) ? p3 : p1);
                }
                break;
            case SANTA_HAT:
                drawPx(canvas, ox, oy, px, 7, 0, p1);
                drawPx(canvas, ox, oy, px, 8, 0, p1);
                drawPx(canvas, ox, oy, px, 10, 0, p2);
                for (int col = 5; col <= 9; col++) {
                    drawPx(canvas, ox, oy, px, col, 1, p1);
                }
                drawPx(canvas, ox, oy, px, 10, 1, p2);
                for (int col = 4; col <= 11; col++) {
                    drawPx(canvas, ox, oy, px, col, 2, p2);
                }
                break;
            case FORTUNE_HAT:
                for (int col = 5; col <= 10; col++) {
                    drawPx(canvas, ox, oy, px, col, 0, p1);
                    drawPx(canvas, ox, oy, px, col, 1, p1);
                    drawPx(canvas, ox, oy, px, col, 2, p1);
                }
                drawPx(canvas, ox, oy, px, 7, 1, p2);
                drawPx(canvas, ox, oy, px, 8, 1, p2);
                drawPx(canvas, ox, oy, px, 7, 0, p2);
                break;
            case SUNGLASSES:
            case NONE:
            default:
                break;
        }

        switch (c.neckStyle) {
            case SCARF:
                for (int col = 3; col <= 12; col++) {
                    drawPx(canvas, ox, oy, px, col, 9, p1);
                }
                drawPx(canvas, ox, oy, px, 4, 10, p1);
                drawPx(canvas, ox, oy, px, 5, 10, p2);
                drawPx(canvas, ox, oy, px, 4, 11, p1);
                break;
            case BELL:
                for (int col = 4; col <= 11; col++) {
                    drawPx(canvas, ox, oy, px, col, 9, p1);
                }
                drawPx(canvas, ox, oy, px, 7, 10, COL_GOLD);
                drawPx(canvas, ox, oy, px, 8, 10, COL_GOLD);
                drawPx(canvas, ox, oy, px, 7, 11, COL_CREAM);
                drawPx(canvas, ox, oy, px, 8, 11, COL_GOLD);
                break;
            case BOWTIE:
                drawBowtie(canvas, ox, oy, px, p1, p2);
                break;
            case TIE_MUSTACHE:
                drawPx(canvas, ox, oy, px, 5, 8, p2);
                drawPx(canvas, ox, oy, px, 6, 8, p2);
                drawPx(canvas, ox, oy, px, 9, 8, p2);
                drawPx(canvas, ox, oy, px, 10, 8, p2);
                drawPx(canvas, ox, oy, px, 7, 9, p1);
                drawPx(canvas, ox, oy, px, 8, 9, p1);
                drawPx(canvas, ox, oy, px, 7, 10, p1);
                drawPx(canvas, ox, oy, px, 8, 10, p3);
                drawPx(canvas, ox, oy, px, 7, 11, p1);
                drawPx(canvas, ox, oy, px, 8, 11, p1);
                break;
            case SAILOR:
                for (int col = 3; col <= 12; col++) {
                    drawPx(canvas, ox, oy, px, col, 9, p1);
                }
                drawPx(canvas, ox, oy, px, 7, 10, p2);
                drawPx(canvas, ox, oy, px, 8, 10, p2);
                drawPx(canvas, ox, oy, px, 7, 11, p1);
                drawPx(canvas, ox, oy, px, 8, 11, p1);
                break;
            case EGG_BIB:
                for (int col = 4; col <= 11; col++) {
                    drawPx(canvas, ox, oy, px, col, 9, p1);
                }
                drawPx(canvas, ox, oy, px, 7, 10, p3);
                drawPx(canvas, ox, oy, px, 8, 10, p3);
                drawPx(canvas, ox, oy, px, 7, 11, COL_CREAM);
                drawPx(canvas, ox, oy, px, 8, 11, p2);
                drawPx(canvas, ox, oy, px, 7, 12, p1);
                drawPx(canvas, ox, oy, px, 8, 12, p1);
                break;
            case ROSETTE:
                for (int col = 6; col <= 9; col++) {
                    drawPx(canvas, ox, oy, px, col, 9, p1);
                    drawPx(canvas, ox, oy, px, col, 10, p1);
                }
                drawPx(canvas, ox, oy, px, 7, 9, p2);
                drawPx(canvas, ox, oy, px, 8, 10, p2);
                drawPx(canvas, ox, oy, px, 6, 11, p1);
                drawPx(canvas, ox, oy, px, 9, 11, p1);
                break;
            case COLLAR:
                for (int col = 3; col <= 12; col++) {
                    drawPx(canvas, ox, oy, px, col, 9, (col == 7 || col == 8) ? p2 : p1);
                }
                drawPx(canvas, ox, oy, px, 7, 10, p2);
                drawPx(canvas, ox, oy, px, 8, 10, p2);
                break;
            case NONE:
            default:
                break;
        }
    }

    private void drawSunglasses(Canvas canvas, float ox, float oy, float px, int frame, int lensHint) {
        for (int col = 3; col <= 6; col++) {
            drawPx(canvas, ox, oy, px, col, 5, frame);
            drawPx(canvas, ox, oy, px, col, 6, col == 4 ? lensHint : frame);
        }
        drawPx(canvas, ox, oy, px, 7, 5, frame);
        drawPx(canvas, ox, oy, px, 8, 5, frame);
        for (int col = 9; col <= 12; col++) {
            drawPx(canvas, ox, oy, px, col, 5, frame);
            drawPx(canvas, ox, oy, px, col, 6, col == 10 ? lensHint : frame);
        }
    }

    private void drawFestivalProp(
            Canvas canvas, float ox, float oy, float px, FestivalLogic.Costume c) {
        int p1 = c.primaryColor;
        int p2 = c.secondaryColor;
        int p3 = c.accentColor;

        switch (c.propStyle) {
            case SPRING_ROLL:
                drawPx(canvas, ox, oy, px, 0, 13, p2);
                drawPx(canvas, ox, oy, px, 1, 12, p2);
                drawPx(canvas, ox, oy, px, 2, 12, COL_GOLD);
                drawPx(canvas, ox, oy, px, 1, 13, p1);
                break;
            case KITE_EGG:
                drawPx(canvas, ox, oy, px, 1, 10, p2);
                drawPx(canvas, ox, oy, px, 0, 11, p2);
                drawPx(canvas, ox, oy, px, 2, 11, p1);
                drawPx(canvas, ox, oy, px, 1, 12, p3);
                drawPx(canvas, ox, oy, px, 2, 13, COL_OUTLINE);
                break;
            case QINGTUAN:
                drawPx(canvas, ox, oy, px, 1, 12, p1);
                drawPx(canvas, ox, oy, px, 2, 12, p2);
                drawPx(canvas, ox, oy, px, 1, 13, p1);
                drawPx(canvas, ox, oy, px, 2, 13, p1);
                break;
            case TEA_CUP:
                drawPx(canvas, ox, oy, px, 1, 12, p3);
                drawPx(canvas, ox, oy, px, 2, 12, p3);
                drawPx(canvas, ox, oy, px, 1, 13, p1);
                drawPx(canvas, ox, oy, px, 2, 13, p3);
                drawPx(canvas, ox, oy, px, 1, 14, p2);
                drawPx(canvas, ox, oy, px, 2, 14, p2);
                break;
            case CHERRY_WHEAT:
                drawPx(canvas, ox, oy, px, 1, 10, p1);
                drawPx(canvas, ox, oy, px, 2, 11, p1);
                drawPx(canvas, ox, oy, px, 1, 12, p1);
                drawPx(canvas, ox, oy, px, 2, 13, p2);
                drawPx(canvas, ox, oy, px, 1, 14, p2);
                break;
            case PLUM_CUP:
                drawPx(canvas, ox, oy, px, 1, 12, p2);
                drawPx(canvas, ox, oy, px, 2, 12, COL_CREAM);
                drawPx(canvas, ox, oy, px, 1, 13, p2);
                drawPx(canvas, ox, oy, px, 2, 13, p1);
                break;
            case WATERMELON_FAN:
                drawPx(canvas, ox, oy, px, 1, 11, p1);
                drawPx(canvas, ox, oy, px, 2, 11, p1);
                drawPx(canvas, ox, oy, px, 0, 12, p1);
                drawPx(canvas, ox, oy, px, 1, 12, COL_OUTLINE);
                drawPx(canvas, ox, oy, px, 2, 12, p1);
                drawPx(canvas, ox, oy, px, 0, 13, p2);
                drawPx(canvas, ox, oy, px, 1, 13, p2);
                drawPx(canvas, ox, oy, px, 2, 13, p2);
                break;
            case ICE_DRINK:
                drawPx(canvas, ox, oy, px, 2, 10, p3);
                drawPx(canvas, ox, oy, px, 1, 11, COL_CREAM);
                drawPx(canvas, ox, oy, px, 2, 11, p2);
                drawPx(canvas, ox, oy, px, 1, 12, p2);
                drawPx(canvas, ox, oy, px, 2, 12, p2);
                drawPx(canvas, ox, oy, px, 1, 13, p2);
                drawPx(canvas, ox, oy, px, 2, 13, p2);
                break;
            case PEACH:
                drawPx(canvas, ox, oy, px, 2, 11, COL_GREEN);
                drawPx(canvas, ox, oy, px, 1, 12, p2);
                drawPx(canvas, ox, oy, px, 2, 12, p2);
                drawPx(canvas, ox, oy, px, 1, 13, p2);
                drawPx(canvas, ox, oy, px, 2, 13, p1);
                break;
            case LOTUS_LAMP:
                drawPx(canvas, ox, oy, px, 1, 11, p3);
                drawPx(canvas, ox, oy, px, 0, 12, p2);
                drawPx(canvas, ox, oy, px, 1, 12, p3);
                drawPx(canvas, ox, oy, px, 2, 12, p2);
                drawPx(canvas, ox, oy, px, 1, 13, p1);
                break;
            case DUMPLING:
            case TANGYUAN:
            case LABA_BOWL:
                drawPx(canvas, ox, oy, px, 0, 12, p2);
                drawPx(canvas, ox, oy, px, 1, 12, p3);
                drawPx(canvas, ox, oy, px, 2, 12, p2);
                drawPx(canvas, ox, oy, px, 0, 13, p1);
                drawPx(canvas, ox, oy, px, 1, 13, p1);
                drawPx(canvas, ox, oy, px, 2, 13, p1);
                break;
            case RICE_CAKE:
                drawPx(canvas, ox, oy, px, 1, 11, p2);
                drawPx(canvas, ox, oy, px, 1, 12, p3);
                drawPx(canvas, ox, oy, px, 2, 12, p3);
                drawPx(canvas, ox, oy, px, 1, 13, p1);
                drawPx(canvas, ox, oy, px, 2, 13, p1);
                break;
            case FIRECRACKER:
                drawPx(canvas, ox, oy, px, 1, 10, p2);
                drawPx(canvas, ox, oy, px, 1, 11, p1);
                drawPx(canvas, ox, oy, px, 2, 11, p2);
                drawPx(canvas, ox, oy, px, 1, 12, p2);
                drawPx(canvas, ox, oy, px, 2, 12, p1);
                drawPx(canvas, ox, oy, px, 1, 13, p1);
                drawPx(canvas, ox, oy, px, 2, 14, p2);
                break;
            case INGOT:
                drawPx(canvas, ox, oy, px, 0, 12, p2);
                drawPx(canvas, ox, oy, px, 1, 12, COL_CREAM);
                drawPx(canvas, ox, oy, px, 2, 12, p2);
                drawPx(canvas, ox, oy, px, 0, 13, p2);
                drawPx(canvas, ox, oy, px, 1, 13, p2);
                drawPx(canvas, ox, oy, px, 2, 13, p2);
                break;
            case ZONGZI:
                drawPx(canvas, ox, oy, px, 1, 11, p1);
                drawPx(canvas, ox, oy, px, 1, 12, p1);
                drawPx(canvas, ox, oy, px, 2, 12, p3);
                drawPx(canvas, ox, oy, px, 0, 13, p1);
                drawPx(canvas, ox, oy, px, 1, 13, p1);
                drawPx(canvas, ox, oy, px, 2, 13, p1);
                break;
            case MOONCAKE:
                drawPx(canvas, ox, oy, px, 1, 12, COL_GOLD);
                drawPx(canvas, ox, oy, px, 2, 12, COL_GOLD);
                drawPx(canvas, ox, oy, px, 1, 13, COL_GOLD);
                drawPx(canvas, ox, oy, px, 2, 13, COL_STRIPE);
                break;
            case CAKE:
                drawPx(canvas, ox, oy, px, 1, 11, p3);
                drawPx(canvas, ox, oy, px, 1, 12, p1);
                drawPx(canvas, ox, oy, px, 2, 12, p1);
                drawPx(canvas, ox, oy, px, 1, 13, COL_CREAM);
                drawPx(canvas, ox, oy, px, 2, 13, COL_CREAM);
                break;
            case CANDY_GUA:
                drawPx(canvas, ox, oy, px, 1, 11, p2);
                drawPx(canvas, ox, oy, px, 2, 11, p3);
                drawPx(canvas, ox, oy, px, 1, 12, p3);
                drawPx(canvas, ox, oy, px, 2, 12, p2);
                drawPx(canvas, ox, oy, px, 1, 13, p1);
                break;
            case GIFT_BOX:
                drawPx(canvas, ox, oy, px, 1, 11, p2);
                drawPx(canvas, ox, oy, px, 2, 11, p2);
                drawPx(canvas, ox, oy, px, 1, 12, p1);
                drawPx(canvas, ox, oy, px, 2, 12, p3);
                drawPx(canvas, ox, oy, px, 1, 13, p3);
                drawPx(canvas, ox, oy, px, 2, 13, p1);
                break;
            case FLOWER_POT:
                drawPx(canvas, ox, oy, px, 1, 10, p1);
                drawPx(canvas, ox, oy, px, 2, 11, p3);
                drawPx(canvas, ox, oy, px, 1, 12, p2);
                drawPx(canvas, ox, oy, px, 2, 12, p2);
                drawPx(canvas, ox, oy, px, 1, 13, p2);
                drawPx(canvas, ox, oy, px, 2, 13, p2);
                break;
            case LOLLIPOP:
                drawPx(canvas, ox, oy, px, 1, 10, p3);
                drawPx(canvas, ox, oy, px, 2, 10, p1);
                drawPx(canvas, ox, oy, px, 1, 11, p2);
                drawPx(canvas, ox, oy, px, 2, 11, p3);
                drawPx(canvas, ox, oy, px, 1, 12, COL_CREAM);
                drawPx(canvas, ox, oy, px, 1, 13, COL_CREAM);
                break;
            case BOOK:
                drawPx(canvas, ox, oy, px, 1, 12, p1);
                drawPx(canvas, ox, oy, px, 2, 12, p3);
                drawPx(canvas, ox, oy, px, 1, 13, p1);
                drawPx(canvas, ox, oy, px, 2, 13, p2);
                break;
            case FLAG:
                drawPx(canvas, ox, oy, px, 0, 9, p1);
                drawPx(canvas, ox, oy, px, 1, 9, p1);
                drawPx(canvas, ox, oy, px, 0, 10, p1);
                drawPx(canvas, ox, oy, px, 1, 10, p2);
                drawPx(canvas, ox, oy, px, 2, 9, p3);
                drawPx(canvas, ox, oy, px, 2, 10, p3);
                drawPx(canvas, ox, oy, px, 2, 11, p3);
                drawPx(canvas, ox, oy, px, 2, 12, p3);
                break;
            case PUMPKIN:
                drawPx(canvas, ox, oy, px, 1, 11, COL_GREEN);
                drawPx(canvas, ox, oy, px, 0, 12, p2);
                drawPx(canvas, ox, oy, px, 1, 12, p3);
                drawPx(canvas, ox, oy, px, 2, 12, p2);
                drawPx(canvas, ox, oy, px, 0, 13, p2);
                drawPx(canvas, ox, oy, px, 1, 13, p2);
                drawPx(canvas, ox, oy, px, 2, 13, p2);
                break;
            case NONE:
            default:
                break;
        }
    }

    private void drawFestivalParticles(
            Canvas canvas, float ox, float oy, float px, FestivalLogic.Costume c) {
        int alt = (!staticPreview && (tick % 2 == 1)) ? 1 : 0;
        switch (c.particleStyle) {
            case RAIN:
                drawPx(canvas, ox, oy, px, 0, 2 + alt, COL_SKY_DEW);
                drawPx(canvas, ox, oy, px, 0, 3 + alt, COL_SKY_DEW);
                drawPx(canvas, ox, oy, px, 15, 4 - alt, COL_SKY_DEW);
                drawPx(canvas, ox, oy, px, 15, 5 - alt, COL_SKY_DEW);
                break;
            case SPARK:
                drawPx(canvas, ox, oy, px, alt == 0 ? 1 : 0, 2, COL_GOLD);
                drawPx(canvas, ox, oy, px, 14, alt == 0 ? 2 : 3, COL_GOLD);
                drawPx(canvas, ox, oy, px, 15, alt == 0 ? 5 : 4, c.primaryColor);
                break;
            case PETAL:
                drawPx(canvas, ox, oy, px, 0, 4 + alt, c.secondaryColor);
                drawPx(canvas, ox, oy, px, 15, 2 + alt, c.primaryColor);
                drawPx(canvas, ox, oy, px, 14, 7 - alt, c.accentColor);
                break;
            case SNOW_LIGHT:
                drawPx(canvas, ox, oy, px, 1, 2 + alt, COL_CREAM);
                drawPx(canvas, ox, oy, px, 14, 4 - alt, COL_SKY_DEW);
                drawPx(canvas, ox, oy, px, 15, 8, COL_CREAM);
                break;
            case SNOW_HEAVY:
                drawPx(canvas, ox, oy, px, 0, 1 + alt, COL_CREAM);
                drawPx(canvas, ox, oy, px, 15, 2 - alt, COL_CREAM);
                drawPx(canvas, ox, oy, px, 0, 6 - alt, COL_SKY_DEW);
                drawPx(canvas, ox, oy, px, 15, 7 + alt, COL_CREAM);
                drawPx(canvas, ox, oy, px, 1, 9 + alt, COL_CREAM);
                break;
            case HEART:
                drawPx(canvas, ox, oy, px, 1, 2 - alt, COL_HEART);
                drawPx(canvas, ox, oy, px, 14, 2 + alt, COL_PINK);
                break;
            case STEAM:
                drawPx(canvas, ox, oy, px, 1, 9 - alt, COL_CREAM);
                drawPx(canvas, ox, oy, px, 2, 10 - alt, COL_CREAM);
                drawPx(canvas, ox, oy, px, 14, 6 - alt, c.secondaryColor);
                break;
            case MOON_STAR:
                drawPx(canvas, ox, oy, px, 1, 1, COL_GOLD);
                drawPx(canvas, ox, oy, px, 0, 2, COL_GOLD);
                drawPx(canvas, ox, oy, px, 1, 3, COL_GOLD);
                drawPx(canvas, ox, oy, px, 14, 2 + alt, COL_GOLD);
                drawPx(canvas, ox, oy, px, 15, 5 - alt, COL_CREAM);
                break;
            case DEW:
                drawPx(canvas, ox, oy, px, 1, 4 + alt, COL_SKY_DEW);
                drawPx(canvas, ox, oy, px, 14, 3 - alt, COL_SKY_DEW);
                break;
            case CONFETTI:
                drawPx(canvas, ox, oy, px, 0, 2 + alt, c.primaryColor);
                drawPx(canvas, ox, oy, px, 1, 5 - alt, c.secondaryColor);
                drawPx(canvas, ox, oy, px, 14, 2 + alt, c.accentColor);
                drawPx(canvas, ox, oy, px, 15, 6 - alt, COL_GOLD);
                break;
            case SPOOKY:
                drawPx(canvas, ox, oy, px, 1, 2 + alt, COL_PURPLE);
                drawPx(canvas, ox, oy, px, 14, 3 - alt, COL_GOLD);
                drawPx(canvas, ox, oy, px, 15, 6, c.secondaryColor);
                break;
            case GOLD_STAR:
                drawPx(canvas, ox, oy, px, 1, 2 - alt, COL_GOLD);
                drawPx(canvas, ox, oy, px, 14, 3 + alt, COL_GOLD);
                break;
            case NONE:
            default:
                break;
        }
    }

    // ==================== Lv.1 ~ Lv.10 成长造型绘制器 ====================

    private void drawStageAccessories(Canvas canvas, float ox, float oy, float px) {
        switch (stageLevel) {
            case 2:
                for (int c = 4; c <= 11; c++) {
                    drawPx(canvas, ox, oy, px, c, 9, COL_SCARF);
                }
                drawPx(canvas, ox, oy, px, 7, 10, COL_GOLD);
                drawPx(canvas, ox, oy, px, 8, 10, COL_GOLD);
                drawPx(canvas, ox, oy, px, 7, 11, COL_CREAM);
                drawPx(canvas, ox, oy, px, 8, 11, COL_GOLD);
                break;
            case 3:
                for (int c = 3; c <= 12; c++) {
                    drawPx(canvas, ox, oy, px, c, 9, COL_SCARF);
                }
                drawPx(canvas, ox, oy, px, 4, 10, COL_SCARF);
                drawPx(canvas, ox, oy, px, 5, 10, COL_SCARF);
                drawPx(canvas, ox, oy, px, 4, 11, COL_SCARF);
                break;
            case 4:
                for (int c = 5; c <= 9; c++) {
                    drawPx(canvas, ox, oy, px, c, 0, COL_BERET);
                }
                for (int c = 4; c <= 10; c++) {
                    drawPx(canvas, ox, oy, px, c, 1, COL_BERET);
                }
                for (int c = 5; c <= 9; c++) {
                    drawPx(canvas, ox, oy, px, c, 2, COL_BERET);
                }
                drawPx(canvas, ox, oy, px, 10, 1, COL_GOLD);
                drawPx(canvas, ox, oy, px, 7, 9, COL_CREAM);
                drawPx(canvas, ox, oy, px, 8, 9, COL_CREAM);
                drawPx(canvas, ox, oy, px, 6, 9, COL_BERET);
                drawPx(canvas, ox, oy, px, 9, 9, COL_BERET);
                break;
            case 5:
                drawGlasses(canvas, ox, oy, px);
                drawBowtie(canvas, ox, oy, px, COL_GREEN, COL_CREAM);
                break;
            case 6:
                drawGlasses(canvas, ox, oy, px);
                drawBowtie(canvas, ox, oy, px, COL_GREEN, COL_GOLD);
                drawMoneyBag(canvas, ox, oy, px, 1, 13, COL_GREEN, COL_GOLD);
                drawPx(canvas, ox, oy, px, 12, 13, COL_OUTLINE);
                drawPx(canvas, ox, oy, px, 13, 13, COL_GOLD);
                drawPx(canvas, ox, oy, px, 12, 14, COL_GOLD);
                drawPx(canvas, ox, oy, px, 13, 14, COL_OUTLINE);
                break;
            case 7:
                for (int c = 3; c <= 12; c++) {
                    drawPx(canvas, ox, oy, px, c, 9, (c == 7 || c == 8) ? COL_GOLD : COL_SCARF);
                }
                drawPx(canvas, ox, oy, px, 7, 2, COL_GOLD);
                drawPx(canvas, ox, oy, px, 8, 2, COL_GOLD);
                break;
            case 8:
                for (int c = 5; c <= 10; c++) {
                    drawPx(canvas, ox, oy, px, c, 0, COL_HAT);
                    drawPx(canvas, ox, oy, px, c, 1, COL_SCARF);
                }
                for (int c = 3; c <= 12; c++) {
                    drawPx(canvas, ox, oy, px, c, 2, COL_HAT);
                }
                drawBowtie(canvas, ox, oy, px, COL_HAT, COL_GOLD);
                drawPx(canvas, ox, oy, px, 2, 12, COL_GOLD);
                drawPx(canvas, ox, oy, px, 2, 13, COL_HAT);
                drawPx(canvas, ox, oy, px, 2, 14, COL_GOLD);
                break;
            case 9:
                drawCrown(canvas, ox, oy, px, COL_SCARF);
                for (int c = 3; c <= 12; c++) {
                    drawPx(canvas, ox, oy, px, c, 9, (c == 7 || c == 8) ? COL_GOLD : COL_SCARF);
                }
                drawSparkles(canvas, ox, oy, px, COL_GOLD, false);
                break;
            case 10:
                drawCrown(canvas, ox, oy, px, COL_PURPLE);
                for (int c = 3; c <= 12; c++) {
                    drawPx(canvas, ox, oy, px, c, 9, (c == 7 || c == 8) ? COL_GOLD : COL_PURPLE);
                }
                drawPx(canvas, ox, oy, px, 7, 11, COL_GOLD);
                drawPx(canvas, ox, oy, px, 8, 11, COL_GOLD);
                drawPx(canvas, ox, oy, px, 7, 12, COL_GOLD);
                drawPx(canvas, ox, oy, px, 8, 12, COL_CREAM);
                drawSparkles(canvas, ox, oy, px, COL_GOLD, true);
                break;
            default:
                break;
        }
    }

    private void drawGlasses(Canvas canvas, float ox, float oy, float px) {
        drawPx(canvas, ox, oy, px, 3, 5, COL_GOLD);
        drawPx(canvas, ox, oy, px, 4, 5, COL_GOLD);
        drawPx(canvas, ox, oy, px, 6, 5, COL_GOLD);
        drawPx(canvas, ox, oy, px, 7, 5, COL_GOLD);
        drawPx(canvas, ox, oy, px, 8, 5, COL_GOLD);
        drawPx(canvas, ox, oy, px, 9, 5, COL_GOLD);
        drawPx(canvas, ox, oy, px, 11, 5, COL_GOLD);
        drawPx(canvas, ox, oy, px, 12, 5, COL_GOLD);
    }

    private void drawBowtie(Canvas canvas, float ox, float oy, float px, int wingCol, int knotCol) {
        drawPx(canvas, ox, oy, px, 6, 9, wingCol);
        drawPx(canvas, ox, oy, px, 9, 9, wingCol);
        drawPx(canvas, ox, oy, px, 7, 9, knotCol);
        drawPx(canvas, ox, oy, px, 8, 9, knotCol);
        drawPx(canvas, ox, oy, px, 7, 10, wingCol);
        drawPx(canvas, ox, oy, px, 8, 10, wingCol);
    }

    private void drawMoneyBag(Canvas canvas, float ox, float oy, float px, int x, int y, int bodyCol, int coinCol) {
        drawPx(canvas, ox, oy, px, x, y, bodyCol);
        drawPx(canvas, ox, oy, px, x + 1, y, bodyCol);
        drawPx(canvas, ox, oy, px, x, y + 1, coinCol);
        drawPx(canvas, ox, oy, px, x + 1, y + 1, bodyCol);
    }

    private void drawCape(Canvas canvas, float ox, float oy, float px, int mainCol, int trimCol) {
        for (int r = 10; r <= 14; r++) {
            drawPx(canvas, ox, oy, px, 1, r, r == 14 ? trimCol : mainCol);
            drawPx(canvas, ox, oy, px, 2, r, mainCol);
            drawPx(canvas, ox, oy, px, 13, r, r == 14 ? trimCol : mainCol);
        }
    }

    private void drawCrown(Canvas canvas, float ox, float oy, float px, int gemCol) {
        drawPx(canvas, ox, oy, px, 5, 0, COL_GOLD);
        drawPx(canvas, ox, oy, px, 7, 0, COL_GOLD);
        drawPx(canvas, ox, oy, px, 8, 0, COL_GOLD);
        drawPx(canvas, ox, oy, px, 10, 0, COL_GOLD);
        for (int c = 5; c <= 10; c++) {
            drawPx(canvas, ox, oy, px, c, 1, COL_GOLD);
        }
        drawPx(canvas, ox, oy, px, 7, 1, gemCol);
        drawPx(canvas, ox, oy, px, 8, 1, gemCol);
    }

    private void drawSparkles(Canvas canvas, float ox, float oy, float px, int col, boolean extra) {
        boolean alt = !staticPreview && (tick % 2 == 1);
        drawPx(canvas, ox, oy, px, alt ? 2 : 1, alt ? 0 : 1, col);
        drawPx(canvas, ox, oy, px, alt ? 13 : 14, alt ? 1 : 2, col);
        if (extra) {
            drawPx(canvas, ox, oy, px, 0, alt ? 6 : 7, COL_PURPLE);
            drawPx(canvas, ox, oy, px, 15, alt ? 5 : 6, COL_PURPLE);
            drawPx(canvas, ox, oy, px, 0, alt ? 11 : 10, col);
        }
    }

    private void drawEyesAndEffects(
            Canvas canvas, float ox, float oy, float px, PetLogic.Mood activeMood) {
        switch (activeMood) {
            case ECSTATIC:
                drawPx(canvas, ox, oy, px, 4, 6, COL_OUTLINE);
                drawPx(canvas, ox, oy, px, 5, 5, COL_OUTLINE);
                drawPx(canvas, ox, oy, px, 6, 6, COL_OUTLINE);
                drawPx(canvas, ox, oy, px, 9, 6, COL_OUTLINE);
                drawPx(canvas, ox, oy, px, 10, 5, COL_OUTLINE);
                drawPx(canvas, ox, oy, px, 11, 6, COL_OUTLINE);
                break;
            case SLEEPY:
                drawPx(canvas, ox, oy, px, 4, 6, COL_OUTLINE);
                drawPx(canvas, ox, oy, px, 5, 6, COL_OUTLINE);
                drawPx(canvas, ox, oy, px, 10, 6, COL_OUTLINE);
                drawPx(canvas, ox, oy, px, 11, 6, COL_OUTLINE);
                if (!staticPreview) {
                    int zy = (tick % 2 == 0) ? 1 : 0;
                    drawPx(canvas, ox, oy, px, 13, zy, COL_BLUE);
                    drawPx(canvas, ox, oy, px, 14, zy, COL_BLUE);
                    drawPx(canvas, ox, oy, px, 13, zy + 1, COL_BLUE);
                    drawPx(canvas, ox, oy, px, 14, zy + 2, COL_BLUE);
                }
                break;
            case NERVOUS:
                drawPx(canvas, ox, oy, px, 4, 5, COL_OUTLINE);
                drawPx(canvas, ox, oy, px, 5, 5, COL_CREAM);
                drawPx(canvas, ox, oy, px, 4, 6, COL_OUTLINE);
                drawPx(canvas, ox, oy, px, 5, 6, COL_OUTLINE);

                drawPx(canvas, ox, oy, px, 10, 5, COL_OUTLINE);
                drawPx(canvas, ox, oy, px, 11, 5, COL_CREAM);
                drawPx(canvas, ox, oy, px, 10, 6, COL_OUTLINE);
                drawPx(canvas, ox, oy, px, 11, 6, COL_OUTLINE);

                if (!staticPreview) {
                    int sy = (tick % 2 == 0) ? 4 : 5;
                    drawPx(canvas, ox, oy, px, 13, sy, COL_BLUE);
                    drawPx(canvas, ox, oy, px, 13, sy + 1, COL_BLUE);
                }
                break;
            case DIZZY:
                drawPx(canvas, ox, oy, px, 4, 5, COL_OUTLINE);
                drawPx(canvas, ox, oy, px, 5, 5, COL_CREAM);
                drawPx(canvas, ox, oy, px, 4, 6, COL_CREAM);
                drawPx(canvas, ox, oy, px, 5, 6, COL_OUTLINE);

                drawPx(canvas, ox, oy, px, 10, 5, COL_CREAM);
                drawPx(canvas, ox, oy, px, 11, 5, COL_OUTLINE);
                drawPx(canvas, ox, oy, px, 10, 6, COL_OUTLINE);
                drawPx(canvas, ox, oy, px, 11, 6, COL_CREAM);

                if (!compactMode && !staticPreview) {
                    drawPx(canvas, ox, oy, px, (tick % 2 == 0) ? 6 : 7, 0, COL_SCARF);
                    drawPx(canvas, ox, oy, px, (tick % 2 == 0) ? 9 : 8, 0, COL_SCARF);
                }
                break;
            case HAPPY:
            default:
                boolean blink = (!staticPreview && tick == 7);
                if (blink) {
                    drawPx(canvas, ox, oy, px, 4, 6, COL_OUTLINE);
                    drawPx(canvas, ox, oy, px, 5, 6, COL_OUTLINE);
                    drawPx(canvas, ox, oy, px, 10, 6, COL_OUTLINE);
                    drawPx(canvas, ox, oy, px, 11, 6, COL_OUTLINE);
                } else {
                    drawPx(canvas, ox, oy, px, 5, 5, COL_OUTLINE);
                    drawPx(canvas, ox, oy, px, 5, 6, COL_OUTLINE);
                    drawPx(canvas, ox, oy, px, 10, 5, COL_OUTLINE);
                    drawPx(canvas, ox, oy, px, 10, 6, COL_OUTLINE);
                }
                break;
        }
    }

    private void drawHeart(Canvas canvas, float ox, float oy, float px, int x, int y) {
        drawPx(canvas, ox, oy, px, x, y, COL_HEART);
        drawPx(canvas, ox, oy, px, x + 2, y, COL_HEART);
        drawPx(canvas, ox, oy, px, x, y + 1, COL_HEART);
        drawPx(canvas, ox, oy, px, x + 1, y + 1, COL_HEART);
        drawPx(canvas, ox, oy, px, x + 2, y + 1, COL_HEART);
        drawPx(canvas, ox, oy, px, x + 1, y + 2, COL_HEART);
    }

    private void drawPx(Canvas canvas, float ox, float oy, float px, int col, int row, int color) {
        if (col < 0 || col >= 16 || row < 0 || row >= 16) {
            return;
        }
        pixelPaint.setColor(color);
        float left = ox + col * px;
        float top = oy + row * px;
        canvas.drawRect(left, top, left + px + 0.5f, top + px + 0.5f, pixelPaint);
    }

    private void drawTail(Canvas canvas, float ox, float oy, float px) {
        int alt = (!staticPreview && tick % 2 == 1) ? 1 : 0;
        int mainCol = colorForChar('O', species);
        int stripeCol = colorForChar('D', species);
        int creamCol = colorForChar('W', species);
        switch (species) {
            case SHIBA:
                drawPx(canvas, ox, oy, px, 14, 12 - alt, COL_OUTLINE);
                drawPx(canvas, ox, oy, px, 15, 11 - alt, mainCol);
                drawPx(canvas, ox, oy, px, 14, 10 - alt, creamCol);
                drawPx(canvas, ox, oy, px, 15, 12 - alt, COL_OUTLINE);
                break;
            case RABBIT:
                drawPx(canvas, ox, oy, px, 14, 12 - alt, creamCol);
                drawPx(canvas, ox, oy, px, 15, 12 - alt, stripeCol);
                drawPx(canvas, ox, oy, px, 14, 13 - alt, creamCol);
                drawPx(canvas, ox, oy, px, 15, 13 - alt, COL_OUTLINE);
                break;
            case HAMSTER:
                drawPx(canvas, ox, oy, px, 14, 13 - alt, creamCol);
                drawPx(canvas, ox, oy, px, 15, 13 - alt, COL_OUTLINE);
                break;
            case RED_PANDA:
                drawPx(canvas, ox, oy, px, 14, 13, mainCol);
                drawPx(canvas, ox, oy, px, 15, 12, creamCol);
                drawPx(canvas, ox, oy, px, 14, 11 - alt, mainCol);
                drawPx(canvas, ox, oy, px, 15, 10 - alt, creamCol);
                drawPx(canvas, ox, oy, px, 14, 9 - alt, stripeCol);
                drawPx(canvas, ox, oy, px, 15, 9 - alt, COL_OUTLINE);
                break;
            case CAT:
            default:
                if (alt == 0) {
                    drawPx(canvas, ox, oy, px, 14, 12, COL_OUTLINE);
                    drawPx(canvas, ox, oy, px, 15, 11, COL_OUTLINE);
                    drawPx(canvas, ox, oy, px, 15, 12, mainCol);
                    drawPx(canvas, ox, oy, px, 14, 13, mainCol);
                    drawPx(canvas, ox, oy, px, 15, 13, COL_OUTLINE);
                } else {
                    drawPx(canvas, ox, oy, px, 14, 11, COL_OUTLINE);
                    drawPx(canvas, ox, oy, px, 14, 10, COL_OUTLINE);
                    drawPx(canvas, ox, oy, px, 15, 10, mainCol);
                    drawPx(canvas, ox, oy, px, 15, 9, COL_OUTLINE);
                    drawPx(canvas, ox, oy, px, 15, 11, COL_OUTLINE);
                }
                break;
        }
    }

    private static String[] gridForSpecies(PetLogic.Species sp) {
        switch (sp) {
            case SHIBA:
                return SHIBA_GRID;
            case RABBIT:
                return RABBIT_GRID;
            case HAMSTER:
                return HAMSTER_GRID;
            case RED_PANDA:
                return RED_PANDA_GRID;
            case CAT:
            default:
                return CAT_GRID;
        }
    }

    private static int colorForChar(char ch, PetLogic.Species sp) {
        switch (ch) {
            case 'K':
                return COL_OUTLINE;
            case 'O':
                switch (sp) {
                    case SHIBA:
                        return 0xFFE2A453;
                    case RABBIT:
                        return 0xFFF6F1EA;
                    case HAMSTER:
                        return 0xFFE6B27A;
                    case RED_PANDA:
                        return 0xFFB84A2C;
                    case CAT:
                    default:
                        return COL_FUR;
                }
            case 'D':
                switch (sp) {
                    case SHIBA:
                        return 0xFFC67F34;
                    case RABBIT:
                        return 0xFFD9CFC4;
                    case HAMSTER:
                        return 0xFFC6894D;
                    case RED_PANDA:
                        return 0xFF3E2822;
                    case CAT:
                    default:
                        return COL_STRIPE;
                }
            case 'W':
                return (sp == PetLogic.Species.SHIBA || sp == PetLogic.Species.RED_PANDA)
                        ? 0xFFFFF7EC
                        : COL_CREAM;
            case 'P':
                return COL_PINK;
            default:
                return 0;
        }
    }
}

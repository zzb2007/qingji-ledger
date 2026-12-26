package cn.qingji.ledger;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;

/**
 * 纯原生 Canvas 绘制的交互式统计图表视图：环形占比图与堆叠双色趋势柱状图。
 */
public final class ChartViews {

    private static final int INK = Color.rgb(47, 43, 39);
    private static final int MUTED = Color.rgb(118, 110, 102);
    private static final int LINE = Color.rgb(235, 229, 222);

    private ChartViews() {
    }

    private static String money(long cents) {
        DecimalFormat df = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.US));
        return df.format(BigDecimal.valueOf(cents, 2));
    }

    private static String compactYuan(long cents) {
        double yuan = cents / 100.0;
        if (yuan == 0.0) {
            return "0";
        }
        if (yuan >= 10000.0) {
            return String.format(Locale.US, "%.1fw", yuan / 10000.0).replace(".0w", "w");
        }
        if (yuan >= 1000.0) {
            return String.format(Locale.US, "%.1fk", yuan / 1000.0).replace(".0k", "k");
        }
        if (Math.abs(yuan - Math.rint(yuan)) < 1e-6) {
            return Long.toString(Math.round(yuan));
        }
        return String.format(Locale.US, "%.1f", yuan);
    }

    /**
     * 环形占比图：支持扇区点击高亮与中心摘要显示。
     */
    public static final class DonutChartView extends View {
        private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint centerLabelPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint centerAmountPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint centerSubPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final RectF arcBounds = new RectF();

        private List<ChartLogic.DonutSlice> slices = Collections.emptyList();
        private long totalCents = 0L;
        private int totalCount = 0;
        private int selectedIndex = -1;
        private IntConsumer onSliceSelected;

        private float downX;
        private float downY;
        private final int touchSlop;

        public DonutChartView(Context context) {
            super(context);
            touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
            arcPaint.setStyle(Paint.Style.STROKE);
            arcPaint.setStrokeCap(Paint.Cap.BUTT);

            centerLabelPaint.setTextAlign(Paint.Align.CENTER);
            centerLabelPaint.setColor(MUTED);
            centerLabelPaint.setTextSize(sp(12f));

            centerAmountPaint.setTextAlign(Paint.Align.CENTER);
            centerAmountPaint.setColor(INK);
            centerAmountPaint.setTextSize(sp(19f));
            centerAmountPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            centerAmountPaint.setFontFeatureSettings("tnum");

            centerSubPaint.setTextAlign(Paint.Align.CENTER);
            centerSubPaint.setColor(MUTED);
            centerSubPaint.setTextSize(sp(11f));
        }

        public void setData(
                List<ChartLogic.DonutSlice> slices,
                long totalCents,
                int totalCount,
                int selectedIndex) {
            this.slices = slices == null ? Collections.emptyList() : slices;
            this.totalCents = totalCents;
            this.totalCount = totalCount;
            this.selectedIndex = (selectedIndex >= 0 && selectedIndex < this.slices.size())
                    ? selectedIndex
                    : -1;
            invalidate();
        }

        public void setOnSliceSelectedListener(IntConsumer listener) {
            this.onSliceSelected = listener;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0f || h <= 0f) {
                return;
            }
            float cx = w * 0.5f;
            float cy = h * 0.5f;
            float ringWidth = dp(26f);
            float extraPop = dp(4f);
            float baseRadius = Math.min(w, h) * 0.5f - ringWidth * 0.5f - extraPop - dp(4f);
            if (baseRadius <= ringWidth * 0.6f) {
                return;
            }

            if (slices.isEmpty() || totalCents <= 0L) {
                arcPaint.setColor(LINE);
                arcPaint.setAlpha(255);
                arcPaint.setStrokeWidth(ringWidth);
                arcBounds.set(cx - baseRadius, cy - baseRadius, cx + baseRadius, cy + baseRadius);
                canvas.drawArc(arcBounds, 0f, 360f, false, arcPaint);

                canvas.drawText("暂无支出", cx, cy - dp(2f), centerAmountPaint);
                canvas.drawText("记一笔即可生成占比图", cx, cy + dp(18f), centerSubPaint);
                return;
            }

            float gapDeg = slices.size() > 1 ? 2.2f : 0f;
            float startAngle = -90f;
            for (int i = 0; i < slices.size(); i++) {
                ChartLogic.DonutSlice s = slices.get(i);
                float sweep = (float) (360.0 * s.cents / totalCents);
                float drawSweep = Math.max(2f, sweep - gapDeg);
                boolean isSel = (i == selectedIndex);
                float r = isSel ? baseRadius + extraPop : baseRadius;

                arcPaint.setColor(s.color);
                arcPaint.setAlpha((selectedIndex == -1 || isSel) ? 255 : 105);
                arcPaint.setStrokeWidth(isSel ? ringWidth + dp(3f) : ringWidth);
                arcBounds.set(cx - r, cy - r, cx + r, cy + r);
                canvas.drawArc(arcBounds, startAngle + gapDeg * 0.5f, drawSweep, false, arcPaint);

                startAngle += sweep;
            }

            // 中心文案
            String labelText;
            String amountText;
            String subText;
            if (selectedIndex >= 0 && selectedIndex < slices.size()) {
                ChartLogic.DonutSlice sel = slices.get(selectedIndex);
                labelText = sel.label;
                amountText = "¥ " + money(sel.cents);
                subText = sel.percent + "% · " + sel.count + " 笔";
            } else {
                labelText = "总支出";
                amountText = "¥ " + money(totalCents);
                subText = totalCount + " 笔账单";
            }

            float maxCenterWidth = (baseRadius - ringWidth * 0.5f) * 1.65f;
            String ellipAmount = TextUtils.ellipsize(
                    amountText, centerAmountPaint, maxCenterWidth, TextUtils.TruncateAt.END).toString();
            String ellipLabel = TextUtils.ellipsize(
                    labelText, centerLabelPaint, maxCenterWidth, TextUtils.TruncateAt.END).toString();
            String ellipSub = TextUtils.ellipsize(
                    subText, centerSubPaint, maxCenterWidth, TextUtils.TruncateAt.END).toString();

            canvas.drawText(ellipLabel, cx, cy - dp(16f), centerLabelPaint);
            canvas.drawText(ellipAmount, cx, cy + dp(6f), centerAmountPaint);
            canvas.drawText(ellipSub, cx, cy + dp(24f), centerSubPaint);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (slices.isEmpty() || totalCents <= 0L) {
                return super.onTouchEvent(event);
            }
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                downX = event.getX();
                downY = event.getY();
                return true;
            }
            if (action == MotionEvent.ACTION_UP) {
                float dx = event.getX() - downX;
                float dy = event.getY() - downY;
                if (dx * dx + dy * dy <= touchSlop * touchSlop) {
                    handleTap(event.getX(), event.getY());
                }
                return true;
            }
            return super.onTouchEvent(event);
        }

        private void handleTap(float x, float y) {
            float cx = getWidth() * 0.5f;
            float cy = getHeight() * 0.5f;
            float ringWidth = dp(26f);
            float extraPop = dp(4f);
            float baseRadius = Math.min(getWidth(), getHeight()) * 0.5f - ringWidth * 0.5f - extraPop - dp(4f);
            float dist = (float) Math.hypot(x - cx, y - cy);

            float innerBound = baseRadius - ringWidth * 0.7f;
            float outerBound = baseRadius + ringWidth * 0.7f + extraPop + dp(6f);

            int hitIndex = -1;
            if (dist >= innerBound && dist <= outerBound) {
                double deg = Math.toDegrees(Math.atan2(y - cy, x - cx));
                deg = (deg + 90.0 + 360.0) % 360.0; // 从顶部 -90° 起算
                double acc = 0.0;
                for (int i = 0; i < slices.size(); i++) {
                    double sweep = 360.0 * slices.get(i).cents / totalCents;
                    if (deg >= acc && deg <= acc + sweep) {
                        hitIndex = i;
                        break;
                    }
                    acc += sweep;
                }
            }
            int next = (hitIndex == selectedIndex) ? -1 : hitIndex;
            if (onSliceSelected != null) {
                onSliceSelected.accept(next);
            }
        }

        private float dp(float v) {
            return v * getResources().getDisplayMetrics().density;
        }

        private float sp(float v) {
            return v * getResources().getDisplayMetrics().scaledDensity;
        }
    }

    /**
     * 支出趋势堆叠双色柱状图：下段必要（绿）+ 上段非必要（赤陶）。
     */
    public static final class TrendBarChartView extends View {
        private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint necessaryPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint unnecessaryPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint highlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint axisPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint xLabelPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final RectF barRect = new RectF();

        private List<ChartLogic.TrendBucket> buckets = Collections.emptyList();
        private long maxCents = 0L;
        private boolean dailyMode = true;
        private int selectedIndex = -1;
        private IntConsumer onBarSelected;

        private float downX;
        private float downY;
        private final int touchSlop;

        public TrendBarChartView(Context context) {
            super(context);
            touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();

            gridPaint.setColor(LINE);
            gridPaint.setStrokeWidth(dp(1f));
            gridPaint.setStyle(Paint.Style.STROKE);
            gridPaint.setPathEffect(new DashPathEffect(new float[]{dp(4f), dp(4f)}, 0f));

            necessaryPaint.setColor(ChartLogic.NECESSARY_COLOR);
            necessaryPaint.setStyle(Paint.Style.FILL);

            unnecessaryPaint.setColor(ChartLogic.UNNECESSARY_COLOR);
            unnecessaryPaint.setStyle(Paint.Style.FILL);

            highlightPaint.setColor(0x14B5492B);
            highlightPaint.setStyle(Paint.Style.FILL);

            axisPaint.setColor(MUTED);
            axisPaint.setTextSize(sp(10f));
            axisPaint.setTextAlign(Paint.Align.RIGHT);
            axisPaint.setFontFeatureSettings("tnum");

            xLabelPaint.setColor(MUTED);
            xLabelPaint.setTextSize(sp(10f));
            xLabelPaint.setTextAlign(Paint.Align.CENTER);
            xLabelPaint.setFontFeatureSettings("tnum");
        }

        public void setData(
                List<ChartLogic.TrendBucket> buckets,
                long maxCents,
                boolean dailyMode,
                int selectedIndex) {
            this.buckets = buckets == null ? Collections.emptyList() : buckets;
            this.maxCents = maxCents;
            this.dailyMode = dailyMode;
            this.selectedIndex = (selectedIndex >= 0 && selectedIndex < this.buckets.size())
                    ? selectedIndex
                    : -1;
            requestLayout();
            invalidate();
        }

        public void setOnBarSelectedListener(IntConsumer listener) {
            this.onBarSelected = listener;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int measuredWidth = MeasureSpec.getSize(widthMeasureSpec);
            int measuredHeight = MeasureSpec.getSize(heightMeasureSpec);
            if (!dailyMode && !buckets.isEmpty()) {
                int minWidth = Math.round(dp(44f) + buckets.size() * dp(46f));
                measuredWidth = Math.max(measuredWidth, minWidth);
            }
            setMeasuredDimension(measuredWidth, measuredHeight);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0f || h <= 0f) {
                return;
            }

            float leftPad = dp(42f);
            float rightPad = dp(8f);
            float topPad = dp(12f);
            float bottomPad = dp(26f);
            float plotW = w - leftPad - rightPad;
            float plotH = h - topPad - bottomPad;
            if (plotW <= 0f || plotH <= 0f) {
                return;
            }

            long niceMax = computeNiceMaxCents(maxCents);
            // 绘制 3 条基准网格线（0%、50%、100%）
            for (int step = 0; step <= 2; step++) {
                float ratio = step * 0.5f;
                float y = topPad + plotH * (1f - ratio);
                if (step == 0) {
                    gridPaint.setPathEffect(null);
                } else {
                    gridPaint.setPathEffect(new DashPathEffect(new float[]{dp(4f), dp(4f)}, 0f));
                }
                canvas.drawLine(leftPad, y, w - rightPad, y, gridPaint);
                long tickCents = Math.round(niceMax * ratio);
                canvas.drawText(compactYuan(tickCents), leftPad - dp(6f), y + dp(3.5f), axisPaint);
            }

            if (buckets.isEmpty()) {
                return;
            }

            int n = buckets.size();
            float slotW = plotW / n;
            float barW = dailyMode
                    ? Math.max(dp(3.5f), Math.min(dp(10f), slotW * 0.62f))
                    : Math.max(dp(12f), Math.min(dp(24f), slotW * 0.56f));
            float radius = Math.min(dp(3f), barW * 0.4f);
            float gap = dp(1.5f);
            float baseY = topPad + plotH;

            for (int i = 0; i < n; i++) {
                ChartLogic.TrendBucket b = buckets.get(i);
                float cx = leftPad + slotW * (i + 0.5f);
                boolean isSel = (i == selectedIndex);

                if (isSel) {
                    float hlHalf = Math.max(barW * 0.9f, slotW * 0.45f);
                    barRect.set(cx - hlHalf, topPad, cx + hlHalf, baseY);
                    canvas.drawRoundRect(barRect, dp(6f), dp(6f), highlightPaint);
                }

                int alpha = (selectedIndex == -1 || isSel) ? 255 : 130;
                necessaryPaint.setAlpha(alpha);
                unnecessaryPaint.setAlpha(alpha);

                if (b.totalCents > 0L && niceMax > 0L) {
                    float totalH = Math.max(dp(3f), (float) ((double) b.totalCents / niceMax * plotH));
                    float necH = (b.necessaryCents > 0L)
                            ? (float) ((double) b.necessaryCents / b.totalCents * totalH)
                            : 0f;
                    float unnecH = totalH - necH;

                    if (b.necessaryCents > 0L && necH < dp(2f)) {
                        necH = dp(2f);
                        unnecH = Math.max(0f, totalH - necH);
                    }
                    if (b.unnecessaryCents > 0L && unnecH < dp(2f)) {
                        unnecH = dp(2f);
                        necH = Math.max(0f, totalH - unnecH);
                    }

                    float left = cx - barW * 0.5f;
                    float right = cx + barW * 0.5f;

                    if (necH > 0f && unnecH > 0f && totalH > gap + dp(4f)) {
                        barRect.set(left, baseY - necH, right, baseY);
                        canvas.drawRoundRect(barRect, radius * 0.5f, radius * 0.5f, necessaryPaint);

                        float unnecBottom = baseY - necH - gap;
                        float unnecTop = Math.max(topPad, unnecBottom - unnecH);
                        barRect.set(left, unnecTop, right, unnecBottom);
                        canvas.drawRoundRect(barRect, radius, radius, unnecessaryPaint);
                    } else if (necH > 0f) {
                        barRect.set(left, baseY - necH, right, baseY);
                        canvas.drawRoundRect(barRect, radius, radius, necessaryPaint);
                    } else if (unnecH > 0f) {
                        barRect.set(left, baseY - unnecH, right, baseY);
                        canvas.drawRoundRect(barRect, radius, radius, unnecessaryPaint);
                    }
                }

                if (shouldDrawXLabel(i, n, isSel)) {
                    xLabelPaint.setColor(isSel ? INK : MUTED);
                    xLabelPaint.setTypeface(isSel
                            ? Typeface.create("sans-serif-medium", Typeface.NORMAL)
                            : Typeface.DEFAULT);
                    canvas.drawText(b.shortLabel, cx, h - dp(7f), xLabelPaint);
                }
            }
        }

        private boolean shouldDrawXLabel(int index, int total, boolean isSel) {
            if (!dailyMode) {
                return true;
            }
            if (isSel) {
                return true;
            }
            int dayNum = index + 1;
            if (dayNum == 1 || dayNum == 8 || dayNum == 15 || dayNum == 22 || dayNum == total) {
                if (selectedIndex != -1 && Math.abs(index - selectedIndex) <= 1) {
                    return false;
                }
                return true;
            }
            return false;
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (buckets.isEmpty()) {
                return super.onTouchEvent(event);
            }
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                downX = event.getX();
                downY = event.getY();
                return true;
            }
            if (action == MotionEvent.ACTION_UP) {
                float dx = event.getX() - downX;
                float dy = event.getY() - downY;
                if (dx * dx + dy * dy <= touchSlop * touchSlop) {
                    handleTap(event.getX());
                }
                return true;
            }
            return super.onTouchEvent(event);
        }

        private void handleTap(float x) {
            float leftPad = dp(42f);
            float rightPad = dp(8f);
            float plotW = getWidth() - leftPad - rightPad;
            if (plotW <= 0f || buckets.isEmpty()) {
                return;
            }
            float rel = (x - leftPad) / plotW;
            if (rel < 0f || rel > 1f) {
                if (onBarSelected != null && selectedIndex != -1) {
                    onBarSelected.accept(-1);
                }
                return;
            }
            int idx = Math.min(buckets.size() - 1, Math.max(0, (int) (rel * buckets.size())));
            int next = (idx == selectedIndex) ? -1 : idx;
            if (onBarSelected != null) {
                onBarSelected.accept(next);
            }
        }

        private static long computeNiceMaxCents(long maxCents) {
            if (maxCents <= 0L) {
                return 10000L; // ¥100 默认刻度
            }
            double yuan = maxCents / 100.0;
            double exp = Math.pow(10.0, Math.floor(Math.log10(yuan)));
            double frac = yuan / exp;
            double niceFrac;
            if (frac <= 1.0) {
                niceFrac = 1.0;
            } else if (frac <= 2.0) {
                niceFrac = 2.0;
            } else if (frac <= 5.0) {
                niceFrac = 5.0;
            } else {
                niceFrac = 10.0;
            }
            return Math.max(100L, Math.round(niceFrac * exp * 100.0));
        }

        private float dp(float v) {
            return v * getResources().getDisplayMetrics().density;
        }

        private float sp(float v) {
            return v * getResources().getDisplayMetrics().scaledDensity;
        }
    }
}

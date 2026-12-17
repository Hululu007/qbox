package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;

import androidx.activity.ComponentDialog;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.coordinatorlayout.widget.CoordinatorLayout;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.utils.ResUtil;
import com.fongmi.android.tv.utils.Util;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

public abstract class BaseBottomSheetDialog extends BottomSheetDialogFragment {

    private final OnBackPressedCallback backCallback = new OnBackPressedCallback(false) {
        @Override
        public void handleOnBackPressed() {
            onBackInvoked();
        }
    };

    private FrameLayout trackedSheet;
    private ViewTreeObserver.OnGlobalLayoutListener sheetLayoutListener;
    private BottomSheetBehavior<FrameLayout> trackedBehavior;
    private BottomSheetBehavior.BottomSheetCallback sheetBehaviorCallback;

    protected abstract ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container);

    @NonNull
    @Override
    public Dialog onCreateDialog(Bundle savedInstanceState) {
        BottomSheetDialog dialog = (BottomSheetDialog) super.onCreateDialog(savedInstanceState);
        dialog.setOnShowListener(d -> setSheet(dialog));
        Window window = dialog.getWindow();
        if (window == null) return dialog;
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        WindowManager.LayoutParams lp = window.getAttributes();
        applyCutoutMode(lp);
        window.setAttributes(lp);
        if (Util.isLeanback()) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            View decor = window.getDecorView();
            decor.setFitsSystemWindows(false);
            ViewCompat.setOnApplyWindowInsetsListener(decor, (v, insets) -> WindowInsetsCompat.CONSUMED);
        }
        if (Util.isFullscreen(getActivity())) window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        return dialog;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return getBinding(inflater, container).getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        setupBackDispatcher();
        initView();
        initEvent();
    }

    protected void initView() {
    }

    protected void initEvent() {
    }

    protected void onBackInvoked() {
    }

    protected final void setBackCallbackEnabled(boolean enabled) {
        backCallback.setEnabled(enabled);
    }

    protected int getMaxHeight() {
        return 0;
    }

    /** 底浮式设置层。默认 false = TV 居中面板。 */
    protected boolean isSheet() {
        return false;
    }

    private void setSheet(BottomSheetDialog dialog) {
        FrameLayout sheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
        if (sheet == null) return;
        if (Util.isLeanback()) {
            if (isSheet()) {
                sheetize(dialog, sheet);
                return;
            }
            // TV 面板化：高度由内容决定（上限 85% 屏高，超出内部滚动），不走手机的固定半屏高度。
            setBehavior(sheet);
            panelize(dialog, sheet);
            return;
        }
        Window window = dialog.getWindow();
        if (window != null) {
            WindowManager.LayoutParams lp = window.getAttributes();
            applyCutoutMode(lp);
            window.setAttributes(lp);
        }
        setHeight(sheet, getMaxHeight());
        setBehavior(sheet);
    }

    private void applyCutoutMode(WindowManager.LayoutParams lp) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            lp.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                    ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
    }

    private void clearOuterInsets(BottomSheetDialog dialog, FrameLayout sheet) {
        Window window = dialog.getWindow();
        View decor = window != null ? window.getDecorView() : null;
        View container = dialog.findViewById(com.google.android.material.R.id.container);
        View coordinator = dialog.findViewById(com.google.android.material.R.id.coordinator);
        for (View view : new View[]{decor, container, coordinator, sheet}) {
            if (view == null) continue;
            view.setFitsSystemWindows(false);
            zeroPadding(view);
            ViewCompat.setOnApplyWindowInsetsListener(view, (v, insets) -> WindowInsetsCompat.CONSUMED);
        }
        if (coordinator != null) {
            ViewCompat.dispatchApplyWindowInsets(coordinator, WindowInsetsCompat.CONSUMED);
            coordinator.requestLayout();
        }
        sheet.requestLayout();
    }

    private void zeroPadding(View view) {
        if (view.getPaddingLeft() != 0 || view.getPaddingTop() != 0 || view.getPaddingRight() != 0 || view.getPaddingBottom() != 0) {
            view.setPadding(0, 0, 0, 0);
        }
    }

    /**
     * TV 底浮式（fongmi 原生形态）：从底部浮起、全宽、高度随内容（上限 85% 屏高）。
     * 背景 = shape_sheet（qbox_panel 半透明，与播放控制条同一套黑材质 token，不另起色值）。
     * 与面板化同一套假 inset 防御：本机会上报假的左侧安全区（320px），Material 会转成
     * 外层容器 padding 或 sheet marginLeft 把层推到右下角，统一清掉外层 insets 并补全窗属性。
     */
    private void sheetize(BottomSheetDialog dialog, FrameLayout sheet) {
        clearOuterInsets(dialog, sheet);
        sheet.setBackgroundResource(R.drawable.shape_sheet);
        BottomSheetBehavior<FrameLayout> behavior = BottomSheetBehavior.from(sheet);
        behavior.setMaxWidth(-1);
        behavior.setMaxHeight((int) (ResUtil.getScreenHeight(requireActivity()) * 0.85f));
        setBehavior(sheet);
        if (sheet.getLayoutParams() instanceof CoordinatorLayout.LayoutParams clp) {
            clp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
            sheet.setLayoutParams(clp);
        }
        fixSheetFrame(sheet);
        sheet.requestLayout();
        attachSheetLayoutListener(sheet, () -> fixSheetFrame(sheet));
        Window window = dialog.getWindow();
        if (window == null) return;
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        WindowManager.LayoutParams lp = window.getAttributes();
        lp.width = WindowManager.LayoutParams.MATCH_PARENT;
        lp.height = WindowManager.LayoutParams.MATCH_PARENT;
        lp.gravity = Gravity.BOTTOM;
        applyCutoutMode(lp);
        window.setAttributes(lp);
        window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
    }

    /**
     * TV 端把底部弹层面板化：居中、固定宽 560dp、四角圆角 28dp，与全站面板对话框
     * 同一套外观（surface 色、圆角、居中、淡入淡出），消灭「播放中菜单另起一套 UI」。
     * 仅 leanback 生效；手机端保留底部弹层惯用形态。BACK 关闭行为不受影响。
     * 注意必须同时清掉 BottomSheetBehavior 的 maxWidth：Material 的 bottomSheetStyle
     * 会给 sheet 一个内容相关宽度（真机实测 sheet 只占窗口右侧 ~400dp），
     * 不清掉的话窗口虽是 560dp 居中，面板本身却偏右且宽度随内容跳。
     */
    private void panelize(BottomSheetDialog dialog, FrameLayout sheet) {
        clearOuterInsets(dialog, sheet);
        sheet.setBackgroundResource(R.drawable.shape_panel);
        int width = ResUtil.dp2px(requireActivity(), 560);
        int maxHeight = (int) (ResUtil.getScreenHeight(requireActivity()) * 0.85f);
        BottomSheetBehavior<FrameLayout> behavior = BottomSheetBehavior.from(sheet);
        behavior.setMaxWidth(width);
        behavior.setMaxHeight(maxHeight);
        fixSheetFrame(sheet);
        constrainScrollHeight(sheet, maxHeight);
        centerSheet(sheet);
        attachSheetBehaviorCallback(behavior, sheet);
        attachSheetLayoutListener(sheet, () -> {
            fixSheetFrame(sheet);
            constrainScrollHeight(sheet, maxHeight);
            centerSheet(sheet);
        });
        Window window = dialog.getWindow();
        if (window == null) return;
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        WindowManager.LayoutParams lp = window.getAttributes();
        lp.width = width;
        lp.height = WindowManager.LayoutParams.MATCH_PARENT;
        lp.gravity = Gravity.CENTER;
        applyCutoutMode(lp);
        window.setAttributes(lp);
        window.setLayout(width, WindowManager.LayoutParams.MATCH_PARENT);
        window.setWindowAnimations(android.R.style.Animation_Dialog);
    }

    private void attachSheetLayoutListener(FrameLayout sheet, ViewTreeObserver.OnGlobalLayoutListener listener) {
        detachSheetLayoutListener();
        trackedSheet = sheet;
        sheetLayoutListener = listener;
        sheet.getViewTreeObserver().addOnGlobalLayoutListener(listener);
    }

    private void attachSheetBehaviorCallback(BottomSheetBehavior<FrameLayout> behavior, FrameLayout sheet) {
        detachSheetBehaviorCallback();
        trackedBehavior = behavior;
        sheetBehaviorCallback = new BottomSheetBehavior.BottomSheetCallback() {
            @Override
            public void onStateChanged(@NonNull View bottomSheet, int newState) {
                centerSheet(sheet);
            }

            @Override
            public void onSlide(@NonNull View bottomSheet, float slideOffset) {
                centerSheet(sheet);
            }
        };
        behavior.addBottomSheetCallback(sheetBehaviorCallback);
    }

    private void detachSheetBehaviorCallback() {
        if (trackedBehavior != null && sheetBehaviorCallback != null) {
            trackedBehavior.removeBottomSheetCallback(sheetBehaviorCallback);
        }
        trackedBehavior = null;
        sheetBehaviorCallback = null;
    }

    private void detachSheetLayoutListener() {
        if (trackedSheet != null && sheetLayoutListener != null && trackedSheet.getViewTreeObserver().isAlive()) {
            trackedSheet.getViewTreeObserver().removeOnGlobalLayoutListener(sheetLayoutListener);
        }
        trackedSheet = null;
        sheetLayoutListener = null;
    }

    /**
     * BottomSheetBehavior 永远把 sheet 贴在窗口底部；窗口保持全高，用 translationY 把 sheet
     * 平移到垂直居中（每次布局重算，behavior 重排后会被重置，所以常驻监听里反复应用）。
     */
    private void constrainScrollHeight(FrameLayout sheet, int maxHeight) {
        if (maxHeight <= 0 || sheet.getChildCount() == 0) return;
        View root = sheet.getChildAt(0);
        if (!(root instanceof ViewGroup group)) return;
        int height = sheet.getHeight();
        if (height <= 0 || height < maxHeight - 2) return;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof androidx.core.widget.NestedScrollView) {
                ViewGroup.LayoutParams rp = root.getLayoutParams();
                if (rp != null && rp.height != maxHeight) {
                    rp.height = maxHeight;
                    root.setLayoutParams(rp);
                }
                if (child.getLayoutParams() instanceof android.widget.LinearLayout.LayoutParams lp) {
                    if (lp.height != 0 || lp.weight != 1f) {
                        lp.height = 0;
                        lp.weight = 1f;
                        child.setLayoutParams(lp);
                    }
                } else if (child.getLayoutParams() instanceof androidx.appcompat.widget.LinearLayoutCompat.LayoutParams lp) {
                    if (lp.height != 0 || lp.weight != 1f) {
                        lp.height = 0;
                        lp.weight = 1f;
                        child.setLayoutParams(lp);
                    }
                }
                break;
            }
        }
    }

    private void centerSheet(FrameLayout sheet) {
        View parent = (View) sheet.getParent();
        if (parent == null || parent.getHeight() == 0 || sheet.getHeight() == 0) return;
        float ty = Math.max(0, (parent.getHeight() - sheet.getHeight()) / 2f) - sheet.getTop();
        if (Math.abs(sheet.getTranslationY() - ty) > 1f) sheet.setTranslationY(ty);
    }

    private void fixSheetFrame(FrameLayout sheet) {
        if (sheet.getParent() instanceof View parent) {
            zeroPadding(parent);
            if (parent.getParent() instanceof View grandParent) {
                zeroPadding(grandParent);
            }
        }
        ViewGroup.LayoutParams sp = sheet.getLayoutParams();
        if (sp == null) return;
        boolean changed = sp.width != ViewGroup.LayoutParams.MATCH_PARENT;
        sp.width = ViewGroup.LayoutParams.MATCH_PARENT;
        if (sp instanceof ViewGroup.MarginLayoutParams mp) {
            if (mp.leftMargin != 0 || mp.topMargin != 0 || mp.rightMargin != 0 || mp.bottomMargin != 0) {
                mp.setMargins(0, 0, 0, 0);
                changed = true;
            }
        }
        if (changed) sheet.setLayoutParams(sp);
    }

    private void setHeight(FrameLayout sheet, int maxHeight) {
        if (maxHeight <= 0) return;
        ViewGroup.LayoutParams params = sheet.getLayoutParams();
        params.height = maxHeight;
        sheet.setLayoutParams(params);
    }

    private void setBehavior(FrameLayout sheet) {
        BottomSheetBehavior<FrameLayout> behavior = BottomSheetBehavior.from(sheet);
        behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
        behavior.setSkipCollapsed(true);
    }

    private void setupBackDispatcher() {
        if (requireDialog() instanceof ComponentDialog dialog) dialog.getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), backCallback);
    }

    @Override
    public void onDestroyView() {
        detachSheetBehaviorCallback();
        detachSheetLayoutListener();
        backCallback.setEnabled(false);
        super.onDestroyView();
    }
}

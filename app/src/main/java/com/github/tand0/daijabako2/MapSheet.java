package com.github.tand0.daijabako2;

import android.annotation.SuppressLint;
import android.app.Dialog;
import android.content.res.Configuration;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.coordinatorlayout.widget.CoordinatorLayout;

import com.google.android.material.bottomsheet.BottomSheetBehavior;

/** マップに重ならない位置に出し、開いたままマップを操作できる画面の共通部分 */
public abstract class MapSheet extends TurnSheet {

    private final View.OnLayoutChangeListener layoutListener =
            (v, l, t, r, b, ol, ot, or, ob) -> {
                if (r - l != or - ol || b - t != ob - ot) {
                    v.post(this::avoidMap);
                }
            };
    private View mapPanel;
    private boolean touchingMap;

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle state) {
        Dialog dialog = super.onCreateDialog(state);
        // 後ろのマップを暗くしない
        dialog.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        return dialog;
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public void onStart() {
        super.onStart();
        requireDialog().findViewById(com.google.android.material.R.id.touch_outside)
                .setOnTouchListener(this::touchMap);
        mapPanel = requireActivity().findViewById(R.id.map_panel);
        mapPanel.addOnLayoutChangeListener(layoutListener);
        requireView().post(this::avoidMap);
    }

    @Override
    public void onStop() {
        mapPanel.removeOnLayoutChangeListener(layoutListener);
        super.onStop();
    }

    /** マップが見えるように、縦向きではマップの下、横向きではマップの右に出す */
    private void avoidMap() {
        if (getView() == null || getDialog() == null) {
            return;
        }
        View sheet = requireDialog().findViewById(com.google.android.material.R.id.design_bottom_sheet);
        View parent = (View) sheet.getParent();
        int[] map = new int[2];
        int[] window = new int[2];
        mapPanel.getLocationOnScreen(map);
        parent.getLocationOnScreen(window);
        BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(sheet);
        if (!mapPanel.isShown()) {
            return;
        }
        if (getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE) {
            behavior.setMaxWidth(window[0] + parent.getWidth() - map[0] - mapPanel.getWidth());
            CoordinatorLayout.LayoutParams params =
                    (CoordinatorLayout.LayoutParams) sheet.getLayoutParams();
            params.gravity = Gravity.TOP | Gravity.RIGHT;
            sheet.setLayoutParams(params);
        } else {
            behavior.setMaxHeight(window[1] + parent.getHeight() - map[1] - mapPanel.getHeight());
        }
        sheet.requestLayout();
    }

    /** 画面を開いたまま、マップを操作できるようにする。マップの外を押したら、画面を閉じる */
    private boolean touchMap(View outside, MotionEvent event) {
        int[] map = new int[2];
        mapPanel.getLocationOnScreen(map);
        float x = event.getRawX() - map[0];
        float y = event.getRawY() - map[1];
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            touchingMap = mapPanel.isShown()
                    && 0 <= x && x < mapPanel.getWidth() && 0 <= y && y < mapPanel.getHeight();
        }
        if (!touchingMap) {
            return false;
        }
        MotionEvent copy = MotionEvent.obtain(event);
        copy.setLocation(x, y);
        mapPanel.dispatchTouchEvent(copy);
        copy.recycle();
        return true;
    }
}

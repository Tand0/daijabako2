package com.github.tand0.daijabako2;

import android.app.Dialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

/** 自分のターンの間だけ開ける、下から出る画面の共通部分 */
public abstract class TurnSheet extends BottomSheetDialogFragment {

    GameViewModel game;

    /** 画面を開く。同じ画面は、連打しても1枚だけ開く */
    void open(FragmentManager manager) {
        String tag = getClass().getSimpleName();
        if (!manager.isStateSaved() && manager.findFragmentByTag(tag) == null) {
            showNow(manager, tag);
        }
    }

    @Override
    public void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        game = new ViewModelProvider(requireActivity()).get(GameViewModel.class);
    }

    /** 「戻る」や、画面の外を押して閉じたとき */
    @Override
    public void onCancel(@NonNull DialogInterface dialog) {
        super.onCancel(dialog);
        game.sounds.play(Sounds.Kind.CANCEL);
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle state) {
        BottomSheetDialog dialog = (BottomSheetDialog) super.onCreateDialog(state);
        // 一覧を動かすつもりで画面を閉じてしまうのを防ぐ
        dialog.getBehavior().setDraggable(false);
        dialog.getBehavior().setSkipCollapsed(true);
        dialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        return dialog;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        game.getScreen().observe(getViewLifecycleOwner(), screen -> {
            if (!update(screen)) {
                dismiss();
            }
        });
    }

    @Override
    public void onStart() {
        super.onStart();
        // 開く途中で画面が回転すると、少しだけ出た状態に戻されるので、開き直す
        ((BottomSheetDialog) requireDialog()).getBehavior()
                .setState(BottomSheetBehavior.STATE_EXPANDED);
    }

    /** 新しい内容を受け取る。もう開いていられないときはfalseを返す */
    boolean update(Screen screen) {
        if (screen.order == null) {
            return false;
        }
        refresh(screen.order);
        return true;
    }

    /** 新しい内容を表示する */
    abstract void refresh(OrderData order);
}

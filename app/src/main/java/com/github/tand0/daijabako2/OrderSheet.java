package com.github.tand0.daijabako2;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.github.tand0.daijabako2.util.SelectionData;
import com.github.tand0.daijabako2.util.State;

import java.util.Arrays;

/** 仲間がどの行動をするかの割合を決める画面。自分のターンの間だけ開ける */
public class OrderSheet extends TurnSheet {

    private static final int MAX_RATE = 10;
    private static final String KEY_RATES = "rates";

    private OrderData order;
    /** 編集中の割合(反映した直後など、ゲームの値を使うときはnull) */
    private int[] rates;
    private ViewGroup rows;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup parent, Bundle state) {
        View view = inflater.inflate(R.layout.sheet_order, parent, false);
        rows = view.findViewById(R.id.order_rows);
        for (int i = 0; i < SelectionData.DATA.length; i++) {
            int index = i;
            SelectionData data = SelectionData.DATA[i];
            View row = inflater.inflate(R.layout.row_order, rows, false);
            ((TextView) row.findViewById(R.id.order_name)).setText(data.title);
            View minus = row.findViewById(R.id.order_minus);
            View plus = row.findViewById(R.id.order_plus);
            minus.setContentDescription(getString(R.string.order_minus, data.title));
            plus.setContentDescription(getString(R.string.order_plus, data.title));
            game.sounds.onClick(minus, Sounds.Kind.OK, v -> change(index, -1));
            game.sounds.onClick(plus, Sounds.Kind.OK, v -> change(index, 1));
            rows.addView(row);
        }
        game.sounds.onClick(view.findViewById(R.id.order_apply), Sounds.Kind.OK, v -> apply());
        game.sounds.onClick(view.findViewById(R.id.order_close), Sounds.Kind.CANCEL, v -> dismiss());
        return view;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        rates = state == null ? null : state.getIntArray(KEY_RATES);
        super.onViewCreated(view, state);
    }

    @Override
    void refresh(OrderData order) {
        this.order = order;
        refresh();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle state) {
        super.onSaveInstanceState(state);
        state.putIntArray(KEY_RATES, rates);
    }

    private void change(int index, int step) {
        if (order == null) {
            return;
        }
        if (rates == null) {
            rates = order.getRates();
        }
        rates[index] = Math.max(0, Math.min(rates[index] + step, MAX_RATE));
        refresh();
    }

    private void apply() {
        State state = game.getState();
        if (state == null || order == null) {
            return;
        }
        int[] next = rates == null ? order.getRates() : rates;
        // すべて0ならゲーム側が割合を決めるので、結果を受け取って表示する
        rates = null;
        state.action(next);
    }

    private void refresh() {
        int[] now = rates == null ? order.getRates() : rates;
        int sum = Arrays.stream(now).sum();
        View view = requireView();
        ((TextView) view.findViewById(R.id.order_title)).setText(
                getString(R.string.order_title, order.country, order.money));
        boolean edited = !Arrays.equals(now, order.getRates());
        ((TextView) view.findViewById(R.id.order_state)).setText(
                sum == 0 ? R.string.order_zero : edited ? R.string.order_edited : R.string.order_applied);
        String[] hints = getResources().getStringArray(R.array.order_hints);
        for (int i = 0; i < now.length; i++) {
            View row = rows.getChildAt(i);
            ((TextView) row.findViewById(R.id.order_rate)).setText(String.valueOf(now[i]));
            ((TextView) row.findViewById(R.id.order_result)).setText(getString(R.string.order_result,
                    sum == 0 ? 0 : Math.round(now[i] * 100f / sum), order.getMembers(i)));
            // お金と治安の増減は、人や相手の国によって違うので、仲間全員の範囲で出す
            SelectionData data = SelectionData.DATA[i];
            int min = order.people.stream().mapToInt(p -> p.forecast.getTecnicMin(data)).min().orElse(0);
            int max = order.people.stream().mapToInt(p -> p.forecast.getTecnicMax(data)).max().orElse(0);
            ((TextView) row.findViewById(R.id.order_hint)).setText(getString(R.string.order_hint,
                    hints[i], PersonData.costText(requireContext(), data,
                            order.people.stream().mapToInt(p -> p.forecast.getMoneyMin(data)).min().orElse(0),
                            order.people.stream().mapToInt(p -> p.forecast.getMoneyMax(data)).max().orElse(0),
                            min, max)));
            row.findViewById(R.id.order_minus).setEnabled(0 < now[i]);
            row.findViewById(R.id.order_plus).setEnabled(now[i] < MAX_RATE);
        }
    }
}

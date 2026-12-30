package com.github.tand0.daijabako2;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.PopupMenu;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.github.tand0.daijabako2.util.EventContry;
import com.github.tand0.daijabako2.util.EventLocation;
import com.github.tand0.daijabako2.util.SelectionData;
import com.github.tand0.daijabako2.util.State;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.radiobutton.MaterialRadioButton;

import java.util.Collections;

/** 1人の仲間の情報。行動と移動先を個別に決められる */
public class PersonSheet extends MapSheet {

    private static final String KEY_NAME = "name";

    /** 表示中の人物。人物の名前は重複しない */
    private PersonData data;

    static PersonSheet create(String name) {
        PersonSheet sheet = new PersonSheet();
        Bundle arguments = new Bundle();
        arguments.putString(KEY_NAME, name);
        sheet.setArguments(arguments);
        return sheet;
    }

    static String placeOf(Context context, PersonData data) {
        return data.location == null
                ? context.getString(R.string.person_no_place) : data.location.getTitle();
    }

    /** 行動と移動先を1行で表す */
    static String actionOf(Context context, PersonData data) {
        if (data.selection == null) {
            return context.getString(R.string.person_no_action);
        }
        String target = data.toLocation != null ? data.toLocation.getTitle()
                : data.toContry != null ? data.toContry.getTitle() : null;
        String text = target == null ? data.selection.title
                : context.getString(R.string.person_move, data.selection.title, target);
        return data.enoughMp ? text : context.getString(R.string.person_short_mp, text);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup parent, Bundle state) {
        View view = inflater.inflate(R.layout.sheet_person, parent, false);
        game.sounds.onClick(view.findViewById(R.id.person_select), Sounds.Kind.OK, this::chooseSelection);
        game.sounds.onClick(view.findViewById(R.id.person_close), Sounds.Kind.CANCEL, v -> dismiss());
        return view;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        super.onViewCreated(view, state);
        // マップでも、この人物の顔と居場所が分かるようにする
        OrderData order = game.getScreen().getValue().order;
        PersonData target = order == null ? null : find(order);
        State playing = game.getState();
        if (state == null && target != null && target.location != null && playing != null) {
            playing.action(Collections.singletonList(target.location), target.person);
        }
    }

    private PersonData find(OrderData order) {
        String name = requireArguments().getString(KEY_NAME);
        return order.people.stream().filter(p -> p.name.equals(name)).findFirst().orElse(null);
    }

    @Override
    void refresh(OrderData order) {
        data = find(order);
        if (data == null) {
            dismiss();
            return;
        }
        View view = requireView();
        ((ImageView) view.findViewById(R.id.person_face)).setImageBitmap(game.images.load(data.icon, 1));
        setText(R.id.person_title, data.name);
        setText(R.id.person_detail, getString(R.string.person_detail, data.country, order.money,
                placeOf(requireContext(), data), data.technic, data.hp, data.mp, data.str));
        MaterialButton select = view.findViewById(R.id.person_select);
        select.setText(getString(R.string.person_select,
                data.selection == null ? getString(R.string.person_no_action) : data.selection.title));
        showChoices();
        view.findViewById(R.id.person_warning).setVisibility(data.enoughMp ? View.GONE : View.VISIBLE);
    }

    private void setText(int viewId, String text) {
        ((TextView) requireView().findViewById(viewId)).setText(text);
    }

    private void chooseSelection(View anchor) {
        PersonData target = data;
        PopupMenu menu = new PopupMenu(requireContext(), anchor);
        for (int i = 0; i < SelectionData.DATA.length; i++) {
            SelectionData selection = SelectionData.DATA[i];
            menu.getMenu().add(0, i, i, getString(R.string.person_cost, selection.title, selection.mp));
        }
        menu.setOnMenuItemClickListener(item -> {
            game.sounds.play(Sounds.Kind.OK);
            State state = game.getState();
            if (state != null) {
                state.setSelection(target.person, SelectionData.DATA[item.getItemId()]);
            }
            return true;
        });
        menu.show();
    }

    /** 移動先か、外交の相手を選ぶリストを作る */
    private void showChoices() {
        TextView title = requireView().findViewById(R.id.person_choice_title);
        RadioGroup group = requireView().findViewById(R.id.person_choices);
        group.removeAllViews();
        PersonData target = data;
        if (target.canMove()) {
            title.setText(R.string.person_to);
            addChoice(group, getString(R.string.person_stay), target.toLocation == null,
                    () -> setToLocation(target, null));
            for (EventLocation next : target.nextLocations) {
                addChoice(group, nameOf(next), next == target.toLocation, () -> setToLocation(target, next));
            }
        } else if (target.isDiplomacy()) {
            title.setText(R.string.person_partner);
            addChoice(group, getString(R.string.person_partner_auto), target.toContry == null,
                    () -> setToContry(target, null));
            for (TableData.Country country : tables().countries) {
                if (country.alive && country.contry != target.contry) {
                    addChoice(group, getString(R.string.person_partner_like, country.title,
                                    country.getLike(target.contryNumber)),
                            country.contry == target.toContry, () -> setToContry(target, country.contry));
                }
            }
        }
        title.setVisibility(group.getChildCount() == 0 ? View.GONE : View.VISIBLE);
        MapView map = requireActivity().findViewById(R.id.map);
        map.setTargets(target.location, target.canMove() ? target.nextLocations : Collections.emptyList(),
                target.toLocation, location -> {
                    game.sounds.play(Sounds.Kind.OK);
                    setToLocation(target, location);
                });
    }

    private void addChoice(RadioGroup group, String text, boolean checked, Runnable onClick) {
        RadioButton button = new MaterialRadioButton(requireContext());
        button.setText(text);
        button.setTextSize(16);
        button.setId(View.generateViewId());
        button.setMinimumHeight((int) (48 * getResources().getDisplayMetrics().density));
        game.sounds.onClick(button, Sounds.Kind.OK, v -> onClick.run());
        group.addView(button, new RadioGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (checked) {
            group.check(button.getId());
        }
    }

    private TableData tables() {
        return game.getScreen().getValue().tables;
    }

    /** 地域名。どこかの国の領土なら、国名も付ける */
    private String nameOf(EventLocation location) {
        return tables().places.stream().filter(place -> place.location == location)
                .map(place -> place.nameWithCountry(requireContext()))
                .findFirst().orElse(location.getTitle());
    }

    private void setToLocation(PersonData target, EventLocation location) {
        State state = game.getState();
        if (state != null) {
            state.setToLocation(target.person, location);
        }
    }

    private void setToContry(PersonData target, EventContry contry) {
        State state = game.getState();
        if (state != null) {
            state.setToContry(target.person, contry);
        }
    }

    @Override
    public void onDestroyView() {
        ((MapView) requireActivity().findViewById(R.id.map)).clearTargets();
        super.onDestroyView();
    }
}

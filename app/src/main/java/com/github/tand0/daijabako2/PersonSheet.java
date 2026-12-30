package com.github.tand0.daijabako2;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.ImageView;
import android.widget.PopupMenu;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.github.tand0.daijabako2.util.EventContry;
import com.github.tand0.daijabako2.util.EventLocation;
import com.github.tand0.daijabako2.util.EventPerson;
import com.github.tand0.daijabako2.util.Forecast;
import com.github.tand0.daijabako2.util.SelectionData;
import com.github.tand0.daijabako2.util.State;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 1人の仲間の情報。行動と移動先を個別に決められる */
public class PersonSheet extends MapSheet implements AdapterView.OnItemSelectedListener {

    private static final String KEY_NAME = "name";

    /** 表示中の人物。人物の名前は重複しない */
    private PersonData data;
    /** リストボックスの各項目を選んだときの処理 */
    private final List<Runnable> choices = new ArrayList<>();
    /** ゲームで決まっている項目の番号 */
    private int chosen;
    private List<String> shownTexts;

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
        return withShortage(context, data, data.selection, text);
    }

    /** 足りないものがある行動には、それを書き添える */
    private static String withShortage(Context context, PersonData data, SelectionData selection,
                                       String text) {
        switch (data.getShortage(selection)) {
            case MP:
                return context.getString(R.string.person_short_mp, text);
            case TECNIC:
                return context.getString(R.string.person_short_technic, text);
            default:
                return text;
        }
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup parent, Bundle state) {
        View view = inflater.inflate(R.layout.sheet_person, parent, false);
        shownTexts = null;
        ((Spinner) view.findViewById(R.id.person_choices)).setOnItemSelectedListener(this);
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
                data.location == null ? placeOf(requireContext(), data)
                        : TableData.nameWithKind(requireContext(), data.location), data.technic, data.hp, data.mp, data.str));
        MaterialButton select = view.findViewById(R.id.person_select);
        select.setText(getString(R.string.person_select,
                data.selection == null ? getString(R.string.person_no_action)
                        : withShortage(requireContext(), data, data.selection, data.selection.title)));
        showChoices();
        view.findViewById(R.id.person_warning).setVisibility(
                data.getShortage(data.selection) == EventPerson.Shortage.NONE ? View.GONE : View.VISIBLE);
        String forecast = forecastOf(data);
        setText(R.id.person_forecast, forecast);
        view.findViewById(R.id.person_forecast).setVisibility(forecast.isEmpty() ? View.GONE : View.VISIBLE);
    }

    /** 決まっている行動の結果の予想。足りないものがあれば休憩になるので、予想は出さない */
    private String forecastOf(PersonData data) {
        if (data.selection == null || data.getShortage(data.selection) != EventPerson.Shortage.NONE) {
            return "";
        }
        Forecast forecast = data.forecast;
        List<String> texts = new ArrayList<>();
        String technic = PersonData.technicText(requireContext(),
                forecast.getTecnicMin(data.selection), forecast.getTecnicMax(data.selection));
        if (forecast.betrayed != null) {
            texts.add(getString(R.string.forecast_betray, forecast.betrayed));
        }
        if (forecast.foeName != null) {
            texts.add(getString(R.string.forecast_damage, forecast.foeName, forecast.foeHp,
                    forecast.damageMin, forecast.damageMax));
            if (forecast.guarded) {
                texts.add(getString(R.string.forecast_guarded));
            }
            if (forecast.foeHp <= forecast.damageMin) {
                texts.add(getString(R.string.forecast_win));
            } else if (forecast.foeHp <= forecast.damageMax) {
                texts.add(getString(R.string.forecast_chance));
            }
        } else if (forecast.capture != null) {
            texts.add(getString(R.string.forecast_capture, forecast.capture));
        } else if (data.canMove()) {
            texts.add(getString(R.string.forecast_no_foe));
        } else if (data.selection.signature == SelectionData.SG.AD) {
            texts.add(getString(forecast.canGrow ? R.string.forecast_grow : R.string.forecast_no_grow));
        }
        if (!technic.isEmpty()) {
            texts.add(getString(R.string.forecast_technic, technic));
        }
        return texts.isEmpty() ? "" : getString(R.string.forecast, String.join("\n", texts));
    }

    private void setText(int viewId, String text) {
        ((TextView) requireView().findViewById(viewId)).setText(text);
    }

    private void chooseSelection(View anchor) {
        PersonData target = data;
        PopupMenu menu = new PopupMenu(requireContext(), anchor);
        for (int i = 0; i < SelectionData.DATA.length; i++) {
            SelectionData selection = SelectionData.DATA[i];
            menu.getMenu().add(0, i, i, withShortage(requireContext(), target, selection,
                    getString(R.string.person_cost, selection.title,
                            PersonData.costText(requireContext(), selection,
                                    target.forecast.getMoneyMin(selection),
                                    target.forecast.getMoneyMax(selection),
                                    target.forecast.getTecnicMin(selection),
                                    target.forecast.getTecnicMax(selection)))));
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

    /** 移動先か、外交の相手を選ぶリストボックスを作る */
    private void showChoices() {
        PersonData target = data;
        List<String> texts = new ArrayList<>();
        choices.clear();
        chosen = 0;
        if (target.canMove()) {
            texts.add(getString(R.string.person_stay));
            choices.add(() -> setToLocation(target, null));
            for (EventLocation next : target.nextLocations) {
                chosen = next == target.toLocation ? texts.size() : chosen;
                texts.add(nameOf(next));
                choices.add(() -> setToLocation(target, next));
            }
        } else if (target.isDiplomacy()) {
            texts.add(getString(R.string.person_partner_auto));
            choices.add(() -> setToContry(target, null));
            for (TableData.Country country : tables().countries) {
                if (country.alive && country.contry != target.contry) {
                    chosen = country.contry == target.toContry ? texts.size() : chosen;
                    texts.add(getString(R.string.person_partner_like, country.nameWithAlly(
                            requireContext(), target.contry), country.getLike(target.contryNumber),
                            target.forecast.getLike(country.contry.getContryNumber())));
                    choices.add(() -> setToContry(target, country.contry));
                }
            }
        }
        int visibility = texts.isEmpty() ? View.GONE : View.VISIBLE;
        TextView title = requireView().findViewById(R.id.person_choice_title);
        title.setText(target.canMove() ? R.string.person_to : R.string.person_partner);
        title.setVisibility(visibility);
        Spinner spinner = requireView().findViewById(R.id.person_choices);
        spinner.setVisibility(visibility);
        // 中身が同じなら、開いているリストを閉じないように作り直さない
        if (!texts.equals(shownTexts)) {
            shownTexts = texts;
            ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(),
                    android.R.layout.simple_spinner_item, texts);
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            spinner.setAdapter(adapter);
        }
        if (spinner.getSelectedItemPosition() != chosen) {
            spinner.setSelection(chosen, false);
        }
        MapView map = requireActivity().findViewById(R.id.map);
        map.setTargets(target.location, target.canMove() ? target.nextLocations : Collections.emptyList(),
                target.toLocation, location -> {
                    game.sounds.play(Sounds.Kind.OK);
                    setToLocation(target, location);
                });
    }

    @Override
    public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
        // 画面の更新で選択が変わったときも呼ばれるので、今の値と違うときだけ伝える
        if (position != chosen && position < choices.size()) {
            game.sounds.play(Sounds.Kind.OK);
            choices.get(position).run();
        }
    }

    @Override
    public void onNothingSelected(AdapterView<?> parent) {
    }

    private TableData tables() {
        return game.getScreen().getValue().tables;
    }

    /** 同盟国の名前(ないときはnull) */
    private String allyName() {
        return tables().countries.get(data.contryNumber).ally;
    }

    /** 地域名。どこかの国の領土なら、国名も付ける */
    private String nameOf(EventLocation location) {
        return tables().places.stream().filter(place -> place.location == location)
                .map(place -> place.country != null && place.country.equals(allyName())
                        ? getString(R.string.place_ally, TableData.nameWithKind(requireContext(), location), place.country)
                        : place.nameWithCountry(requireContext()))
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

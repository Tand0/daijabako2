package com.github.tand0.daijabako2;

import android.content.Context;

import com.github.tand0.daijabako2.util.EventContry;
import com.github.tand0.daijabako2.util.EventLocation;
import com.github.tand0.daijabako2.util.EventPerson;
import com.github.tand0.daijabako2.util.Forecast;
import com.github.tand0.daijabako2.util.SelectionData;
import com.github.tand0.daijabako2.util.State;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** 1人の人物の内容。ゲームのスレッドで作り、作ったあとは変わらない */
final class PersonData {

    /** 操作をゲームに伝えるためのもの。画面側で中身を読み書きしないこと */
    final EventPerson person;
    final String name;
    final String icon;
    final String country;
    /** 今いる地域(いないときはnull) */
    final EventLocation location;
    final int technic;
    final int hp;
    final int mp;
    final int str;
    /** 決まっている行動(未定のときはnull) */
    final SelectionData selection;
    /** 移動先(移動しないときはnull) */
    final EventLocation toLocation;
    /** 外交の相手の国(おまかせのときはnull) */
    final EventContry toContry;
    final EventContry contry;
    final int contryNumber;
    /** 移動できる地域 */
    final List<EventLocation> nextLocations;
    /** 行動ごとの、足りないもの。並びはSelectionData.DATAと同じ */
    /** 行動の結果の予想 */
    final Forecast forecast;
    private final EventPerson.Shortage[] shortages = new EventPerson.Shortage[SelectionData.DATA.length];

    private PersonData(State state, EventPerson person) {
        forecast = state.getForecast(person);
        this.person = person;
        name = person.getTitle();
        icon = person.getIconName();
        country = person.getContry().getTitle();
        location = person.getLocation();
        technic = location == null ? 0 : location.getTecnic();
        hp = person.getHp();
        mp = person.getMp();
        str = person.getStr();
        selection = person.getSelection();
        toLocation = person.getToLocation() == location ? null : person.getToLocation();
        toContry = person.getToContry();
        contry = person.getContry();
        contryNumber = contry.getContryNumber();
        nextLocations = location == null
                ? new ArrayList<>() : new ArrayList<>(location.getLocationSet());
        // 防衛と逃げるでは、敵がいる地域を選べない
        nextLocations.removeIf(next -> !state.getData().canEnter(person, selection, next));
        for (int i = 0; i < shortages.length; i++) {
            shortages[i] = person.getShortage(SelectionData.DATA[i]);
        }
    }

    /** 人物の状態を写し取る。ゲームのスレッドから呼ぶこと */
    static List<PersonData> of(State state, List<EventPerson> persons) {
        List<PersonData> list = new ArrayList<>();
        for (EventPerson person : persons) {
            list.add(new PersonData(state, person));
        }
        return list;
    }

    /** 行動に足りないもの。足りないときは、代わりに休憩する */
    EventPerson.Shortage getShortage(SelectionData target) {
        int index = Arrays.asList(SelectionData.DATA).indexOf(target);
        return index < 0 ? EventPerson.Shortage.NONE : shortages[index];
    }

    /** 行動に書き添える、MPとお金と治安の増減 */
    static String costText(Context context, SelectionData selection, int moneyMin, int moneyMax,
                           int technicMin, int technicMax) {
        List<String> texts = new ArrayList<>();
        texts.add(context.getString(R.string.mp_change, selection.mp));
        if (moneyMin != moneyMax) {
            texts.add(context.getString(R.string.money_range, moneyMin, moneyMax));
        } else if (moneyMin != 0) {
            texts.add(context.getString(R.string.money_change, moneyMin));
        }
        texts.add(technicText(context, technicMin, technicMax));
        return String.join(" ", texts).trim();
    }

    /** 治安の増減を表す。増減しないときは空 */
    static String technicText(Context context, int min, int max) {
        return min == max ? (min == 0 ? "" : context.getString(R.string.technic_change, min))
                : context.getString(R.string.technic_range, min, max);
    }

    /** 外交の相手を選べるか */
    boolean isDiplomacy() {
        return selection != null && selection.isDiplomacy();
    }

    /** 移動先を選べるか */
    boolean canMove() {
        return location != null && selection != null && selection.canChooseLocation();
    }
}

package com.github.tand0.daijabako2;

import com.github.tand0.daijabako2.util.EventLocation;
import com.github.tand0.daijabako2.util.EventPerson;
import com.github.tand0.daijabako2.util.SelectionData;

import java.util.ArrayList;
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
    /** 移動できる地域 */
    final List<EventLocation> nextLocations;
    /** 決まっている行動をするためのMPがあるか */
    final boolean enoughMp;

    private PersonData(EventPerson person) {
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
        nextLocations = location == null
                ? new ArrayList<>() : new ArrayList<>(location.getLocationSet());
        enoughMp = selection == null || person.hasEnoughMp(selection);
    }

    /** 人物の状態を写し取る。ゲームのスレッドから呼ぶこと */
    static List<PersonData> of(List<EventPerson> persons) {
        List<PersonData> list = new ArrayList<>();
        for (EventPerson person : persons) {
            list.add(new PersonData(person));
        }
        return list;
    }

    /** 移動先を選べるか */
    boolean canMove() {
        return location != null && selection != null && selection.canChooseLocation();
    }
}

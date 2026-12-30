package com.github.tand0.daijabako2;

import com.github.tand0.daijabako2.util.EventContry;
import com.github.tand0.daijabako2.util.EventPerson;
import com.github.tand0.daijabako2.util.SelectionData;
import com.github.tand0.daijabako2.util.State;

import java.util.List;

/** 自分のターンの、行動方針の内容。ゲームのスレッドで作り、作ったあとは変わらない */
final class OrderData {

    final String country;
    final int money;
    /** 行動ごとの割合。並びはSelectionData.DATAと同じ */
    private final int[] rates;
    /** 行動ごとの、今のターンにその行動をする人数 */
    private final int[] members;

    /** 生きている仲間 */
    final List<PersonData> people;

    private OrderData(String country, int money, int[] rates, int[] members,
                      List<PersonData> people) {
        this.people = people;
        this.country = country;
        this.money = money;
        this.rates = rates;
        this.members = members;
    }

    /** 国の状態を写し取る。ゲームのスレッドから呼ぶこと */
    static OrderData of(State state, EventContry contry) {
        int[] members = new int[SelectionData.DATA.length];
        for (EventPerson person : contry.getArivePersonList()) {
            for (int i = 0; i < members.length; i++) {
                if (person.getSelection() == SelectionData.DATA[i]) {
                    members[i]++;
                }
            }
        }
        return new OrderData(contry.getTitle(), contry.getMoney(), contry.selectRate.clone(), members,
                PersonData.of(state, contry.getArivePersonList()));
    }

    int[] getRates() {
        return rates.clone();
    }

    int getMembers(int index) {
        return members[index];
    }
}

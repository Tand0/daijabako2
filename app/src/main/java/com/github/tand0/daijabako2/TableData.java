package com.github.tand0.daijabako2;

import android.content.Context;

import com.github.tand0.daijabako2.util.EventContry;
import com.github.tand0.daijabako2.util.EventLocation;
import com.github.tand0.daijabako2.util.EventPerson;
import com.github.tand0.daijabako2.util.State;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/** 一覧の内容。ゲームのスレッドで作り、作ったあとは変わらない */
final class TableData {

    /** 1つの国 */
    static final class Country {
        /** 操作をゲームに伝えるためのもの。画面側で中身を読み書きしないこと */
        final EventContry contry;
        final String title;
        final int persons;
        /** 生きている人がいるか */
        final boolean alive;
        final int money;
        /** 自分で動かす国か */
        final boolean mine;
        final List<EventLocation> locations;
        /** ほかの国への友好度。並びは国の番号と同じ */
        private final int[] likes;
        /** 同盟国の名前(ないときはnull) */
        final String ally;

        private Country(EventContry contry) {
            this.contry = contry;
            title = contry.getTitle();
            persons = contry.getArivePersonList().size();
            alive = contry.isAlive();
            money = contry.getMoney();
            mine = contry.isPc();
            locations = new ArrayList<>(contry.getLocationSet());
            likes = contry.getLike().clone();
            ally = contry.getAlly() == null ? null : contry.getAlly().getTitle();
        }

        /** 国名。相手の同盟国なら、それを書き添える */
        String nameWithAlly(Context context, EventContry other) {
            return other.getTitle().equals(ally) ? context.getString(R.string.country_ally, title) : title;
        }

        int getLike(int number) {
            return likes[number];
        }
    }

    /** 地域名。特色があれば付ける */
    static String nameWithKind(Context context, EventLocation location) {
        String kind = context.getResources().getStringArray(R.array.kinds)[location.getKind().ordinal()];
        return kind.isEmpty() ? location.getTitle()
                : context.getString(R.string.place_kind, location.getTitle(), kind);
    }

    /** 敵の強さ */
    final State.LEVEL level;
    /** 国の番号の順 */
    final List<Country> countries = new ArrayList<>();
    final List<MapData.Place> places;
    /** 選択した地域のとなりの地域(選択した地域は除く) */
    final List<MapData.Place> nearPlaces;
    /** 選択した地域にいる人 */
    final List<PersonData> selectedPeople;

    private TableData(State state, MapData map) {
        level = state.getLevel();
        for (EventContry contry : state.getData().getContryList()) {
            countries.add(new Country(contry));
        }
        places = map.places;
        nearPlaces = places.stream()
                .filter(place -> !place.selected && places.stream().anyMatch(other ->
                        other.selected && other.location.getLocationSet().contains(place.location)))
                .collect(Collectors.toList());
        List<EventLocation> targets = state.getTargetLocationList();
        List<EventPerson> persons = state.getData().getContryList().stream()
                .flatMap(contry -> contry.getArivePersonList().stream())
                .filter(person -> targets.contains(person.getLocation()))
                .collect(Collectors.toList());
        selectedPeople = PersonData.of(state, persons);
    }

    /** ゲームの状態を写し取る。ゲームのスレッドから呼ぶこと */
    static TableData of(State state, MapData map) {
        return new TableData(state, map);
    }
}

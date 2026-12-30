package com.github.tand0.daijabako2;

import android.content.Context;
import android.graphics.Bitmap;

import com.github.tand0.daijabako2.util.EventContry;
import com.github.tand0.daijabako2.util.EventLocation;
import com.github.tand0.daijabako2.util.EventPerson;
import com.github.tand0.daijabako2.util.State;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** ある時点のマップの内容。ゲームのスレッドで作り、作ったあとは変わらない */
final class MapData {

    /** 領土の持ち主 */
    enum Owner { MINE, OTHER, NONE }

    /** 1つの地域 */
    static final class Place {
        /** 操作をゲームに伝えるためのもの。画面側で中身を読み書きしないこと */
        final EventLocation location;
        final String title;
        final int x;
        final int y;
        final int technic;
        final Owner owner;
        /** 持ち主の国名(ないときはnull) */
        final String country;
        final boolean selected;
        /** 自国の人数 */
        final int friends;
        /** 他国の人数 */
        final int enemies;
        /** いる人の名前。行動中の人、自国の人の順に選ぶ(だれもいないときはnull) */
        final String person;
        /** 同盟国ではない国の人どうしがいて、戦闘になる場所か */
        final boolean battle;

        private Place(EventLocation location, State state, EventContry mine) {
            this.location = location;
            title = location.getTitle();
            x = location.getX();
            y = location.getY();
            technic = location.getTecnic();
            selected = state.getTargetLocationList().contains(location);
            EventContry holder = null;
            int friends = 0;
            int enemies = 0;
            List<EventContry> countries = new ArrayList<>();
            EventPerson shown = null;
            for (EventContry contry : state.getData().getContryList()) {
                if (holder == null && contry.getLocationSet().contains(location)) {
                    holder = contry;
                }
                int count = 0;
                for (EventPerson member : contry.getArivePersonList()) {
                    if (member.getLocation() == location) {
                        count++;
                        if (shown == null || member == state.getMyPerson()
                                || (contry == mine && shown != state.getMyPerson()
                                && shown.getContry() != mine)) {
                            shown = member;
                        }
                    }
                }
                if (0 < count) {
                    countries.add(contry);
                }
                if (contry == mine) {
                    friends += count;
                } else {
                    enemies += count;
                }
            }
            this.friends = friends;
            this.enemies = enemies;
            person = shown == null ? null : shown.getTitle();
            // 同盟国どうしは戦わない
            battle = countries.stream().anyMatch(a -> countries.stream()
                    .anyMatch(b -> a != b && a.getAlly() != b));
            country = holder == null ? null : holder.getTitle();
            owner = holder == null ? Owner.NONE : holder == mine ? Owner.MINE : Owner.OTHER;
        }

        /** 地域名。どこかの国の領土なら、国名も付ける */
        String nameWithCountry(Context context) {
            String name = TableData.nameWithKind(context, location);
            return country == null ? name : context.getString(R.string.place_country, name, country);
        }
    }

    final Bitmap terrain;
    final List<Place> places;
    /** つながっている地域の組。placesの番号2つ */
    final List<int[]> roads;
    /** 行動中の人物がいる地域の番号(いないときは-1) */
    final int personPlace;
    /** 行動中の人物の顔(ないときはnull) */
    final String personIcon;

    private MapData(Bitmap terrain, List<Place> places, List<int[]> roads,
                    int personPlace, String personIcon) {
        this.terrain = terrain;
        this.places = places;
        this.roads = roads;
        this.personPlace = personPlace;
        this.personIcon = personIcon;
    }

    /** 地形だけのマップ */
    static MapData terrainOnly(Bitmap terrain) {
        return new MapData(terrain, Collections.emptyList(), Collections.emptyList(), -1, null);
    }

    /** 今のゲームの状態を写し取る。ゲームのスレッドから呼ぶこと */
    static MapData of(State state, Bitmap terrain) {
        // 自分で動かす国が複数あるときは、いま順番の来ている国を自国とする
        EventContry mine = state.getMyContry();
        if (mine == null || !mine.isPc()) {
            mine = state.getData().getContryList().stream()
                    .filter(EventContry::isPc).findFirst().orElse(null);
        }
        List<EventLocation> locations = new ArrayList<>(state.getData().getLocationSet());
        List<Place> places = new ArrayList<>();
        List<int[]> roads = new ArrayList<>();
        for (int i = 0; i < locations.size(); i++) {
            places.add(new Place(locations.get(i), state, mine));
            for (EventLocation next : locations.get(i).getLocationSet()) {
                int j = locations.indexOf(next);
                if (i < j) {
                    roads.add(new int[]{i, j});
                }
            }
        }
        EventPerson person = state.getMyPerson();
        int personPlace = person == null ? -1 : locations.indexOf(person.getLocation());
        return new MapData(terrain, places, roads, personPlace,
                person == null ? null : person.getIconName());
    }
}

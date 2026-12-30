package com.github.tand0.daijabako2;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.github.tand0.daijabako2.util.EventLocation;
import com.github.tand0.daijabako2.util.State;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.tabs.TabLayout;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/** 国、地域、人物の一覧。自分のターンか、ゲーム終了後に開ける */
public class TablesSheet extends MapSheet {

    /** 一覧の種類。並びはtable_tabsと同じ */
    enum Table { COUNTRY, MINE, ALL, SELECTED, NEAR, PEOPLE }

    private static final String KEY_TABLE = "table";
    private static final String KEY_SORT = "sort";

    private final Adapter adapter = new Adapter();
    private Screen screen;
    private Table table = Table.PEOPLE;
    /** 地域の並べ替え方。並びはtable_sortsと同じ */
    private int sort;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup parent, Bundle state) {
        View view = inflater.inflate(R.layout.sheet_tables, parent, false);
        if (state != null) {
            table = Table.values()[state.getInt(KEY_TABLE)];
            sort = state.getInt(KEY_SORT);
        }
        TabLayout tabs = view.findViewById(R.id.table_tabs);
        for (String name : getResources().getStringArray(R.array.table_tabs)) {
            tabs.addTab(tabs.newTab().setText(name), tabs.getTabCount() == table.ordinal());
        }
        tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                game.sounds.play(Sounds.Kind.OK);
                table = Table.values()[tab.getPosition()];
                refresh();
                ((RecyclerView) requireView().findViewById(R.id.table_list)).scrollToPosition(0);
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });
        RecyclerView list = view.findViewById(R.id.table_list);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.setAdapter(adapter);
        game.sounds.onClick(view.findViewById(R.id.table_close), Sounds.Kind.CANCEL, v -> dismiss());
        game.sounds.onClick(view.findViewById(R.id.table_sort), Sounds.Kind.OK, this::chooseSort);
        game.sounds.onClick(view.findViewById(R.id.table_select), Sounds.Kind.OK, v -> select(
                places().stream().map(place -> place.location).collect(Collectors.toList())));
        return view;
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt(KEY_TABLE, table.ordinal());
        state.putInt(KEY_SORT, sort);
    }

    @Override
    boolean update(Screen screen) {
        this.screen = screen;
        if (screen.tables == null || screen.credits) {
            return false;
        }
        refresh();
        return true;
    }

    @Override
    void refresh(OrderData order) {
        // updateで画面全体の内容を受け取る
    }

    private void refresh() {
        if (screen == null || screen.tables == null) {
            return;
        }
        List<Row> rows = new ArrayList<>();
        if (table == Table.COUNTRY) {
            for (TableData.Country country : screen.tables.countries) {
                rows.add(rowOf(country));
            }
        } else if (table == Table.PEOPLE) {
            for (PersonData person : screen.tables.selectedPeople) {
                rows.add(rowOf(person));
            }
        } else {
            for (MapData.Place place : places()) {
                rows.add(rowOf(place));
            }
        }
        adapter.show(rows);

        boolean places = table != Table.COUNTRY && table != Table.PEOPLE;
        View view = requireView();
        view.findViewById(R.id.table_sort).setVisibility(places ? View.VISIBLE : View.GONE);
        view.findViewById(R.id.table_select).setVisibility(
                places && !rows.isEmpty() ? View.VISIBLE : View.GONE);
        TextView note = view.findViewById(R.id.table_note);
        if (!rows.isEmpty()) {
            note.setText(table == Table.COUNTRY ? getString(R.string.table_note_country,
                    getResources().getStringArray(R.array.levels)[screen.tables.level.ordinal()])
                    : getString(table == Table.PEOPLE ? R.string.table_note_people : R.string.table_note));
        } else if (table == Table.MINE) {
            note.setText(R.string.table_empty_mine);
        } else if (table == Table.PEOPLE && screen.map != null
                && screen.map.places.stream().anyMatch(place -> place.selected)) {
            note.setText(R.string.table_empty_people);
        } else {
            note.setText(R.string.table_empty_selected);
        }
    }

    /** 表示中の一覧に出す地域 */
    private List<MapData.Place> places() {
        List<MapData.Place> places;
        switch (table) {
            case MINE:
                places = screen.tables.places.stream()
                        .filter(place -> place.owner == MapData.Owner.MINE).collect(Collectors.toList());
                break;
            case SELECTED:
                places = screen.tables.places.stream()
                        .filter(place -> place.selected).collect(Collectors.toList());
                break;
            case NEAR:
                places = new ArrayList<>(screen.tables.nearPlaces);
                break;
            default:
                places = new ArrayList<>(screen.tables.places);
        }
        switch (sort) {
            case 1:
                places.sort(Comparator.comparing(place -> place.country,
                        Comparator.nullsLast(Comparator.naturalOrder())));
                break;
            case 2:
                places.sort(Comparator.comparingInt((MapData.Place place) -> place.technic).reversed());
                break;
            case 3:
                places.sort(Comparator.comparingInt((MapData.Place place) -> place.friends).reversed());
                break;
            case 4:
                places.sort(Comparator.comparingInt((MapData.Place place) -> place.enemies).reversed());
                break;
            default:
        }
        return places;
    }

    private void chooseSort(View anchor) {
        PopupMenu menu = new PopupMenu(requireContext(), anchor);
        String[] names = getResources().getStringArray(R.array.table_sorts);
        for (int i = 0; i < names.length; i++) {
            menu.getMenu().add(0, i, i, names[i]);
        }
        menu.setOnMenuItemClickListener(item -> {
            game.sounds.play(Sounds.Kind.OK);
            sort = item.getItemId();
            refresh();
            return true;
        });
        menu.show();
    }

    /** マップで選ぶ。マップは一覧の横に見えているので、一覧は閉じない */
    private void select(List<EventLocation> locations) {
        State state = game.getState();
        if (state != null) {
            state.action(locations, null);
        }
    }

    private Row rowOf(TableData.Country country) {
        List<String> likes = new ArrayList<>();
        List<TableData.Country> countries = screen.tables.countries;
        for (int i = 0; i < countries.size(); i++) {
            if (countries.get(i).contry != country.contry) {
                likes.add(getString(R.string.table_like, countries.get(i).title, country.getLike(i)));
            }
        }
        Row row = new Row(country.ally == null ? country.title
                : getString(R.string.table_ally, country.title, country.ally), getString(R.string.table_country, country.locations.size(),
                country.persons, country.money, String.join("、", likes)));
        row.onClick = () -> select(country.locations);
        // 自分で動かす国が1つもなくなる切り替えはできない。終了後は切り替えても意味がない
        if (screen.phase == Screen.Phase.MY_TURN) {
            row.country = country;
            row.canSwitch = !country.mine || 1 < countries.stream().filter(other -> other.mine).count();
        }
        return row;
    }

    private Row rowOf(MapData.Place place) {
        Row row = new Row(TableData.nameWithKind(requireContext(), place.location), getString(R.string.table_place,
                place.country == null ? getString(R.string.table_no_country) : place.country,
                place.technic, place.friends, place.enemies));
        row.onClick = () -> select(Collections.singletonList(place.location));
        return row;
    }

    private Row rowOf(PersonData person) {
        Row row = new Row(getString(R.string.person_place, person.name,
                PersonSheet.placeOf(requireContext(), person)),
                getString(R.string.table_person, person.country,
                        PersonSheet.actionOf(requireContext(), person),
                        getString(R.string.person_power, person.hp, person.mp, person.str)));
        row.icon = person.icon;
        boolean friend = screen.order != null
                && screen.order.people.stream().anyMatch(other -> other.person == person.person);
        row.onClick = friend
                ? () -> PersonSheet.create(person.name).open(getParentFragmentManager())
                : () -> select(Collections.singletonList(person.location));
        return row;
    }

    private static final class Row {
        final String title;
        final String detail;
        String icon;
        Runnable onClick;
        /** 自分で動かすかを切り替える国(切り替えを出さないときはnull) */
        TableData.Country country;
        boolean canSwitch;

        Row(String title, String detail) {
            this.title = title;
            this.detail = detail;
        }
    }

    private static final class Holder extends RecyclerView.ViewHolder {
        final ImageView icon = itemView.findViewById(R.id.table_icon);
        final TextView title = itemView.findViewById(R.id.table_title);
        final TextView detail = itemView.findViewById(R.id.table_detail);
        final MaterialSwitch mine = itemView.findViewById(R.id.table_switch);

        Holder(View view) {
            super(view);
        }
    }

    private final class Adapter extends RecyclerView.Adapter<Holder> {
        private List<Row> rows = Collections.emptyList();

        void show(List<Row> rows) {
            this.rows = rows;
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            return new Holder(getLayoutInflater().inflate(R.layout.row_table, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            Row row = rows.get(position);
            holder.icon.setVisibility(row.icon == null ? View.GONE : View.VISIBLE);
            holder.icon.setImageBitmap(game.images.load(row.icon, 4));
            holder.title.setText(row.title);
            holder.detail.setText(row.detail);
            game.sounds.onClick(holder.itemView, Sounds.Kind.OK, v -> row.onClick.run());
            holder.mine.setOnCheckedChangeListener(null);
            holder.mine.setVisibility(row.country == null ? View.GONE : View.VISIBLE);
            if (row.country != null) {
                holder.mine.setContentDescription(getString(R.string.table_mine_description, row.title));
                holder.mine.setChecked(row.country.mine);
                holder.mine.setEnabled(row.canSwitch);
                holder.mine.setOnCheckedChangeListener((v, checked) -> {
                    game.sounds.play(checked ? Sounds.Kind.OK : Sounds.Kind.CANCEL);
                    State state = game.getState();
                    if (state != null) {
                        state.setPc(row.country.contry, checked);
                    }
                });
            }
        }

        @Override
        public int getItemCount() {
            return rows.size();
        }
    }
}

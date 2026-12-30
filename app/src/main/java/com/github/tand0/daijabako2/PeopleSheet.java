package com.github.tand0.daijabako2;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.Collections;
import java.util.List;

/** 仲間の一覧。押すと1人の画面が開く */
public class PeopleSheet extends MapSheet {

    private final Adapter adapter = new Adapter();

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup parent, Bundle state) {
        View view = inflater.inflate(R.layout.sheet_people, parent, false);
        RecyclerView list = view.findViewById(R.id.people_list);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.setAdapter(adapter);
        game.sounds.onClick(view.findViewById(R.id.people_close), Sounds.Kind.CANCEL, v -> dismiss());
        return view;
    }

    @Override
    void refresh(OrderData order) {
        ((TextView) requireView().findViewById(R.id.people_title)).setText(
                getString(R.string.people_title, order.country, order.people.size()));
        adapter.show(order.people);
    }

    private static final class Holder extends RecyclerView.ViewHolder {
        final ImageView icon = itemView.findViewById(R.id.person_icon);
        final TextView name = itemView.findViewById(R.id.person_name);
        final TextView action = itemView.findViewById(R.id.person_action);
        final TextView power = itemView.findViewById(R.id.person_power);

        Holder(View view) {
            super(view);
        }
    }

    private final class Adapter extends RecyclerView.Adapter<Holder> {
        private List<PersonData> people = Collections.emptyList();

        void show(List<PersonData> people) {
            this.people = people;
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            return new Holder(getLayoutInflater().inflate(R.layout.row_person, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            PersonData data = people.get(position);
            holder.icon.setImageBitmap(game.images.load(data.icon, 4));
            holder.name.setText(getString(R.string.person_place, data.name, PersonSheet.placeOf(requireContext(), data)));
            holder.action.setText(PersonSheet.actionOf(requireContext(), data));
            holder.power.setText(getString(R.string.person_power, data.hp, data.mp, data.str));
            game.sounds.onClick(holder.itemView, Sounds.Kind.OK,
                    v -> PersonSheet.create(data.name).open(getParentFragmentManager()));
        }

        @Override
        public int getItemCount() {
            return people.size();
        }
    }
}

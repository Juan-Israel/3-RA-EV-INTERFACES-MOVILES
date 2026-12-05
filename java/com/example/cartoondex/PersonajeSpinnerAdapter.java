package com.example.cartoondex;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import java.util.List;

public class PersonajeSpinnerAdapter extends ArrayAdapter<Personaje> {

    private final LayoutInflater inflater;

    public PersonajeSpinnerAdapter(@NonNull Context context, @NonNull List<Personaje> personajes) {
        super(context, 0, personajes);
        this.inflater = LayoutInflater.from(context);
    }

    @NonNull
    @Override
    public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
        if (convertView == null) {
            convertView = inflater.inflate(R.layout.item_spinner_seleccionado, parent, false);
        }
        Personaje p = getItem(position);
        if (p != null) {
            TextView tvNum = convertView.findViewById(R.id.tvSelNumero);
            TextView tvNom = convertView.findViewById(R.id.tvSelNombre);
            tvNum.setText(p.getNumeroFormateado());
            tvNom.setText(p.nombre + " (" + p.serie + ")");
        }
        return convertView;
    }

    @Override
    public View getDropDownView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
        ViewHolder holder;
        if (convertView == null) {
            convertView = inflater.inflate(R.layout.item_spinner_lista, parent, false);
            holder = new ViewHolder();
            holder.tvNumero = convertView.findViewById(R.id.tvItemNumero);
            holder.tvNombre = convertView.findViewById(R.id.tvItemNombre);
            holder.tvSerie = convertView.findViewById(R.id.tvItemSerie);
            convertView.setTag(holder);
        } else {
            holder = (ViewHolder) convertView.getTag();
        }

        Personaje p = getItem(position);
        if (p != null) {
            holder.tvNumero.setText(p.getNumeroFormateado());
            holder.tvNombre.setText(p.nombre);
            holder.tvSerie.setText(p.serie);
        }
        return convertView;
    }

    private static class ViewHolder {
        TextView tvNumero;
        TextView tvNombre;
        TextView tvSerie;
    }
}
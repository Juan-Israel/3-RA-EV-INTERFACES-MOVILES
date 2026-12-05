package com.example.cartoondex;

import org.json.JSONException;
import org.json.JSONObject;
import java.util.Locale;

public class Personaje {
    public final int numero;
    public final String nombre;
    public final String serie;
    public final String wikiTitulo;

    public Personaje(int numero, String nombre, String serie, String wikiTitulo) {
        this.numero = numero;
        this.nombre = nombre;
        this.serie = serie;
        this.wikiTitulo = wikiTitulo;
    }

    public String getNumeroFormateado() {
        return String.format(Locale.US, "#%04d", numero);
    }

    public JSONObject toJson() throws JSONException {
        JSONObject obj = new JSONObject();
        obj.put("numero", numero);
        obj.put("nombre", nombre);
        obj.put("serie", serie);
        obj.put("wikiTitulo", wikiTitulo);
        return obj;
    }

    public static Personaje fromJson(JSONObject obj) throws JSONException {
        return new Personaje(
                obj.getInt("numero"),
                obj.getString("nombre"),
                obj.getString("serie"),
                obj.getString("wikiTitulo")
        );
    }
}
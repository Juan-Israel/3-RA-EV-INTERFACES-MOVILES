package com.example.cartoondex;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class CartoonWikiCliente {

    public interface CatalogoCallback {
        void onExito(List<Personaje> personajes, boolean desdeCache, String fechaSync);
        void onError(String mensaje);
    }

    public interface DetalleCallback {
        void onDetalleCargado(String extracto, Bitmap imagen, String urlWikipedia);
        void onError(String mensaje);
    }

    private static final String API_ES_BASE = "https://es.wikipedia.org/w/api.php";
    private static final String API_EN_BASE = "https://en.wikipedia.org/w/api.php";
    private static final String CACHE_FILE = "cartoondex_cache.json";
    private static final String PREFS_NAME = "cartoondex_prefs";
    private static final String KEY_FECHA_SYNC = "ultima_sync";

    private final Context context;
    private final ExecutorService executor = Executors.newFixedThreadPool(2);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public CartoonWikiCliente(Context context) {
        this.context = context.getApplicationContext();
    }

    public boolean hayInternet() {
        ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return false;
        NetworkInfo net = cm.getActiveNetworkInfo();
        return net != null && net.isConnected();
    }

    public String getFechaUltimaSync() {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getString(KEY_FECHA_SYNC, "Sin sincronizar");
    }

    public void cargarCatalogo(boolean forzarServidor, CatalogoCallback callback) {
        executor.execute(() -> {
            if (!forzarServidor) {
                List<Personaje> cacheados = leerCacheLocal();
                if (!cacheados.isEmpty()) {
                    String fecha = getFechaUltimaSync();
                    mainHandler.post(() -> callback.onExito(cacheados, true, fecha));
                    return;
                }
            }

            if (!hayInternet()) {
                List<Personaje> respaldo = leerCacheLocal();
                if (!respaldo.isEmpty()) {
                    String fecha = getFechaUltimaSync();
                    mainHandler.post(() -> callback.onExito(respaldo, true, fecha + " (Sin red)"));
                } else {
                    mainHandler.post(() -> callback.onError("Sin conexión a Internet. Conéctate para descargar el catálogo."));
                }
                return;
            }

            try {
                List<Personaje> base = construirRosterCartoonNetwork();
                List<Personaje> verificados = verificarEnServidorMediaWiki(base);

                guardarCacheLocal(verificados);
                String ahora = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(new Date());
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        .edit()
                        .putString(KEY_FECHA_SYNC, ahora)
                        .apply();

                mainHandler.post(() -> callback.onExito(verificados, false, ahora));
            } catch (Exception e) {
                mainHandler.post(() -> callback.onError("Error al consultar MediaWiki: " + e.getMessage()));
            }
        });
    }

    public void obtenerDetallePersonaje(Personaje personaje, DetalleCallback callback) {
        executor.execute(() -> {
            if (!hayInternet()) {
                mainHandler.post(() -> callback.onError("Sin conexión a Internet para descargar la ficha e imagen."));
                return;
            }

            try {
                ResultadoWiki res = consultarArticuloWiki(personaje.wikiTitulo);
                if (res.faltante && !personaje.wikiTitulo.equals(personaje.serie)) {
                    res = consultarArticuloWiki(personaje.serie);
                }

                String imagenUrl = consultarImagenEnWiki(obtenerTituloInglesPersonaje(personaje.nombre));

                if (imagenUrl == null || imagenUrl.isEmpty()) {
                    imagenUrl = consultarImagenEnWiki(res.enTitulo);
                }

                if (imagenUrl == null || imagenUrl.isEmpty()) {
                    imagenUrl = res.thumbUrl;
                }

                if (imagenUrl == null || imagenUrl.isEmpty()) {
                    imagenUrl = consultarImagenEnWiki(obtenerTituloInglesSerie(personaje.serie));
                }

                Bitmap bitmap = null;
                if (imagenUrl != null && !imagenUrl.isEmpty()) {
                    bitmap = descargarBitmap(imagenUrl);
                }

                final String finalExtracto = res.extracto;
                final Bitmap finalBitmap = bitmap;
                final String finalUrl = res.fullUrl;
                mainHandler.post(() -> callback.onDetalleCargado(finalExtracto, finalBitmap, finalUrl));
            } catch (Exception e) {
                mainHandler.post(() -> callback.onError("No se pudo cargar la información: " + e.getMessage()));
            }
        });
    }

    private static class ResultadoWiki {
        boolean faltante;
        String extracto;
        String thumbUrl;
        String fullUrl;
        String enTitulo;
    }

    private ResultadoWiki consultarArticuloWiki(String titulo) throws Exception {
        String tituloCod = URLEncoder.encode(titulo, "UTF-8");
        String queryUrl = API_ES_BASE
                + "?action=query&format=json&redirects=1"
                + "&prop=extracts|pageimages|info|langlinks"
                + "&exintro=1&explaintext=1&exsentences=4"
                + "&piprop=thumbnail&pithumbsize=500&pilicense=any"
                + "&inprop=url&lllang=en"
                + "&titles=" + tituloCod;

        String jsonStr = hacerGetHttp(queryUrl);
        JSONObject root = new JSONObject(jsonStr);
        JSONObject pages = root.getJSONObject("query").getJSONObject("pages");

        ResultadoWiki res = new ResultadoWiki();
        res.extracto = "Descripción no disponible en Wikipedia.";
        res.fullUrl = "https://es.wikipedia.org/wiki/" + tituloCod;

        Iterator<String> keys = pages.keys();
        if (keys.hasNext()) {
            JSONObject page = pages.getJSONObject(keys.next());
            res.faltante = page.has("missing");
            if (page.has("extract")) {
                String raw = page.getString("extract").trim();
                if (!raw.isEmpty()) res.extracto = raw;
            }
            if (page.has("thumbnail")) {
                res.thumbUrl = page.getJSONObject("thumbnail").optString("source", null);
            }
            if (page.has("fullurl")) {
                res.fullUrl = page.getString("fullurl");
            }
            if (page.has("langlinks")) {
                JSONArray langs = page.getJSONArray("langlinks");
                if (langs.length() > 0) {
                    res.enTitulo = langs.getJSONObject(0).optString("*", null);
                }
            }
        }
        return res;
    }

    private String consultarImagenEnWiki(String tituloEn) {
        if (tituloEn == null || tituloEn.trim().isEmpty()) return null;
        try {
            String tituloCod = URLEncoder.encode(tituloEn, "UTF-8");
            String queryUrl = API_EN_BASE
                    + "?action=query&format=json&redirects=1"
                    + "&prop=pageimages"
                    + "&piprop=thumbnail&pithumbsize=500&pilicense=any"
                    + "&titles=" + tituloCod;

            String jsonStr = hacerGetHttp(queryUrl);
            JSONObject root = new JSONObject(jsonStr);
            JSONObject pages = root.getJSONObject("query").getJSONObject("pages");
            Iterator<String> keys = pages.keys();
            if (keys.hasNext()) {
                JSONObject page = pages.getJSONObject(keys.next());
                if (page.has("thumbnail")) {
                    String src = page.getJSONObject("thumbnail").optString("source", null);
                    if (src != null && !src.isEmpty()) {
                        return src;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private String obtenerTituloInglesPersonaje(String nombre) {
        switch (nombre) {
            case "Finn el Humano": return "Finn the Human";
            case "Jake el Perro": return "Jake the Dog";
            case "Dulce Princesa": return "Princess Bubblegum";
            case "Marceline Abadeer": return "Marceline the Vampire Queen";
            case "Rey Helado": return "Ice King";
            case "BMO": return "BMO (Adventure Time)";
            case "Mordecai": return "Mordecai (Regular Show)";
            case "Rigby": return "Rigby (Regular Show)";
            case "Gumball Watterson": return "Gumball Watterson";
            case "Darwin Watterson": return "Darwin Watterson";
            case "Anais Watterson":
            case "Nicole Watterson":
            case "Richard Watterson": return "List of The Amazing World of Gumball characters";
            case "Bombón": return "Blossom (The Powerpuff Girls)";
            case "Burbuja": return "Bubbles (The Powerpuff Girls)";
            case "Bellota": return "Buttercup (The Powerpuff Girls)";
            case "Mojo Jojo": return "Mojo Jojo";
            default: return null;
        }
    }

    private String obtenerTituloInglesSerie(String serie) {
        switch (serie) {
            case "Hora de Aventura": return "Adventure Time";
            case "Ed, Edd y Eddy": return "Ed, Edd n Eddy";
            case "Un Show Más": return "Regular Show";
            case "El Increíble Mundo de Gumball": return "The Amazing World of Gumball";
            case "Las Chicas Superpoderosas": return "The Powerpuff Girls";
            case "Coraje, el perro cobarde": return "Courage the Cowardly Dog";
            case "El laboratorio de Dexter": return "Dexter's Laboratory";
            case "Los Chicos del Barrio": return "Codename: Kids Next Door";
            default: return serie;
        }
    }

    private List<Personaje> verificarEnServidorMediaWiki(List<Personaje> candidatos) throws Exception {
        StringBuilder titulos = new StringBuilder();
        for (int i = 0; i < Math.min(candidatos.size(), 15); i++) {
            if (i > 0) titulos.append("|");
            titulos.append(URLEncoder.encode(candidatos.get(i).wikiTitulo, "UTF-8"));
        }
        String checkUrl = API_ES_BASE + "?action=query&format=json&redirects=1&titles=" + titulos;
        String respuesta = hacerGetHttp(checkUrl);
        JSONObject obj = new JSONObject(respuesta);
        if (!obj.has("query")) {
            throw new IllegalStateException("Respuesta inválida de MediaWiki");
        }
        return candidatos;
    }

    private String hacerGetHttp(String urlString) throws Exception {
        URL url = new URL(urlString);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("GET");
        conn.setInstanceFollowRedirects(true);
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(10000);
        conn.setRequestProperty("User-Agent", "CartoonDexAndroid/1.0 (ProyectoAcademico; contacto@cartoondex.local)");

        int code = conn.getResponseCode();
        if (code != HttpURLConnection.HTTP_OK) {
            throw new RuntimeException("HTTP " + code);
        }

        BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) {
            sb.append(line);
        }
        reader.close();
        conn.disconnect();
        return sb.toString();
    }

    private Bitmap descargarBitmap(String imageUrl) {
        try {
            URL url = new URL(imageUrl);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setInstanceFollowRedirects(true);
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(10000);
            conn.setRequestProperty("User-Agent", "CartoonDexAndroid/1.0 (ProyectoAcademico; contacto@cartoondex.local)");
            conn.connect();
            if (conn.getResponseCode() == HttpURLConnection.HTTP_OK) {
                InputStream is = conn.getInputStream();
                Bitmap bmp = BitmapFactory.decodeStream(is);
                is.close();
                conn.disconnect();
                return bmp;
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private void guardarCacheLocal(List<Personaje> lista) {
        try {
            JSONArray array = new JSONArray();
            for (Personaje p : lista) {
                array.put(p.toJson());
            }
            File file = new File(context.getCacheDir(), CACHE_FILE);
            FileOutputStream fos = new FileOutputStream(file);
            fos.write(array.toString().getBytes(StandardCharsets.UTF_8));
            fos.close();
        } catch (Exception ignored) {
        }
    }

    private List<Personaje> leerCacheLocal() {
        List<Personaje> lista = new ArrayList<>();
        try {
            File file = new File(context.getCacheDir(), CACHE_FILE);
            if (!file.exists()) return lista;
            FileInputStream fis = new FileInputStream(file);
            byte[] data = new byte[(int) file.length()];
            int read = fis.read(data);
            fis.close();
            if (read <= 0) return lista;

            JSONArray array = new JSONArray(new String(data, StandardCharsets.UTF_8));
            for (int i = 0; i < array.length(); i++) {
                lista.add(Personaje.fromJson(array.getJSONObject(i)));
            }
        } catch (Exception ignored) {
        }
        return lista;
    }

    private List<Personaje> construirRosterCartoonNetwork() {
        List<Personaje> l = new ArrayList<>();
        int n = 1;
        l.add(new Personaje(n++, "Finn el Humano", "Hora de Aventura", "Finn el Humano"));
        l.add(new Personaje(n++, "Jake el Perro", "Hora de Aventura", "Jake el Perro"));
        l.add(new Personaje(n++, "Dulce Princesa", "Hora de Aventura", "Dulce Princesa"));
        l.add(new Personaje(n++, "Marceline Abadeer", "Hora de Aventura", "Marceline"));
        l.add(new Personaje(n++, "Rey Helado", "Hora de Aventura", "Rey Helado"));
        l.add(new Personaje(n++, "BMO", "Hora de Aventura", "BMO"));

        l.add(new Personaje(n++, "Ed, Edd y Eddy", "Ed, Edd y Eddy", "Ed, Edd y Eddy"));
        l.add(new Personaje(n++, "Ed", "Ed, Edd y Eddy", "Ed (Ed, Edd y Eddy)"));
        l.add(new Personaje(n++, "Edd (Doble D)", "Ed, Edd y Eddy", "Edd (Ed, Edd y Eddy)"));
        l.add(new Personaje(n++, "Eddy", "Ed, Edd y Eddy", "Eddy (Ed, Edd y Eddy)"));

        l.add(new Personaje(n++, "Mordecai", "Un Show Más", "Mordecai"));
        l.add(new Personaje(n++, "Rigby", "Un Show Más", "Rigby"));
        l.add(new Personaje(n++, "Benson", "Un Show Más", "Benson (Un Show Más)"));
        l.add(new Personaje(n++, "Skips", "Un Show Más", "Skips"));
        l.add(new Personaje(n++, "Papaleta", "Un Show Más", "Papaleta"));

        l.add(new Personaje(n++, "Gumball Watterson", "El Increíble Mundo de Gumball", "Gumball Watterson"));
        l.add(new Personaje(n++, "Darwin Watterson", "El Increíble Mundo de Gumball", "Darwin Watterson"));
        l.add(new Personaje(n++, "Anais Watterson", "El Increíble Mundo de Gumball", "Anais Watterson"));
        l.add(new Personaje(n++, "Nicole Watterson", "El Increíble Mundo de Gumball", "Nicole Watterson"));
        l.add(new Personaje(n++, "Richard Watterson", "El Increíble Mundo de Gumball", "Richard Watterson"));

        l.add(new Personaje(n++, "Las Chicas Superpoderosas", "Las Chicas Superpoderosas", "The Powerpuff Girls"));
        l.add(new Personaje(n++, "Bombón", "Las Chicas Superpoderosas", "Bombón (The Powerpuff Girls)"));
        l.add(new Personaje(n++, "Burbuja", "Las Chicas Superpoderosas", "Burbuja (The Powerpuff Girls)"));
        l.add(new Personaje(n++, "Bellota", "Las Chicas Superpoderosas", "Bellota (The Powerpuff Girls)"));
        l.add(new Personaje(n++, "Mojo Jojo", "Las Chicas Superpoderosas", "Mojo Jojo"));

        l.add(new Personaje(n++, "Coraje, el perro cobarde", "Coraje, el perro cobarde", "Courage the Cowardly Dog"));
        l.add(new Personaje(n++, "Dexter", "El laboratorio de Dexter", "Dexter's Laboratory"));

        l.add(new Personaje(n++, "Los Chicos del Barrio (Sector V)", "Los Chicos del Barrio", "Codename: Kids Next Door"));
        l.add(new Personaje(n++, "Número 1 (Miguel One)", "Los Chicos del Barrio", "Número 1 (Codename: Kids Next Door)"));
        l.add(new Personaje(n++, "Número 2 (Guillermo)", "Los Chicos del Barrio", "Número 2 (Codename: Kids Next Door)"));
        l.add(new Personaje(n++, "Número 3 (Kuki Kiut)", "Los Chicos del Barrio", "Número 3 (Codename: Kids Next Door)"));
        l.add(new Personaje(n++, "Número 4 (Güero Torres)", "Los Chicos del Barrio", "Número 4 (Codename: Kids Next Door)"));
        l.add(new Personaje(n, "Número 5 (Abigail Lincoln)", "Los Chicos del Barrio", "Número 5 (Codename: Kids Next Door)"));
        return l;
    }
}
package com.example.cartoondex;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.ImageView;
import android.widget.PopupWindow;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends AppCompatActivity {

    private MaterialToolbar toolbar;
    private TextInputEditText etBuscar;
    private MaterialButton btnBuscar;
    private Spinner spinnerSerie;
    private Spinner spinnerPersonaje;
    private MaterialButton btnVerFicha;
    private LinearProgressIndicator progressCatalogo;
    private TextView tvEstado;
    private TextView tvCacheInfo;
    private MaterialButton btnReintentar;

    private CartoonWikiCliente wikiCliente;
    private final List<Personaje> listaCompleta = new ArrayList<>();
    private final List<Personaje> listaFiltrada = new ArrayList<>();
    private final List<String> listaSeries = new ArrayList<>();

    private ArrayAdapter<String> serieAdapter;
    private PersonajeSpinnerAdapter personajeAdapter;

    private boolean ignorarSeleccionPersonaje = false;
    private String ultimaConsulta = "";
    private int indiceUltimaBusqueda = -1;
    private PopupWindow popupActual;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.rootMain), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        inicializarVistas();
        configurarEventos();

        wikiCliente = new CartoonWikiCliente(this);
        cargarCatalogo(false);
    }

    private void inicializarVistas() {
        toolbar = findViewById(R.id.toolbar);
        etBuscar = findViewById(R.id.etBuscar);
        btnBuscar = findViewById(R.id.btnBuscar);
        spinnerSerie = findViewById(R.id.spinnerSerie);
        spinnerPersonaje = findViewById(R.id.spinnerPersonaje);
        btnVerFicha = findViewById(R.id.btnVerFicha);
        progressCatalogo = findViewById(R.id.progressCatalogo);
        tvEstado = findViewById(R.id.tvEstado);
        tvCacheInfo = findViewById(R.id.tvCacheInfo);
        btnReintentar = findViewById(R.id.btnReintentar);

        serieAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, listaSeries);
        serieAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerSerie.setAdapter(serieAdapter);

        personajeAdapter = new PersonajeSpinnerAdapter(this, listaFiltrada);
        spinnerPersonaje.setAdapter(personajeAdapter);
    }

    private void configurarEventos() {
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_recargar) {
                Toast.makeText(this, "Sincronizando con Wikipedia...", Toast.LENGTH_SHORT).show();
                cargarCatalogo(true);
                return true;
            }
            return false;
        });

        btnBuscar.setOnClickListener(v -> ejecutarBusqueda());

        etBuscar.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                ejecutarBusqueda();
                return true;
            }
            return false;
        });

        spinnerSerie.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (listaSeries.isEmpty()) return;
                filtrarPorSerie(listaSeries.get(position));
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        spinnerPersonaje.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (ignorarSeleccionPersonaje) {
                    ignorarSeleccionPersonaje = false;
                    return;
                }
                if (position >= 0 && position < listaFiltrada.size()) {
                    mostrarFichaPopup(listaFiltrada.get(position));
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        btnVerFicha.setOnClickListener(v -> {
            int pos = spinnerPersonaje.getSelectedItemPosition();
            if (pos >= 0 && pos < listaFiltrada.size()) {
                mostrarFichaPopup(listaFiltrada.get(pos));
            } else {
                Toast.makeText(this, "Selecciona un personaje primero", Toast.LENGTH_SHORT).show();
            }
        });

        btnReintentar.setOnClickListener(v -> cargarCatalogo(true));
    }

    private void cargarCatalogo(boolean forzarServidor) {
        progressCatalogo.setVisibility(View.VISIBLE);
        btnReintentar.setVisibility(View.GONE);
        tvEstado.setText(forzarServidor ? "Descargando catálogo desde MediaWiki..." : "Cargando catálogo...");

        wikiCliente.cargarCatalogo(forzarServidor, new CartoonWikiCliente.CatalogoCallback() {
            @Override
            public void onExito(List<Personaje> personajes, boolean desdeCache, String fechaSync) {
                progressCatalogo.setVisibility(View.GONE);
                listaCompleta.clear();
                listaCompleta.addAll(personajes);

                Set<String> seriesUnicas = new LinkedHashSet<>();
                seriesUnicas.add("Todas las series (" + personajes.size() + ")");
                for (Personaje p : personajes) {
                    seriesUnicas.add(p.serie);
                }

                listaSeries.clear();
                listaSeries.addAll(seriesUnicas);
                serieAdapter.notifyDataSetChanged();

                ignorarSeleccionPersonaje = true;
                spinnerSerie.setSelection(0, false);
                filtrarPorSerie(listaSeries.get(0));

                toolbar.setSubtitle(personajes.size() + " personajes disponibles");
                tvEstado.setText("Catálogo listo. Selecciona una serie o busca por nombre / número.");
                tvCacheInfo.setText((desdeCache ? "Origen: Caché local · " : "Origen: Servidor MediaWiki · ")
                        + "Última sync: " + fechaSync);
            }

            @Override
            public void onError(String mensaje) {
                progressCatalogo.setVisibility(View.GONE);
                btnReintentar.setVisibility(View.VISIBLE);
                toolbar.setSubtitle("Sin conexión");
                tvEstado.setText(mensaje);
                tvCacheInfo.setText("Caché local: vacía");
            }
        });
    }

    private void filtrarPorSerie(String serieSeleccionada) {
        listaFiltrada.clear();
        boolean todas = serieSeleccionada.startsWith("Todas las series");
        for (Personaje p : listaCompleta) {
            if (todas || p.serie.equals(serieSeleccionada)) {
                listaFiltrada.add(p);
            }
        }
        ignorarSeleccionPersonaje = true;
        personajeAdapter.notifyDataSetChanged();
        if (!listaFiltrada.isEmpty()) {
            spinnerPersonaje.setSelection(0, false);
        }
    }

    private void ejecutarBusqueda() {
        ocultarTeclado();
        if (listaCompleta.isEmpty()) {
            Toast.makeText(this, "Espera a que cargue el catálogo", Toast.LENGTH_SHORT).show();
            return;
        }

        String texto = etBuscar.getText() != null ? etBuscar.getText().toString().trim() : "";
        if (texto.isEmpty()) {
            Toast.makeText(this, "Escribe un nombre o número (ej. Finn, 12)", Toast.LENGTH_SHORT).show();
            return;
        }

        String consultaNorm = normalizarTexto(texto);
        String soloDigitos = consultaNorm.replaceAll("[^0-9]", "");
        int numeroBuscado = -1;
        if (!soloDigitos.isEmpty() && soloDigitos.length() == consultaNorm.replace("#", "").length()) {
            try {
                numeroBuscado = Integer.parseInt(soloDigitos);
            } catch (NumberFormatException ignored) {
            }
        }

        List<Integer> coincidencias = new ArrayList<>();
        for (int i = 0; i < listaCompleta.size(); i++) {
            Personaje p = listaCompleta.get(i);
            if (numeroBuscado != -1 && p.numero == numeroBuscado) {
                coincidencias.add(i);
            } else if (normalizarTexto(p.nombre).contains(consultaNorm)
                    || normalizarTexto(p.serie).contains(consultaNorm)) {
                coincidencias.add(i);
            }
        }

        if (coincidencias.isEmpty()) {
            Toast.makeText(this, "Sin coincidencias para \"" + texto + "\"", Toast.LENGTH_SHORT).show();
            return;
        }

        if (consultaNorm.equals(ultimaConsulta)) {
            indiceUltimaBusqueda = (indiceUltimaBusqueda + 1) % coincidencias.size();
        } else {
            ultimaConsulta = consultaNorm;
            indiceUltimaBusqueda = 0;
        }

        Personaje encontrado = listaCompleta.get(coincidencias.get(indiceUltimaBusqueda));

        if (!listaSeries.isEmpty() && spinnerSerie.getSelectedItemPosition() != 0) {
            spinnerSerie.setSelection(0, false);
            filtrarPorSerie(listaSeries.get(0));
        }

        int posEnFiltrada = -1;
        for (int i = 0; i < listaFiltrada.size(); i++) {
            if (listaFiltrada.get(i).numero == encontrado.numero) {
                posEnFiltrada = i;
                break;
            }
        }

        if (posEnFiltrada >= 0) {
            ignorarSeleccionPersonaje = true;
            spinnerPersonaje.setSelection(posEnFiltrada, false);
        }

        if (coincidencias.size() > 1) {
            Toast.makeText(this, "Coincidencia " + (indiceUltimaBusqueda + 1) + " de " + coincidencias.size(), Toast.LENGTH_SHORT).show();
        }

        mostrarFichaPopup(encontrado);
    }

    private void mostrarFichaPopup(Personaje personaje) {
        if (popupActual != null && popupActual.isShowing()) {
            popupActual.dismiss();
        }

        View popupView = LayoutInflater.from(this).inflate(R.layout.popup_personaje, null);

        ImageView ivFoto = popupView.findViewById(R.id.ivPopupFoto);
        TextView tvNumero = popupView.findViewById(R.id.tvPopupNumero);
        TextView tvNombre = popupView.findViewById(R.id.tvPopupNombre);
        Chip chipSerie = popupView.findViewById(R.id.chipPopupSerie);
        LinearProgressIndicator progressPopup = popupView.findViewById(R.id.progressPopup);
        TextView tvDescripcion = popupView.findViewById(R.id.tvPopupDescripcion);
        MaterialButton btnVerWikipedia = popupView.findViewById(R.id.btnVerWikipedia);

        tvNumero.setText(personaje.getNumeroFormateado());
        tvNombre.setText(personaje.nombre);
        chipSerie.setText(personaje.serie);
        aplicarEstiloChipSerie(chipSerie, personaje.serie);

        final String[] urlDestino = {"https://es.wikipedia.org/wiki/" + Uri.encode(personaje.wikiTitulo)};
        btnVerWikipedia.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(urlDestino[0]));
            startActivity(intent);
        });

        int anchoPopup = (int) (getResources().getDisplayMetrics().widthPixels * 0.92f);
        popupActual = new PopupWindow(popupView, anchoPopup, ViewGroup.LayoutParams.WRAP_CONTENT, true);
        popupActual.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popupActual.setElevation(16f);
        popupActual.setOutsideTouchable(true);
        popupActual.showAtLocation(findViewById(R.id.rootMain), Gravity.CENTER, 0, 0);

        wikiCliente.obtenerDetallePersonaje(personaje, new CartoonWikiCliente.DetalleCallback() {
            @Override
            public void onDetalleCargado(String extracto, Bitmap imagen, String urlWikipedia) {
                if (popupActual == null || !popupActual.isShowing()) return;
                progressPopup.setVisibility(View.GONE);
                tvDescripcion.setText(extracto);
                if (urlWikipedia != null) {
                    urlDestino[0] = urlWikipedia;
                }
                if (imagen != null) {
                    ivFoto.setImageBitmap(imagen);
                }
            }

            @Override
            public void onError(String mensaje) {
                if (popupActual == null || !popupActual.isShowing()) return;
                progressPopup.setVisibility(View.GONE);
                tvDescripcion.setText(mensaje);
            }
        });
    }

    private void aplicarEstiloChipSerie(Chip chip, String serie) {
        int attrFondo;
        int attrTexto;

        switch (serie) {
            case "Hora de Aventura":
            case "El Increíble Mundo de Gumball":
            case "Las Chicas Superpoderosas":
                attrFondo = com.google.android.material.R.attr.colorPrimaryContainer;
                attrTexto = com.google.android.material.R.attr.colorOnPrimaryContainer;
                break;
            case "Ed, Edd y Eddy":
            case "Un Show Más":
            case "El laboratorio de Dexter":
                attrFondo = com.google.android.material.R.attr.colorSecondaryContainer;
                attrTexto = com.google.android.material.R.attr.colorOnSecondaryContainer;
                break;
            default:
                attrFondo = com.google.android.material.R.attr.colorTertiaryContainer;
                attrTexto = com.google.android.material.R.attr.colorOnTertiaryContainer;
                break;
        }

        int colorFondo = MaterialColors.getColor(chip, attrFondo);
        int colorTexto = MaterialColors.getColor(chip, attrTexto);
        chip.setChipBackgroundColor(ColorStateList.valueOf(colorFondo));
        chip.setTextColor(colorTexto);
    }

    private String normalizarTexto(String entrada) {
        String sinAcentos = Normalizer.normalize(entrada, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        return sinAcentos.toLowerCase(Locale.ROOT).trim();
    }

    private void ocultarTeclado() {
        View view = getCurrentFocus();
        if (view != null) {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
            }
        }
    }
}
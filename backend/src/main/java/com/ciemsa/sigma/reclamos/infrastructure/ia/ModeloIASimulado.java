package com.ciemsa.sigma.reclamos.infrastructure.ia;

import com.ciemsa.sigma.reclamos.domain.ConsultaModelo;
import com.ciemsa.sigma.reclamos.domain.ConsultaPropuesta;
import com.ciemsa.sigma.reclamos.domain.ConsultaPropuesta.Candidata;
import com.ciemsa.sigma.reclamos.domain.ModeloIA;
import com.ciemsa.sigma.reclamos.domain.RespuestaModelo;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Modelo de mentira para desarrollo, la demo y los tests (#184): con reglas fijas, así el mismo
 * texto da siempre lo mismo, y sin costo. Reconoce rutas, códigos, calles y las fallas más comunes,
 * y propone solo entre las categorías y las candidatas que recibe (#185).
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "sigma.ia.proveedor", havingValue = "simulado")
public class ModeloIASimulado implements ModeloIA {

  private static final int OPCIONES =
      Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS;

  /** «DEV-004», «Ruta 5 y 48», «Ruta 9, km 26». */
  private static final Pattern INSTALACION =
      Pattern.compile(
          "\\b[a-z]{2,6}-\\d{1,6}\\b"
              + "|\\bruta\\s*\\d+(?:\\s*,?\\s*(?:(?:y|con)\\s+)?(?:(?:ruta|km|kil[oó]metro)\\s*)?\\d+)*",
          OPCIONES);

  private static final Pattern DIRECCION =
      Pattern.compile("\\b(?:calle|avenida|av\\.|camino|bulevar|rambla)\\s+[^,.;\\n]+", OPCIONES);

  private static final Pattern FALLA =
      Pattern.compile(
          "\\bno\\s+(?:anda|funciona|prende|enciende|cambia)|\\bapagad[oa]|\\brot[oa]\\b|\\btitila"
              + "|\\bintermitente|\\bquemad[oa]|\\bchoca|\\bca[ií]d[oa]|\\btorcid[oa]|\\btrabad[oa]",
          OPCIONES);

  private static final String NO_PRENDE = "no\\s+(?:prende|enciende|anda|funciona)";
  private static final String UNA_LUZ = "(?:l[aá]mpara|foco|roja|amarilla|verde)";

  /**
   * Una falla que se reconoce por palabras y el nombre de su categoría en el catálogo de prueba.
   */
  private record Falla(String categoria, Pattern palabras) {}

  /**
   * En orden: lo que reconoce una no lo mira la siguiente, así «la roja está apagada» es la lámpara
   * y no el semáforo entero.
   */
  private static final List<Falla> FALLAS =
      List.of(
          falla(
              "Lámpara quemada",
              "\\b%2$s\\b[^.;]{0,30}\\b(?:quemad[oa]|apagad[oa]|%1$s)"
                  + "|\\b%1$s\\s+(?:la\\s+)?(?:luz\\s+)?%2$s\\b"
                  + "|\\bquemad[oa]"),
          falla(
              "Semáforo apagado",
              "\\bapagad[oa]s?\\b|\\b%1$s\\s+(?:ninguna|nada)\\b|\\bsin\\s+luz\\b"),
          falla(
              "Falla de sincronización",
              "\\bsincroni|\\bdescoordinad|\\ba\\s+la\\s+vez\\b|\\bal\\s+mismo\\s+tiempo\\b"),
          falla("Pulsador peatonal roto", "\\bpulsador|\\bbot[oó]n\\b"),
          falla(
              "Daño en estructura", "\\bchoc(?:aron|ó|ad[oa])\\b|\\btorcid[oa]|\\bca[ií]d[oa]\\b"));

  /** Son fallas claras que no entran en ninguna de las anteriores. */
  private static final Falla OTRA =
      falla("Otra", "\\bcables?\\b|\\bruidos?\\b|\\bzumb|\\btablero\\b");

  private static final Pattern RUTA = Pattern.compile("\\bruta\\s*(\\d+)\\b", OPCIONES);
  private static final Pattern KILOMETRO =
      Pattern.compile("\\b(?:km|kil[oó]metros?)\\s*(\\d+)\\b", OPCIONES);

  /** Hasta acá, la única cercana se propone sin que la persona la nombre. */
  private static final long METROS_AL_LADO = 150;

  /** Aproximación habitual, para que el gasto simulado se parezca a uno real. */
  private static final int CARACTERES_POR_TOKEN = 4;

  private final JsonMapper json;

  @Override
  public RespuestaModelo interpretar(ConsultaModelo consulta) {
    String texto = consulta.texto();
    Map<String, String> datos = new LinkedHashMap<>();
    datos.put("instalacion", primera(INSTALACION, texto));
    datos.put("direccion", primera(DIRECCION, texto));
    datos.put("quePaso", FALLA.matcher(texto).find() ? texto : null);
    String respuesta = json.writeValueAsString(datos);
    return new RespuestaModelo(respuesta, tokens(texto), tokens(respuesta));
  }

  @Override
  public RespuestaModelo proponer(ConsultaPropuesta consulta) {
    String texto =
        consulta.direccion() == null
            ? consulta.descripcion()
            : consulta.descripcion() + "\n" + consulta.direccion();
    Map<String, String> datos = new LinkedHashMap<>();
    datos.put("categoria", categoria(consulta.descripcion(), consulta.categorias()));
    datos.put("codigoInstalacion", instalacion(texto, consulta.instalaciones()));
    String respuesta = json.writeValueAsString(datos);
    return new RespuestaModelo(respuesta, tokens(texto + consulta.categorias()), tokens(respuesta));
  }

  /** Null si no reconoce ninguna falla o si reconoce más de una. */
  private static String categoria(String descripcion, List<String> recibidas) {
    String resto = descripcion;
    List<String> reconocidas = new ArrayList<>();
    for (Falla falla : FALLAS) {
      Matcher encontrada = falla.palabras().matcher(resto);
      if (encontrada.find()) {
        reconocidas.add(falla.categoria());
        resto = encontrada.replaceAll(" ");
      }
    }
    if (reconocidas.isEmpty() && OTRA.palabras().matcher(resto).find()) {
      reconocidas.add(OTRA.categoria());
    }
    return reconocidas.size() == 1
        ? recibidas.stream()
            .filter(reconocidas.getFirst()::equalsIgnoreCase)
            .findFirst()
            .orElse(null)
        : null;
  }

  /** Por la ruta y el kilómetro, si la persona los dijo; si no, la que está al lado. */
  private static String instalacion(String texto, List<Candidata> candidatas) {
    Set<String> rutas = numeros(RUTA, texto);
    Set<String> kilometros = numeros(KILOMETRO, texto);
    if (!rutas.isEmpty() && !kilometros.isEmpty()) {
      List<Candidata> nombradas =
          candidatas.stream()
              .filter(c -> coincide(RUTA, rutas, c) && coincide(KILOMETRO, kilometros, c))
              .toList();
      return nombradas.size() == 1 ? nombradas.getFirst().codigo() : null;
    }
    List<Candidata> cercanas =
        candidatas.stream()
            .filter(c -> c.metros() != null)
            .sorted(Comparator.comparingLong(Candidata::metros))
            .toList();
    if (cercanas.isEmpty() || cercanas.getFirst().metros() > METROS_AL_LADO) {
      return null;
    }
    boolean unica =
        cercanas.size() == 1 || cercanas.get(1).metros() >= 2 * cercanas.getFirst().metros();
    return unica ? cercanas.getFirst().codigo() : null;
  }

  private static boolean coincide(Pattern patron, Set<String> buscados, Candidata candidata) {
    String datos = candidata.nombre() + "\n" + candidata.ruta() + "\n" + candidata.direccion();
    return !Collections.disjoint(buscados, numeros(patron, datos));
  }

  private static Set<String> numeros(Pattern patron, String texto) {
    return patron.matcher(texto).results().map(r -> r.group(1)).collect(Collectors.toSet());
  }

  private static Falla falla(String categoria, String palabras) {
    return new Falla(categoria, Pattern.compile(palabras.formatted(NO_PRENDE, UNA_LUZ), OPCIONES));
  }

  private static String primera(Pattern patron, String texto) {
    Matcher encontrado = patron.matcher(texto);
    return encontrado.find() ? encontrado.group().strip() : null;
  }

  private static long tokens(String texto) {
    return Math.ceilDiv(texto.length(), CARACTERES_POR_TOKEN);
  }
}

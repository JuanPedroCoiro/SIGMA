package com.ciemsa.sigma.activos;

import java.text.Normalizer;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Encuentra las instalaciones que nombra una persona en un mensaje (#184): «Ruta 5 y 48» es «Ruta 5
 * y Ruta 48», y «5» no es «35». Compara palabras enteras, sin mayúsculas ni tildes; las letras y
 * los números pegados cuentan aparte («km26»).
 */
final class BusquedaPorPalabras {

  private static final Pattern PALABRA = Pattern.compile("[a-z]+|\\d+");

  /**
   * No ayudan a distinguir un cruce de otro: artículos y el relleno de una respuesta normal («es en
   * la Ruta 9», «queda en…»). Se ignoran solo en lo que escribe la persona; si no escribió nada
   * más, no hay resultados.
   */
  private static final Set<String> SIN_SIGNIFICADO =
      Set.of(
          "a",
          "al",
          "altura",
          "con",
          "creo",
          "cruce",
          "de",
          "del",
          "donde",
          "e",
          "el",
          "en",
          "encuentra",
          "entre",
          "es",
          "esq",
          "esquina",
          "esta",
          "estan",
          "estoy",
          "hola",
          "la",
          "las",
          "los",
          "por",
          "que",
          "queda",
          "quedan",
          "se",
          "semaforo",
          "semaforos",
          "seria",
          "ubicada",
          "ubicado",
          "un",
          "una",
          "y");

  private static final Map<String, String> ABREVIATURAS =
      Map.of("kilometro", "km", "kilometros", "km", "kms", "km", "avenida", "av", "avda", "av");

  private BusquedaPorPalabras() {}

  static List<Instalacion> buscar(List<Instalacion> instalaciones, String texto) {
    List<Instalacion> porCodigo = buscarPorCodigo(instalaciones, texto);
    if (!porCodigo.isEmpty()) {
      return porCodigo;
    }
    Set<String> buscadas = significativas(texto);
    if (buscadas.isEmpty()) {
      return List.of();
    }
    return instalaciones.stream().filter(i -> palabras(i).containsAll(buscadas)).toList();
  }

  /**
   * El código escrito en cualquier parte del texto, con o sin guiones: «DEV-004», «dev 004». Un
   * código de solo números o solo letras vale únicamente si es todo el texto: «5» puede ser una
   * ruta.
   */
  static List<Instalacion> buscarPorCodigo(List<Instalacion> instalaciones, String texto) {
    List<String> palabras = palabras(texto);
    return instalaciones.stream()
        .filter(i -> nombraElCodigo(palabras, palabras(i.getCodigo())))
        .toList();
  }

  static String sinTildes(String texto) {
    return Normalizer.normalize(texto, Normalizer.Form.NFD)
        .replaceAll("\\p{M}", "")
        .toLowerCase(Locale.ROOT);
  }

  private static boolean nombraElCodigo(List<String> texto, List<String> codigo) {
    if (codigo.isEmpty()) {
      return false;
    }
    boolean combinado =
        codigo.stream().anyMatch(p -> Character.isDigit(p.charAt(0)))
            && codigo.stream().anyMatch(p -> !Character.isDigit(p.charAt(0)));
    if (!combinado) {
      return texto.equals(codigo);
    }
    return Collections.indexOfSubList(texto, codigo) >= 0;
  }

  private static Set<String> significativas(String texto) {
    return palabras(texto).stream()
        .filter(palabra -> !SIN_SIGNIFICADO.contains(palabra))
        .collect(Collectors.toSet());
  }

  private static Set<String> palabras(Instalacion i) {
    return Stream.of(i.getCodigo(), i.getNombre(), i.getRutaZona(), i.getDireccion())
        .filter(Objects::nonNull)
        .flatMap(campo -> palabras(campo).stream())
        .collect(Collectors.toCollection(HashSet::new));
  }

  private static List<String> palabras(String texto) {
    return PALABRA
        .matcher(sinTildes(texto))
        .results()
        .map(MatchResult::group)
        .map(palabra -> ABREVIATURAS.getOrDefault(palabra, palabra))
        .toList();
  }
}

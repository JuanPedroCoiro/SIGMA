package com.ciemsa.sigma.reclamos.application;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

/**
 * Reconoce un «gracias» o un «ok» después de confirmar (#184), para no abrir otro reclamo. Solo si
 * todas las palabras son de cortesía: «gracias, hay otro roto en Ruta 8» no lo es.
 */
final class MensajeCortesia {

  private static final Pattern PALABRA = Pattern.compile("[\\p{L}\\p{N}]+");

  /** Al menos una de estas: «buenas tardes» solo puede ser el saludo de un reclamo nuevo. */
  private static final Set<String> CIERRES =
      Set.of(
          "gracias",
          "ok",
          "okey",
          "oka",
          "dale",
          "listo",
          "perfecto",
          "genial",
          "barbaro",
          "buenisimo",
          "excelente",
          "joya",
          "chau",
          "saludos",
          "adios");

  private static final Set<String> ACOMPANAN =
      Set.of(
          "muchas",
          "muchisimas",
          "mil",
          "de",
          "nada",
          "hasta",
          "luego",
          "muy",
          "amable",
          "amables",
          "bien",
          "bueno",
          "buen",
          "buena",
          "buenas",
          "buenos",
          "dia",
          "dias",
          "tarde",
          "tardes",
          "noche",
          "noches",
          "igualmente",
          "a",
          "ustedes",
          "vos",
          "por",
          "todo",
          "la",
          "ayuda",
          "no");

  private static final Set<Integer> EMOJIS =
      Set.of(0x1F44D, 0x1F64F, 0x1F44C, 0x1F64C, 0x1F60A, 0x1F600, 0x1F642, 0x2764);

  private MensajeCortesia() {}

  static boolean es(String texto) {
    String simple =
        Normalizer.normalize(texto, Normalizer.Form.NFD)
            .replaceAll("\\p{M}", "")
            .toLowerCase(Locale.ROOT);
    List<String> palabras = PALABRA.matcher(simple).results().map(MatchResult::group).toList();
    if (palabras.isEmpty()) {
      return texto.codePoints().anyMatch(EMOJIS::contains);
    }
    return palabras.stream().anyMatch(CIERRES::contains)
        && palabras.stream().allMatch(p -> CIERRES.contains(p) || ACOMPANAN.contains(p));
  }
}

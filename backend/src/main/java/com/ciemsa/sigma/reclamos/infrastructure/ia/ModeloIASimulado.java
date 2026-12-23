package com.ciemsa.sigma.reclamos.infrastructure.ia;

import com.ciemsa.sigma.reclamos.domain.ConsultaModelo;
import com.ciemsa.sigma.reclamos.domain.ModeloIA;
import com.ciemsa.sigma.reclamos.domain.RespuestaModelo;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Modelo de mentira para desarrollo, la demo y los tests (#184): con reglas fijas, así el mismo
 * texto da siempre lo mismo, y sin costo. Reconoce rutas, códigos, calles y las fallas más comunes.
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

  private static String primera(Pattern patron, String texto) {
    Matcher encontrado = patron.matcher(texto);
    return encontrado.find() ? encontrado.group().strip() : null;
  }

  private static long tokens(String texto) {
    return Math.ceilDiv(texto.length(), CARACTERES_POR_TOKEN);
  }
}

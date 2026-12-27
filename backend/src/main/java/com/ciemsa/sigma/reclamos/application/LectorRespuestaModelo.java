package com.ciemsa.sigma.reclamos.application;

import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Valida la respuesta del modelo (#184), la misma regla para todos los proveedores y las dos
 * operaciones: un objeto JSON solo con los campos conocidos, cada uno texto o null y con su largo.
 * Si algo no cumple, se descarta entera.
 */
@Component
@RequiredArgsConstructor
class LectorRespuestaModelo {

  private static final String INSTALACION = "instalacion";
  private static final String DIRECCION = "direccion";
  private static final String QUE_PASO = "quePaso";
  private static final String CATEGORIA = "categoria";
  private static final String CODIGO_INSTALACION = "codigoInstalacion";

  private static final int LARGO_CORTO = 200;
  private static final int LARGO_QUE_PASO = 4096;

  /** Cada campo admitido con su largo máximo. */
  private static final Map<String, Integer> INTERPRETACION =
      Map.of(INSTALACION, LARGO_CORTO, DIRECCION, LARGO_CORTO, QUE_PASO, LARGO_QUE_PASO);

  private static final Map<String, Integer> PROPUESTA =
      Map.of(CATEGORIA, LARGO_CORTO, CODIGO_INSTALACION, LARGO_CORTO);

  private final JsonMapper json;

  Optional<DatosInterpretados> leer(String respuesta) {
    return objeto(respuesta, INTERPRETACION)
        .map(
            datos ->
                new DatosInterpretados(
                    texto(datos.path(INSTALACION)),
                    texto(datos.path(DIRECCION)),
                    texto(datos.path(QUE_PASO))));
  }

  /** Solo el formato: que los valores sean de los que se mandaron lo controla quien llama. */
  Optional<PropuestaModelo> leerPropuesta(String respuesta) {
    return objeto(respuesta, PROPUESTA)
        .map(
            datos ->
                new PropuestaModelo(
                    texto(datos.path(CATEGORIA)), texto(datos.path(CODIGO_INSTALACION))));
  }

  private Optional<JsonNode> objeto(String respuesta, Map<String, Integer> campos) {
    if (respuesta == null) {
      return Optional.empty();
    }
    JsonNode datos;
    try {
      datos = json.readTree(respuesta);
    } catch (JacksonException ex) {
      return Optional.empty();
    }
    if (datos == null
        || !datos.isObject()
        || !campos.keySet().containsAll(datos.propertyNames())
        || !campos.entrySet().stream()
            .allMatch(campo -> valido(datos.path(campo.getKey()), campo.getValue()))) {
      return Optional.empty();
    }
    return Optional.of(datos);
  }

  private static boolean valido(JsonNode campo, int largo) {
    return campo.isMissingNode()
        || campo.isNull()
        || (campo.isString() && campo.asString().length() <= largo);
  }

  private static String texto(JsonNode campo) {
    return campo.isString() && !campo.asString().isBlank() ? campo.asString().strip() : null;
  }
}

package com.ciemsa.sigma.reclamos.application;

import java.util.Collection;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Valida la respuesta del modelo (#184), la misma regla para todos los proveedores: un objeto JSON
 * solo con los tres campos conocidos, cada uno texto o null y con su largo. Si algo no cumple, se
 * descarta entera.
 */
@Component
@RequiredArgsConstructor
class LectorRespuestaModelo {

  private static final String INSTALACION = "instalacion";
  private static final String DIRECCION = "direccion";
  private static final String QUE_PASO = "quePaso";
  private static final Set<String> CAMPOS = Set.of(INSTALACION, DIRECCION, QUE_PASO);

  private static final int LARGO_LUGAR = 200;
  private static final int LARGO_QUE_PASO = 4096;

  private final JsonMapper json;

  Optional<DatosInterpretados> leer(String respuesta) {
    if (respuesta == null) {
      return Optional.empty();
    }
    JsonNode datos;
    try {
      datos = json.readTree(respuesta);
    } catch (JacksonException ex) {
      return Optional.empty();
    }
    if (datos == null || !datos.isObject() || !conocidos(datos.propertyNames())) {
      return Optional.empty();
    }
    if (!valido(datos.path(INSTALACION), LARGO_LUGAR)
        || !valido(datos.path(DIRECCION), LARGO_LUGAR)
        || !valido(datos.path(QUE_PASO), LARGO_QUE_PASO)) {
      return Optional.empty();
    }
    return Optional.of(
        new DatosInterpretados(
            texto(datos.path(INSTALACION)),
            texto(datos.path(DIRECCION)),
            texto(datos.path(QUE_PASO))));
  }

  private static boolean conocidos(Collection<String> campos) {
    return CAMPOS.containsAll(campos);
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

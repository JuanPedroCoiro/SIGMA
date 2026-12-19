package com.ciemsa.sigma.reclamos.domain;

/**
 * Lo que propuso la IA (RF-32), tal como estaba al decidir: va a la bitácora junto con la decisión
 * de la persona, para poder comparar. Cualquiera de los tres puede ser null (la IA no respondió).
 */
public record PropuestaIa(Long idCategoriaFalla, Long idInstalacion, Boolean fotoEsSemaforo) {

  public static PropuestaIa de(Reclamo reclamo) {
    return new PropuestaIa(
        reclamo.getIdCategoriaFallaPropuesta(),
        reclamo.getIdInstalacionPropuesta(),
        reclamo.getFotoEsSemaforo());
  }
}

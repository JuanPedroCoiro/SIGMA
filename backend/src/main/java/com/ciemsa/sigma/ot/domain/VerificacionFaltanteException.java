package com.ciemsa.sigma.ot.domain;

import com.ciemsa.sigma.shared.domain.ConflictoException;

/**
 * La OT no tiene una verificación «comunica» (HU-09, CU-5 3b) (409). No impide validar: la Jefatura
 * indica el motivo y vuelve a pedir con {@code motivoSinVerificacion}.
 */
public class VerificacionFaltanteException extends ConflictoException {

  public VerificacionFaltanteException() {
    super(
        "verificacion-faltante",
        "El Operador no verificó que el cruce comunique. Indicá el motivo para validarla igual.");
  }
}

package com.ciemsa.sigma.reclamos.application;

import com.ciemsa.sigma.reclamos.domain.FotoRecibida;

/** El resultado de bajar una foto del canal: la foto, o el texto que explica por qué no se pudo. */
record FotoBajada(FotoRecibida foto, String problema) {

  static FotoBajada lista(FotoRecibida foto) {
    return new FotoBajada(foto, null);
  }

  static FotoBajada fallida(String problema) {
    return new FotoBajada(null, problema);
  }
}

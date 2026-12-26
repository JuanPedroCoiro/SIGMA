package com.ciemsa.sigma.reclamos.application;

import com.ciemsa.sigma.reclamos.domain.AutorMensaje;
import com.ciemsa.sigma.reclamos.domain.CanalReclamo;
import com.ciemsa.sigma.reclamos.domain.EstadoReclamo;
import com.ciemsa.sigma.reclamos.domain.MensajeReclamo;
import com.ciemsa.sigma.reclamos.domain.TipoMensaje;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Detalle de un reclamo para decidir (CU-23 paso 10): la conversación, las fotos, dónde es y la
 * propuesta de la IA. Sin el id del chat: es un dato personal y el Operador no lo necesita.
 */
public record ReclamoDetalle(
    Long id,
    String numero,
    CanalReclamo canal,
    EstadoReclamo estado,
    Instant confirmadoEn,
    String descripcion,
    InstalacionReclamo instalacion,
    BigDecimal latitud,
    BigDecimal longitud,
    String direccion,
    Propuesta propuesta,
    List<Mensaje> mensajes,
    List<Long> idsFotos,
    IncidenteGenerado incidente) {

  /** El que generó al convertirse (CU-23 paso 12); null si no se convirtió. */
  public record IncidenteGenerado(Long id, String numero) {}

  /** Con coordenadas, para ubicarla en el mapa junto a la que mandó la persona. */
  public record InstalacionReclamo(
      Long id, String codigo, String nombre, BigDecimal latitud, BigDecimal longitud) {}

  public record CategoriaPropuesta(Long id, String nombre) {}

  /** Lo que sugirió la IA (RF-32): cualquiera puede ser null. Nunca se aplica sola. */
  public record Propuesta(
      CategoriaPropuesta categoria, InstalacionReclamo instalacion, Boolean fotoEsSemaforo) {}

  public record Mensaje(AutorMensaje autor, TipoMensaje tipo, String texto, Instant enviadoEn) {
    static Mensaje de(MensajeReclamo mensaje) {
      return new Mensaje(
          mensaje.getAutor(), mensaje.getTipo(), mensaje.getTexto(), mensaje.getEnviadoEn());
    }
  }
}

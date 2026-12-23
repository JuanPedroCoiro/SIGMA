package com.ciemsa.sigma.auditoria;

import static com.ciemsa.sigma.auditoria.AccionAuditada.ACTIVACION;
import static com.ciemsa.sigma.auditoria.AccionAuditada.ALTA;
import static com.ciemsa.sigma.auditoria.AccionAuditada.ANULACION;
import static com.ciemsa.sigma.auditoria.AccionAuditada.ASIGNACION;
import static com.ciemsa.sigma.auditoria.AccionAuditada.CAMBIO_CUADRILLA;
import static com.ciemsa.sigma.auditoria.AccionAuditada.CAMBIO_ESTADO;
import static com.ciemsa.sigma.auditoria.AccionAuditada.CIERRE_SIN_OT;
import static com.ciemsa.sigma.auditoria.AccionAuditada.CONVERSION;
import static com.ciemsa.sigma.auditoria.AccionAuditada.DESACTIVACION;
import static com.ciemsa.sigma.auditoria.AccionAuditada.DESCARTE;
import static com.ciemsa.sigma.auditoria.AccionAuditada.FOTOS_AGREGADAS;
import static com.ciemsa.sigma.auditoria.AccionAuditada.GENERACION;
import static com.ciemsa.sigma.auditoria.AccionAuditada.LIBERACION;
import static com.ciemsa.sigma.auditoria.AccionAuditada.MODIFICACION;
import static com.ciemsa.sigma.auditoria.AccionAuditada.OBSERVACION;
import static com.ciemsa.sigma.auditoria.AccionAuditada.PAUSA;
import static com.ciemsa.sigma.auditoria.AccionAuditada.REANUDACION;
import static com.ciemsa.sigma.auditoria.AccionAuditada.REASIGNACION;
import static com.ciemsa.sigma.auditoria.AccionAuditada.RECEPCION;
import static com.ciemsa.sigma.auditoria.AccionAuditada.REGISTRO;
import static com.ciemsa.sigma.auditoria.AccionAuditada.RESTABLECIMIENTO_CONTRASENA;
import static com.ciemsa.sigma.auditoria.AccionAuditada.VERIFICACION;
import static com.ciemsa.sigma.auditoria.AccionAuditada.VIDEO_AGREGADO;
import static com.ciemsa.sigma.auditoria.EntidadAuditada.CUADRILLA;
import static com.ciemsa.sigma.auditoria.EntidadAuditada.INCIDENTE;
import static com.ciemsa.sigma.auditoria.EntidadAuditada.ORDEN_TRABAJO;
import static com.ciemsa.sigma.auditoria.EntidadAuditada.RECLAMO;
import static com.ciemsa.sigma.auditoria.EntidadAuditada.USUARIO;

import com.ciemsa.sigma.administracion.eventos.EventosCuadrilla.CuadrillaActivada;
import com.ciemsa.sigma.administracion.eventos.EventosCuadrilla.CuadrillaCreada;
import com.ciemsa.sigma.administracion.eventos.EventosCuadrilla.CuadrillaDesactivada;
import com.ciemsa.sigma.administracion.eventos.EventosCuadrilla.CuadrillaModificada;
import com.ciemsa.sigma.administracion.eventos.EventosUsuario.ContrasenaRestablecida;
import com.ciemsa.sigma.administracion.eventos.EventosUsuario.CuadrillaCambiada;
import com.ciemsa.sigma.administracion.eventos.EventosUsuario.UsuarioActivado;
import com.ciemsa.sigma.administracion.eventos.EventosUsuario.UsuarioCreado;
import com.ciemsa.sigma.administracion.eventos.EventosUsuario.UsuarioDesactivado;
import com.ciemsa.sigma.administracion.eventos.EventosUsuario.UsuarioModificado;
import com.ciemsa.sigma.ot.domain.EstadoIncidente;
import com.ciemsa.sigma.ot.domain.EstadoOrdenCambiado;
import com.ciemsa.sigma.ot.domain.FotosIncidenteAgregadas;
import com.ciemsa.sigma.ot.domain.IncidenteCerradoSinOt;
import com.ciemsa.sigma.ot.domain.IncidenteRegistrado;
import com.ciemsa.sigma.ot.domain.OrdenAnulada;
import com.ciemsa.sigma.ot.domain.OrdenAsignada;
import com.ciemsa.sigma.ot.domain.OrdenGenerada;
import com.ciemsa.sigma.ot.domain.OrdenLiberada;
import com.ciemsa.sigma.ot.domain.OrdenObservada;
import com.ciemsa.sigma.ot.domain.OrdenPausada;
import com.ciemsa.sigma.ot.domain.OrdenReanudada;
import com.ciemsa.sigma.ot.domain.OrdenValidadaSinVerificacion;
import com.ciemsa.sigma.ot.domain.OrdenVerificada;
import com.ciemsa.sigma.ot.domain.VideoIncidenteAgregado;
import com.ciemsa.sigma.reclamos.domain.EstadoReclamo;
import com.ciemsa.sigma.reclamos.domain.ReclamoConvertido;
import com.ciemsa.sigma.reclamos.domain.ReclamoDescartado;
import com.ciemsa.sigma.reclamos.domain.ReclamoRecibido;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Pasa los eventos de dominio a la bitácora: un evento, un registro. Escucha de forma sincrónica,
 * dentro de la transacción de la acción ({@link AuditoriaService#registrar} la exige). Para auditar
 * una acción nueva: publicar su evento con quién y cuándo, y mapearlo acá.
 */
@Component
@RequiredArgsConstructor
class BitacoraListener {

  private final AuditoriaService auditoria;

  // --- Incidentes ---

  /**
   * Con los datos que lo clasifican (#80) y el estado inicial (#86), como CIERRE_SIN_OT guarda el
   * suyo; la descripción no, porque es texto libre y largo.
   */
  @EventListener
  public void on(IncidenteRegistrado e) {
    auditoria.registrar(
        INCIDENTE,
        e.idIncidente(),
        REGISTRO,
        e.idUsuario(),
        e.ocurridoEn(),
        null,
        valores(
            "idInstalacion",
            e.idInstalacion(),
            "idCategoriaFalla",
            e.idCategoriaFalla(),
            "origen",
            e.origen(),
            "prioridad",
            e.prioridad(),
            "estado",
            e.estado(),
            "tercero",
            e.tercero(),
            "causa",
            e.causa()));
  }

  @EventListener
  public void on(IncidenteCerradoSinOt e) {
    auditoria.registrar(
        INCIDENTE,
        e.idIncidente(),
        CIERRE_SIN_OT,
        e.idUsuario(),
        e.ocurridoEn(),
        null,
        valores("estado", EstadoIncidente.CERRADO_SIN_OT));
  }

  /**
   * Cada subida de fotos, también la que sigue al registro: el frontend sube las fotos en un pedido
   * aparte (#127). Solo la cantidad y los ids: el nombre del archivo puede traer datos personales.
   */
  @EventListener
  public void on(FotosIncidenteAgregadas e) {
    auditoria.registrar(
        INCIDENTE,
        e.idIncidente(),
        FOTOS_AGREGADAS,
        e.idUsuario(),
        e.ocurridoEn(),
        null,
        valores("cantidad", e.idsAdjunto().size(), "idsAdjunto", e.idsAdjunto()));
  }

  /** El video del incidente (#119), como las fotos: solo su id, no el nombre del archivo. */
  @EventListener
  public void on(VideoIncidenteAgregado e) {
    auditoria.registrar(
        INCIDENTE,
        e.idIncidente(),
        VIDEO_AGREGADO,
        e.idUsuario(),
        e.ocurridoEn(),
        null,
        valores("idVideo", e.idVideo()));
  }

  // --- Órdenes de trabajo ---

  @EventListener
  public void on(OrdenGenerada e) {
    auditoria.registrar(
        ORDEN_TRABAJO,
        e.idOrdenTrabajo(),
        GENERACION,
        e.idUsuario(),
        e.ocurridoEn(),
        null,
        valores("tipo", e.tipo(), "idIncidente", e.idIncidente()));
  }

  @EventListener
  public void on(EstadoOrdenCambiado e) {
    auditoria.registrar(
        ORDEN_TRABAJO,
        e.idOrdenTrabajo(),
        CAMBIO_ESTADO,
        e.idUsuario(),
        e.ocurridoEn(),
        valores("estado", e.estadoAnterior()),
        valores("estado", e.estadoNuevo()));
  }

  /**
   * La primera asignación no tiene valor anterior; las siguientes son reasignaciones. Si se
   * reprogramó, el valor nuevo lleva el motivo y su detalle.
   */
  @EventListener
  public void on(OrdenAsignada e) {
    boolean primera = e.idCuadrillaAnterior() == null;
    Map<String, Object> nuevo =
        valores("idCuadrilla", e.idCuadrillaNueva(), "fechaEjecucion", e.fechaEjecucion());
    if (e.motivo() != null) {
      nuevo.put("motivo", e.motivo());
    }
    if (e.detalle() != null) {
      nuevo.put("detalle", e.detalle());
    }
    auditoria.registrar(
        ORDEN_TRABAJO,
        e.idOrdenTrabajo(),
        primera ? ASIGNACION : REASIGNACION,
        e.idUsuario(),
        e.ocurridoEn(),
        primera
            ? null
            : valores(
                "idCuadrilla",
                e.idCuadrillaAnterior(),
                "fechaEjecucion",
                e.fechaEjecucionAnterior()),
        nuevo);
  }

  @EventListener
  public void on(OrdenPausada e) {
    auditoria.registrar(
        ORDEN_TRABAJO,
        e.idOrdenTrabajo(),
        PAUSA,
        e.idUsuario(),
        e.ocurridoEn(),
        null,
        valores("motivo", e.motivo(), "detalle", e.detalle()));
  }

  @EventListener
  public void on(OrdenReanudada e) {
    auditoria.registrar(
        ORDEN_TRABAJO,
        e.idOrdenTrabajo(),
        REANUDACION,
        e.idUsuario(),
        e.ocurridoEn(),
        null,
        valores("motivo", e.motivo(), "fechaLimite", e.fechaLimite()));
  }

  /** La cuadrilla que tenía la OT queda como valor anterior: ahora no la tiene nadie (HU-20). */
  @EventListener
  public void on(OrdenLiberada e) {
    auditoria.registrar(
        ORDEN_TRABAJO,
        e.idOrdenTrabajo(),
        LIBERACION,
        e.idUsuario(),
        e.ocurridoEn(),
        valores("idCuadrilla", e.idCuadrilla()),
        null);
  }

  /**
   * La Jefatura observó la OT cerrada (HU-09, CU-5 4a): el motivo queda como valor nuevo. El paso
   * de Cerrada técnica a Asignada lo registra el EstadoOrdenCambiado; validar queda solo como ese
   * cambio de estado, a VALIDADA.
   */
  @EventListener
  public void on(OrdenObservada e) {
    auditoria.registrar(
        ORDEN_TRABAJO,
        e.idOrdenTrabajo(),
        OBSERVACION,
        e.idUsuario(),
        e.ocurridoEn(),
        null,
        valores("motivo", e.motivo()));
  }

  /**
   * Verificación remota del Operador (HU-09, CU-5 3b): resultado y comentario. Con «no comunica»,
   * el paso de Cerrada técnica a Asignada lo registra el EstadoOrdenCambiado.
   */
  @EventListener
  public void on(OrdenVerificada e) {
    auditoria.registrar(
        ORDEN_TRABAJO,
        e.idOrdenTrabajo(),
        VERIFICACION,
        e.idUsuario(),
        e.ocurridoEn(),
        null,
        valores("resultado", e.resultado(), "comentario", e.comentario()));
  }

  /** La Jefatura validó sin una verificación «comunica» (CU-5 3b): queda el motivo. */
  @EventListener
  public void on(OrdenValidadaSinVerificacion e) {
    auditoria.registrar(
        ORDEN_TRABAJO,
        e.idOrdenTrabajo(),
        VERIFICACION,
        e.idUsuario(),
        e.ocurridoEn(),
        null,
        valores("resultado", "SIN_VERIFICAR", "motivo", e.motivo()));
  }

  @EventListener
  public void on(OrdenAnulada e) {
    auditoria.registrar(
        ORDEN_TRABAJO,
        e.idOrdenTrabajo(),
        ANULACION,
        e.idUsuario(),
        e.ocurridoEn(),
        null,
        valores("motivo", e.motivo()));
  }

  // --- Usuarios (HU-01): nunca la contraseña ni su hash ---

  @EventListener
  public void on(UsuarioCreado e) {
    auditoria.registrar(
        USUARIO, e.idCuenta(), ALTA, e.idUsuario(), e.ocurridoEn(), null, e.datos());
  }

  @EventListener
  public void on(UsuarioModificado e) {
    auditoria.registrar(
        USUARIO,
        e.idCuenta(),
        MODIFICACION,
        e.idUsuario(),
        e.ocurridoEn(),
        e.anterior(),
        e.nuevo());
  }

  @EventListener
  public void on(ContrasenaRestablecida e) {
    auditoria.registrar(
        USUARIO,
        e.idCuenta(),
        RESTABLECIMIENTO_CONTRASENA,
        e.idUsuario(),
        e.ocurridoEn(),
        null,
        null);
  }

  @EventListener
  public void on(UsuarioDesactivado e) {
    auditoria.registrar(
        USUARIO,
        e.idCuenta(),
        DESACTIVACION,
        e.idUsuario(),
        e.ocurridoEn(),
        valores("activo", true),
        valores("activo", false));
  }

  @EventListener
  public void on(UsuarioActivado e) {
    auditoria.registrar(
        USUARIO,
        e.idCuenta(),
        ACTIVACION,
        e.idUsuario(),
        e.ocurridoEn(),
        valores("activo", false),
        valores("activo", true));
  }

  /** HU-20: quién (el técnico), cuándo y de qué cuadrilla a cuál. */
  @EventListener
  public void on(CuadrillaCambiada e) {
    auditoria.registrar(
        USUARIO,
        e.idCuenta(),
        CAMBIO_CUADRILLA,
        e.idUsuario(),
        e.ocurridoEn(),
        valores("idCuadrilla", e.idCuadrillaAnterior()),
        valores("idCuadrilla", e.idCuadrillaNueva()));
  }

  // --- Cuadrillas ---

  @EventListener
  public void on(CuadrillaCreada e) {
    auditoria.registrar(
        CUADRILLA, e.idCuadrilla(), ALTA, e.idUsuario(), e.ocurridoEn(), null, e.datos());
  }

  @EventListener
  public void on(CuadrillaModificada e) {
    auditoria.registrar(
        CUADRILLA,
        e.idCuadrilla(),
        MODIFICACION,
        e.idUsuario(),
        e.ocurridoEn(),
        e.anterior(),
        e.nuevo());
  }

  @EventListener
  public void on(CuadrillaDesactivada e) {
    auditoria.registrar(
        CUADRILLA,
        e.idCuadrilla(),
        DESACTIVACION,
        e.idUsuario(),
        e.ocurridoEn(),
        valores("activa", true),
        valores("activa", false));
  }

  @EventListener
  public void on(CuadrillaActivada e) {
    auditoria.registrar(
        CUADRILLA,
        e.idCuadrilla(),
        ACTIVACION,
        e.idUsuario(),
        e.ocurridoEn(),
        valores("activa", false),
        valores("activa", true));
  }

  // --- Reclamos (CU-23) ---

  /**
   * Sin usuario: lo confirma la persona desde el canal. Ni el id del chat ni el texto (datos
   * personales).
   */
  @EventListener
  public void on(ReclamoRecibido e) {
    auditoria.registrarDesdeCanal(
        RECLAMO,
        e.idReclamo(),
        RECEPCION,
        e.canal().name(),
        e.ocurridoEn(),
        valores("canal", e.canal(), "estado", EstadoReclamo.POR_REVISAR));
  }

  /** Con la propuesta de la IA y la decisión del Operador, para poder compararlas (RF-32). */
  @EventListener
  public void on(ReclamoConvertido e) {
    auditoria.registrar(
        RECLAMO,
        e.idReclamo(),
        CONVERSION,
        e.idUsuario(),
        e.ocurridoEn(),
        null,
        valores(
            "estado",
            EstadoReclamo.CONVERTIDO,
            "idIncidente",
            e.idIncidente(),
            "propuesta",
            e.propuesta(),
            "decision",
            valores("idCategoriaFalla", e.idCategoriaFalla(), "idInstalacion", e.idInstalacion())));
  }

  @EventListener
  public void on(ReclamoDescartado e) {
    auditoria.registrar(
        RECLAMO,
        e.idReclamo(),
        DESCARTE,
        e.idUsuario(),
        e.ocurridoEn(),
        null,
        valores(
            "estado",
            EstadoReclamo.DESCARTADO,
            "propuesta",
            e.propuesta(),
            "decision",
            valores("motivo", e.motivo(), "detalle", e.detalle())));
  }

  /** Pares clave-valor en orden; admite valores null (Map.of no). */
  private static Map<String, Object> valores(Object... claveValor) {
    Map<String, Object> mapa = new LinkedHashMap<>();
    for (int i = 0; i < claveValor.length; i += 2) {
      mapa.put((String) claveValor[i], claveValor[i + 1]);
    }
    return mapa;
  }
}

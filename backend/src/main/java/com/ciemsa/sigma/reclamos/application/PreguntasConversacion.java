package com.ciemsa.sigma.reclamos.application;

import com.ciemsa.sigma.activos.InstalacionService;
import com.ciemsa.sigma.activos.dto.InstalacionCercana;
import com.ciemsa.sigma.activos.dto.InstalacionResponse;
import com.ciemsa.sigma.reclamos.domain.AccionBoton;
import com.ciemsa.sigma.reclamos.domain.EleccionBoton;
import com.ciemsa.sigma.reclamos.domain.Opcion;
import com.ciemsa.sigma.reclamos.domain.Reclamo;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * La pregunta de cada paso, con sus botones (#184). Sale solo de lo guardado en el reclamo, así se
 * puede repetir en cualquier momento, también después de un reinicio.
 */
@Component
class PreguntasConversacion {

  /** Con más, no se ofrecen botones: se pide otro dato. */
  static final int MAXIMO_DE_OPCIONES = 5;

  private static final int CERCANAS = 3;

  private final InstalacionService instalaciones;
  private final int distanciaMaxima;

  PreguntasConversacion(
      InstalacionService instalaciones,
      @Value("${sigma.reclamos.distancia-maxima-metros}") int distanciaMaxima) {
    this.instalaciones = instalaciones;
    this.distanciaMaxima = distanciaMaxima;
  }

  RespuestaConversacion pendiente(Reclamo reclamo, long cantidadFotos) {
    return switch (reclamo.getPaso()) {
      case DONDE ->
          RespuestaConversacion.pedidoUbicacion(
              reclamo.getTextoBusqueda() == null
                  ? TextosConversacion.DONDE
                  : TextosConversacion.MAS_DATOS);
      case ELEGIR_INSTALACION ->
          RespuestaConversacion.opciones(
              TextosConversacion.ELEGIR_INSTALACION, coincidencias(reclamo));
      case UBICACION -> RespuestaConversacion.pedidoUbicacion(TextosConversacion.NO_ENCONTRADA);
      case ELEGIR_CERCANA ->
          RespuestaConversacion.opciones(
              TextosConversacion.ELEGIR_CERCANA, opcionesCercanas(reclamo));
      case QUE_PASO -> RespuestaConversacion.texto(TextosConversacion.QUE_PASO);
      case FOTO ->
          cantidadFotos == 0
              ? RespuestaConversacion.opciones(
                  TextosConversacion.FOTO, botones(reclamo, AccionBoton.SIN_FOTO))
              : RespuestaConversacion.opciones(
                  TextosConversacion.otraFoto(cantidadFotos), botones(reclamo, AccionBoton.LISTO));
      case RESUMEN ->
          RespuestaConversacion.opciones(
              TextosConversacion.resumen(donde(reclamo), reclamo.getDescripcion(), cantidadFotos),
              botones(reclamo, AccionBoton.ENVIAR, AccionBoton.CORREGIR));
      case CORREGIR ->
          RespuestaConversacion.opciones(
              TextosConversacion.CORREGIR,
              botones(
                  reclamo,
                  AccionBoton.CORREGIR_DONDE,
                  AccionBoton.CORREGIR_QUE_PASO,
                  AccionBoton.CORREGIR_FOTOS));
    };
  }

  /** Las activas cerca de la ubicación que mandó la persona. */
  List<InstalacionCercana> cercanas(Reclamo reclamo) {
    return instalaciones.activasCercanas(
        reclamo.getLatitud(), reclamo.getLongitud(), distanciaMaxima, CERCANAS);
  }

  static String etiqueta(InstalacionResponse instalacion) {
    return etiqueta(instalacion.codigo(), instalacion.nombre());
  }

  private static String etiqueta(String codigo, String nombre) {
    return codigo + " · " + nombre;
  }

  private String donde(Reclamo reclamo) {
    if (reclamo.getIdInstalacion() != null) {
      return instalaciones
          .buscarActivaParaElegir(reclamo.getIdInstalacion())
          .map(PreguntasConversacion::etiqueta)
          .orElse("el cruce que elegiste");
    }
    return reclamo.getDireccion() != null ? reclamo.getDireccion() : "la ubicación que mandaste";
  }

  private List<Opcion> coincidencias(Reclamo reclamo) {
    List<Opcion> opciones = new ArrayList<>();
    instalaciones.buscarPorTexto(reclamo.getTextoBusqueda()).stream()
        .limit(MAXIMO_DE_OPCIONES)
        .forEach(i -> opciones.add(opcion(reclamo, i.id(), etiqueta(i))));
    opciones.addAll(botones(reclamo, AccionBoton.NINGUNA));
    return opciones;
  }

  private List<Opcion> opcionesCercanas(Reclamo reclamo) {
    List<Opcion> opciones = new ArrayList<>();
    cercanas(reclamo)
        .forEach(
            i ->
                opciones.add(
                    opcion(
                        reclamo,
                        i.id(),
                        etiqueta(i.codigo(), i.nombre()) + " (" + distancia(i.metros()) + ")")));
    opciones.addAll(botones(reclamo, AccionBoton.NINGUNA));
    return opciones;
  }

  private static String distancia(long metros) {
    return metros < 1000
        ? metros + " m"
        : String.format(Locale.of("es", "UY"), "%.1f km", metros / 1000.0);
  }

  private static Opcion opcion(Reclamo reclamo, Long idInstalacion, String etiqueta) {
    return new Opcion(etiqueta, EleccionBoton.deInstalacion(reclamo, idInstalacion).valor());
  }

  private static List<Opcion> botones(Reclamo reclamo, AccionBoton... acciones) {
    return Arrays.stream(acciones)
        .map(a -> new Opcion(a.etiqueta(), EleccionBoton.de(reclamo, a).valor()))
        .toList();
  }
}

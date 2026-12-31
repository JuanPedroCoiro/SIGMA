package com.ciemsa.sigma.reclamos.application;

import com.ciemsa.sigma.activos.InstalacionService;
import com.ciemsa.sigma.activos.dto.InstalacionResponse;
import com.ciemsa.sigma.reclamos.domain.AccionBoton;
import com.ciemsa.sigma.reclamos.domain.AutorMensaje;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.BotonElegido;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.Foto;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.NoAdmitido;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.Texto;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.Ubicacion;
import com.ciemsa.sigma.reclamos.domain.DatoReclamo;
import com.ciemsa.sigma.reclamos.domain.EleccionBoton;
import com.ciemsa.sigma.reclamos.domain.EstadoReclamo;
import com.ciemsa.sigma.reclamos.domain.FotoRecibida;
import com.ciemsa.sigma.reclamos.domain.FotoReclamo;
import com.ciemsa.sigma.reclamos.domain.MensajeEntrante;
import com.ciemsa.sigma.reclamos.domain.MensajeReclamo;
import com.ciemsa.sigma.reclamos.domain.PasoConversacion;
import com.ciemsa.sigma.reclamos.domain.Reclamo;
import com.ciemsa.sigma.reclamos.domain.ReclamoRecibido;
import com.ciemsa.sigma.reclamos.domain.TipoMensaje;
import com.ciemsa.sigma.reclamos.infrastructure.FotoReclamoRepository;
import com.ciemsa.sigma.reclamos.infrastructure.MensajeReclamoRepository;
import com.ciemsa.sigma.reclamos.infrastructure.ReclamoRepository;
import com.ciemsa.sigma.shared.archivos.AlmacenArchivos;
import com.ciemsa.sigma.shared.archivos.ArchivosDeLaTransaccion;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Las dos transacciones de cada mensaje (#184): {@link #recibir} lo guarda y {@link #aplicar}
 * completa el reclamo y arma la respuesta. Las llamadas al canal y al modelo van entre medio, en
 * {@link ConversacionService}. Qué falta preguntar lo decide {@link Reclamo#avanzar}; acá se
 * interpreta lo que mandó la persona según lo que se le había preguntado.
 */
@Service
@RequiredArgsConstructor
public class TurnoConversacion {

  /** Hasta cuándo un «gracias» se toma como respuesta al último reclamo confirmado. */
  private static final Duration PLAZO_DE_CORTESIA = Duration.ofHours(24);

  /** El botón «Iniciar» de Telegram; puede traer un parámetro. */
  private static final Pattern INICIO = Pattern.compile("/start(\\s.*)?", Pattern.DOTALL);

  private final ReclamoRepository reclamos;
  private final MensajeReclamoRepository mensajes;
  private final FotoReclamoRepository fotos;
  private final InstalacionService instalaciones;
  private final PreguntasConversacion preguntas;
  private final AlmacenArchivos almacenArchivos;
  private final ApplicationEventPublisher eventos;
  private final Clock clock;

  /**
   * Lo que hay que hacer después de guardar el mensaje. Con {@code respuesta}, la conversación no
   * avanza: solo se contesta (y {@code idReclamo} puede ser null).
   */
  record Recepcion(
      Long idReclamo, boolean bajarFoto, Consulta consulta, RespuestaConversacion respuesta) {}

  /**
   * Un texto para el modelo de IA y qué se le había preguntado a la persona; null si es el primero.
   */
  record Consulta(String texto, DatoReclamo preguntado) {}

  /**
   * Busca la conversación abierta, o abre una, y guarda el mensaje. Si la abierta ya cumplió el
   * plazo sin mensajes, la abandona acá: con la app apagada, la tarea programada no corrió.
   */
  @Transactional
  public Recepcion recibir(MensajeEntrante mensaje) {
    Instant ahora = clock.instant();
    Reclamo abierto = conversacionAbierta(mensaje, ahora);

    String textoAGuardar;
    switch (mensaje.contenido()) {
      case BotonElegido boton -> {
        Optional<EleccionBoton> eleccion = EleccionBoton.leer(boton.valor());
        Optional<String> etiqueta =
            abierto == null
                ? Optional.empty()
                : eleccion.filter(e -> e.vigenteEn(abierto)).flatMap(this::etiqueta);
        if (etiqueta.isEmpty()) {
          return soloContestar(abierto, noVigente(mensaje, eleccion, abierto));
        }
        textoAGuardar = etiqueta.get();
      }
      case Texto(var texto) -> {
        Optional<Reclamo> agradecido =
            abierto == null && MensajeCortesia.es(texto)
                ? ultimoConfirmado(mensaje, ahora)
                : Optional.empty();
        if (agradecido.isPresent()) {
          return soloContestar(
              agradecido.get(),
              RespuestaConversacion.texto(
                  TextosConversacion.cortesia(agradecido.get().getNumero())));
        }
        textoAGuardar = texto;
      }
      case Foto foto -> textoAGuardar = foto.leyenda();
      case Ubicacion(var latitud, var longitud) ->
          textoAGuardar = latitud.toPlainString() + ", " + longitud.toPlainString();
      case NoAdmitido _ ->
          throw new IllegalArgumentException("Un mensaje no admitido no llega acá.");
    }

    Reclamo reclamo =
        abierto != null
            ? abierto
            : reclamos.saveAndFlush(Reclamo.iniciar(mensaje.canal(), mensaje.idChat(), ahora));
    reclamo.registrarMensaje(ahora);
    // Con la hora de proceso: la de Telegram viene en segundos y desordenaría la conversación.
    mensajes.save(
        MensajeReclamo.nuevo(
            reclamo.getId(),
            AutorMensaje.PERSONA,
            tipo(mensaje.contenido()),
            textoAGuardar,
            ahora));
    boolean bajarFoto =
        mensaje.contenido() instanceof Foto
            && fotos.countByIdReclamo(reclamo.getId()) < FotoReclamo.MAXIMO_POR_RECLAMO;
    return new Recepcion(reclamo.getId(), bajarFoto, consulta(reclamo, mensaje.contenido()), null);
  }

  /**
   * Completa el reclamo con lo que mandó la persona y devuelve qué contestarle. {@code foto} es
   * null si el mensaje no trae una o si ya hay tres; {@code interpretado}, lo que entendió el
   * modelo, que solo completa datos que faltan.
   */
  @Transactional
  public RespuestaConversacion aplicar(
      Long idReclamo,
      ContenidoMensaje contenido,
      FotoBajada foto,
      DatosInterpretados interpretado) {
    Reclamo reclamo = reclamos.findById(idReclamo).orElseThrow();
    boolean primero = sinPreguntas(reclamo);
    Aplicacion aplicacion = new Aplicacion(reclamo, primero, interpretado);
    if (primero) {
      aplicacion.avisos.add(TextosConversacion.BIENVENIDA);
    }

    switch (contenido) {
      case Texto(var texto) -> texto(aplicacion, texto);
      case Ubicacion ubicacion -> ubicacion(aplicacion, ubicacion);
      case Foto(var _, var leyenda) -> foto(aplicacion, foto, leyenda);
      case BotonElegido boton -> boton(aplicacion, boton);
      case NoAdmitido _ ->
          throw new IllegalArgumentException("Un mensaje no admitido no llega acá.");
    }

    RespuestaConversacion respuesta = respuesta(aplicacion);
    mensajes.save(
        MensajeReclamo.nuevo(
            idReclamo,
            AutorMensaje.SISTEMA,
            TipoMensaje.TEXTO,
            respuesta.texto(),
            clock.instant()));
    return respuesta;
  }

  /** Un mensaje en proceso: el reclamo, los avisos que van antes de la pregunta y su texto. */
  private static final class Aplicacion {
    private final Reclamo reclamo;
    private final boolean primero;
    private final DatosInterpretados interpretado;
    private final List<String> avisos = new ArrayList<>();

    /** Otras palabras para la misma pregunta; null si va la de siempre. */
    private String pregunta;

    private Aplicacion(Reclamo reclamo, boolean primero, DatosInterpretados interpretado) {
      this.reclamo = reclamo;
      this.primero = primero;
      this.interpretado = interpretado;
    }

    /** Los lugares que entendió el modelo: se buscan en la base, nunca se toman como están. */
    private List<String> menciones() {
      return Stream.of(interpretado.instalacion(), interpretado.direccion())
          .filter(Objects::nonNull)
          .toList();
    }
  }

  // --- Recibir ---

  /**
   * Al modelo se le pregunta solo mientras falta el lugar: en «qué pasó» cualquier texto sirve, y
   * lo demás se elige con botones.
   */
  private Consulta consulta(Reclamo reclamo, ContenidoMensaje contenido) {
    String texto =
        switch (contenido) {
          case Texto(var escrito) -> escrito;
          case Foto(var _, var leyenda) -> leyenda;
          default -> null;
        };
    if (texto == null || !reclamo.getPaso().esDelLugar() || esInicio(texto)) {
      return null;
    }
    return new Consulta(texto, sinPreguntas(reclamo) ? null : DatoReclamo.DONDE);
  }

  /** Todavía no se le preguntó nada: es el primer mensaje. */
  private boolean sinPreguntas(Reclamo reclamo) {
    return mensajes.countByIdReclamoAndAutor(reclamo.getId(), AutorMensaje.SISTEMA) == 0;
  }

  private static boolean esInicio(String texto) {
    return INICIO.matcher(texto.strip()).matches();
  }

  private Reclamo conversacionAbierta(MensajeEntrante mensaje, Instant ahora) {
    Reclamo abierto =
        reclamos
            .findByCanalAndIdChatAndEstado(
                mensaje.canal(), mensaje.idChat(), EstadoReclamo.EN_CONVERSACION)
            .orElse(null);
    if (abierto == null || !abierto.debeAbandonarse(ahora)) {
      return abierto;
    }
    abierto.abandonar(ahora);
    // Antes de insertar otra: el índice admite una sola conversación abierta por chat
    reclamos.saveAndFlush(abierto);
    return null;
  }

  private Optional<Reclamo> ultimoConfirmado(MensajeEntrante mensaje, Instant ahora) {
    return reclamos.findFirstByCanalAndIdChatAndConfirmadoEnAfterOrderByConfirmadoEnDesc(
        mensaje.canal(), mensaje.idChat(), ahora.minus(PLAZO_DE_CORTESIA));
  }

  /** Lo que decía el botón; vacío si es de una instalación que ya no está activa. */
  private Optional<String> etiqueta(EleccionBoton eleccion) {
    return eleccion.accion() == AccionBoton.INSTALACION
        ? instalaciones
            .buscarActivaParaElegir(eleccion.idInstalacion())
            .map(PreguntasConversacion::etiqueta)
        : Optional.of(eleccion.accion().etiqueta());
  }

  private RespuestaConversacion noVigente(
      MensajeEntrante mensaje, Optional<EleccionBoton> eleccion, Reclamo abierto) {
    Optional<String> numeroEnviado =
        eleccion
            .flatMap(e -> reclamos.findById(e.idReclamo()))
            .filter(r -> r.getCanal() == mensaje.canal() && r.getIdChat().equals(mensaje.idChat()))
            .filter(r -> r.getConfirmadoEn() != null)
            .map(Reclamo::getNumero);
    if (abierto == null) {
      return RespuestaConversacion.texto(
          numeroEnviado
              .map(TextosConversacion::yaEnviado)
              .orElse(TextosConversacion.NO_VIGENTE_SIN_CONVERSACION));
    }
    return preguntas
        .pendiente(abierto, fotos.countByIdReclamo(abierto.getId()))
        .conAvisos(
            List.of(
                numeroEnviado
                    .map(TextosConversacion::yaEnviado)
                    .orElse(TextosConversacion.NO_VIGENTE)));
  }

  private static Recepcion soloContestar(Reclamo reclamo, RespuestaConversacion respuesta) {
    return new Recepcion(reclamo == null ? null : reclamo.getId(), false, null, respuesta);
  }

  private static TipoMensaje tipo(ContenidoMensaje contenido) {
    return switch (contenido) {
      case Foto _ -> TipoMensaje.FOTO;
      case Ubicacion _ -> TipoMensaje.UBICACION;
      default -> TipoMensaje.TEXTO;
    };
  }

  // --- Aplicar ---

  private RespuestaConversacion respuesta(Aplicacion aplicacion) {
    Reclamo reclamo = aplicacion.reclamo;
    if (reclamo.getEstado() == EstadoReclamo.POR_REVISAR) {
      return RespuestaConversacion.texto(TextosConversacion.confirmado(reclamo.getNumero()));
    }
    if (mensajes.countByIdReclamoAndAutor(reclamo.getId(), AutorMensaje.PERSONA)
        >= Reclamo.MENSAJES_MAXIMOS) {
      reclamo.abandonar(clock.instant());
      return RespuestaConversacion.texto(TextosConversacion.TOPE_DE_MENSAJES);
    }
    RespuestaConversacion pregunta = preguntas.pendiente(reclamo, cantidadFotos(reclamo));
    return (aplicacion.pregunta == null ? pregunta : pregunta.conTexto(aplicacion.pregunta))
        .conAvisos(aplicacion.avisos);
  }

  private void texto(Aplicacion aplicacion, String texto) {
    Reclamo reclamo = aplicacion.reclamo;
    if (esInicio(texto)) {
      return; // repite la pregunta pendiente
    }
    if (aplicacion.primero) {
      primerTexto(aplicacion, texto);
      return;
    }
    switch (reclamo.getPaso()) {
      case DONDE, ELEGIR_INSTALACION -> {
        completarQuePaso(aplicacion, texto);
        buscarLugar(reclamo, aplicacion.menciones(), texto);
      }
      case UBICACION -> {
        // Con varias no se vuelve a ofrecer la lista: ya dijo que no era ninguna
        boolean contoQuePaso = completarQuePaso(aplicacion, texto);
        Optional<Long> unica = unicaInstalacion(aplicacion.menciones(), texto);
        if (unica.isPresent()) {
          tomar(reclamo, unica.get());
        } else if (contoQuePaso && aplicacion.menciones().isEmpty()) {
          // Contó qué pasó, no dónde: se vuelve a pedir, una vez, porque ese dato ya no falta
          aplicacion.pregunta = TextosConversacion.DIRECCION_INSUFICIENTE;
        } else if (Reclamo.alcanzaComoDireccion(texto)) {
          reclamo.indicarDireccion(texto);
          avanzar(reclamo);
        } else {
          aplicacion.pregunta = TextosConversacion.DIRECCION_INSUFICIENTE;
        }
      }
      case ELEGIR_CERCANA -> {
        completarQuePaso(aplicacion, texto);
        unicaInstalacion(aplicacion.menciones(), texto).ifPresent(id -> tomar(reclamo, id));
      }
      case QUE_PASO -> {
        if (Reclamo.alcanzaComoDescripcion(texto)) {
          reclamo.indicarDescripcion(texto);
          avanzar(reclamo);
        } else {
          aplicacion.pregunta = TextosConversacion.QUE_PASO_INSUFICIENTE;
        }
      }
      case RESUMEN -> aplicacion.avisos.add(TextosConversacion.TOCAR_UN_BOTON);
      case FOTO, CORREGIR -> {
        // Se eligen con un botón: se repite la pregunta
      }
    }
  }

  /**
   * No responde a ninguna pregunta: del texto solo se reconoce un código escrito; lo demás, si lo
   * entendió el modelo.
   */
  private void primerTexto(Aplicacion aplicacion, String texto) {
    Reclamo reclamo = aplicacion.reclamo;
    completarQuePaso(aplicacion, texto);
    List<InstalacionResponse> porCodigo = instalaciones.buscarPorCodigoEnTexto(texto);
    if (!porCodigo.isEmpty()) {
      tomarLugar(reclamo, new Busqueda(texto, porCodigo));
    } else if (!aplicacion.menciones().isEmpty()) {
      tomarOPedirUbicacion(reclamo, mejorBusqueda(null, aplicacion.menciones()));
    }
  }

  /**
   * Si el modelo entendió que contó qué pasó y ese dato falta, guarda el mensaje entero: las
   * palabras de la persona, no las del modelo. Nunca pisa lo que ya había.
   */
  private static boolean completarQuePaso(Aplicacion aplicacion, String texto) {
    if (aplicacion.interpretado.quePaso() == null
        || aplicacion.reclamo.tieneDescripcion()
        || !Reclamo.alcanzaComoDescripcion(texto)) {
      return false;
    }
    aplicacion.reclamo.indicarDescripcion(texto);
    return true;
  }

  /** Un texto que se buscó y las instalaciones que coinciden. */
  private record Busqueda(String texto, List<InstalacionResponse> encontradas) {}

  private void buscarLugar(Reclamo reclamo, List<String> menciones, String texto) {
    List<InstalacionResponse> porCodigo = instalaciones.buscarPorCodigoEnTexto(texto);
    if (!porCodigo.isEmpty()) {
      tomarLugar(reclamo, new Busqueda(texto, porCodigo));
      return;
    }
    List<String> candidatos = new ArrayList<>(menciones);
    candidatos.add(texto);
    tomarOPedirUbicacion(reclamo, mejorBusqueda(reclamo.getTextoBusqueda(), candidatos));
  }

  /**
   * De los textos, el que deja menos instalaciones. Con una búsqueda anterior, primero prueba
   * sumarla («ruta 5» y después «km 35») y, si no da nada, el texto solo.
   */
  private Optional<Busqueda> mejorBusqueda(String anterior, List<String> candidatos) {
    return candidatos.stream()
        .map(
            texto -> {
              Busqueda sumada = buscar(anterior == null ? texto : anterior + " " + texto);
              return anterior == null || !sumada.encontradas().isEmpty() ? sumada : buscar(texto);
            })
        .filter(busqueda -> !busqueda.encontradas().isEmpty())
        .min(Comparator.comparingInt(busqueda -> busqueda.encontradas().size()));
  }

  private Busqueda buscar(String texto) {
    return new Busqueda(texto, instalaciones.buscarPorTexto(texto));
  }

  /** La instalación, si alguno de los textos nombra una sola. */
  private Optional<Long> unicaInstalacion(List<String> menciones, String texto) {
    return Stream.concat(Stream.of(texto), menciones.stream())
        .map(instalaciones::buscarPorTexto)
        .filter(encontradas -> encontradas.size() == 1)
        .map(encontradas -> encontradas.getFirst().id())
        .findFirst();
  }

  private void tomarOPedirUbicacion(Reclamo reclamo, Optional<Busqueda> busqueda) {
    if (busqueda.isPresent()) {
      tomarLugar(reclamo, busqueda.get());
    } else {
      reclamo.preguntar(PasoConversacion.UBICACION);
    }
  }

  /** Una sola se toma; con varias se pregunta cuál, o un dato más si son demasiadas. */
  private void tomarLugar(Reclamo reclamo, Busqueda busqueda) {
    List<InstalacionResponse> encontradas = busqueda.encontradas();
    if (encontradas.size() == 1) {
      tomar(reclamo, encontradas.getFirst().id());
    } else if (encontradas.size() > PreguntasConversacion.MAXIMO_DE_OPCIONES) {
      reclamo.preguntarPorBusqueda(PasoConversacion.DONDE, busqueda.texto());
    } else {
      reclamo.preguntarPorBusqueda(PasoConversacion.ELEGIR_INSTALACION, busqueda.texto());
    }
  }

  private void tomar(Reclamo reclamo, Long idInstalacion) {
    reclamo.indicarInstalacion(idInstalacion);
    avanzar(reclamo);
  }

  private void ubicacion(Aplicacion aplicacion, Ubicacion ubicacion) {
    Reclamo reclamo = aplicacion.reclamo;
    if (!instalaciones.enUruguay(ubicacion.latitud(), ubicacion.longitud())) {
      aplicacion.avisos.add(TextosConversacion.FUERA_DE_URUGUAY);
      return;
    }
    reclamo.indicarUbicacion(ubicacion.latitud(), ubicacion.longitud());
    if (!reclamo.getPaso().esDelLugar()) {
      aplicacion.avisos.add(TextosConversacion.UBICACION_GUARDADA);
    } else if (preguntas.cercanas(reclamo).isEmpty()) {
      aplicacion.avisos.add(TextosConversacion.SIN_CERCANAS);
      avanzar(reclamo);
    } else {
      reclamo.preguntar(PasoConversacion.ELEGIR_CERCANA);
    }
  }

  private void foto(Aplicacion aplicacion, FotoBajada bajada, String leyenda) {
    Reclamo reclamo = aplicacion.reclamo;
    PasoConversacion paso = reclamo.getPaso();
    boolean guardada = false;
    if (bajada == null) {
      aplicacion.avisos.add(TextosConversacion.FOTOS_COMPLETAS);
    } else if (bajada.foto() == null) {
      aplicacion.avisos.add(bajada.problema());
    } else {
      guardar(reclamo, bajada.foto());
      guardada = true;
    }
    if (paso == PasoConversacion.FOTO) {
      avanzar(reclamo); // con la tercera no se piden más
    } else if (leyenda != null && (paso.esDelLugar() || paso == PasoConversacion.QUE_PASO)) {
      texto(aplicacion, leyenda);
    }
    // En el paso de las fotos, la propia pregunta dice que llegó
    if (guardada && reclamo.getPaso() != PasoConversacion.FOTO) {
      aplicacion.avisos.add(TextosConversacion.FOTO_GUARDADA);
    }
  }

  private void guardar(Reclamo reclamo, FotoRecibida foto) {
    var guardadas = ArchivosDeLaTransaccion.borrarSiVuelveAtras(almacenArchivos);
    String ubicacion = almacenArchivos.guardar(foto.contenido(), foto.tipo().extension());
    guardadas.anotar(ubicacion);
    fotos.save(FotoReclamo.nueva(reclamo.getId(), foto.tipo(), foto.contenido().length, ubicacion));
    reclamo.registrarFoto();
  }

  private void boton(Aplicacion aplicacion, BotonElegido boton) {
    Reclamo reclamo = aplicacion.reclamo;
    EleccionBoton eleccion =
        EleccionBoton.leer(boton.valor()).filter(e -> e.vigenteEn(reclamo)).orElse(null);
    if (eleccion == null) {
      aplicacion.avisos.add(TextosConversacion.NO_VIGENTE);
      return;
    }
    switch (eleccion.accion()) {
      case INSTALACION -> tomar(reclamo, eleccion.idInstalacion());
      case NINGUNA -> {
        if (reclamo.getPaso() == PasoConversacion.ELEGIR_CERCANA) {
          avanzar(reclamo); // queda la ubicación, sin instalación
        } else {
          reclamo.preguntar(PasoConversacion.UBICACION);
        }
      }
      case SIN_FOTO, LISTO -> {
        reclamo.cerrarFotos();
        avanzar(reclamo);
      }
      case ENVIAR -> {
        Instant ahora = clock.instant();
        reclamo.confirmar(ahora);
        eventos.publishEvent(new ReclamoRecibido(reclamo.getId(), reclamo.getCanal(), ahora));
      }
      case CORREGIR -> reclamo.preguntar(PasoConversacion.CORREGIR);
      case CORREGIR_DONDE -> corregir(reclamo, DatoReclamo.DONDE);
      case CORREGIR_QUE_PASO -> corregir(reclamo, DatoReclamo.QUE_PASO);
      case CORREGIR_FOTOS -> {
        borrarFotos(reclamo);
        corregir(reclamo, DatoReclamo.FOTOS);
      }
    }
  }

  private void corregir(Reclamo reclamo, DatoReclamo dato) {
    reclamo.corregir(dato);
    avanzar(reclamo);
  }

  private void borrarFotos(Reclamo reclamo) {
    List<FotoReclamo> anteriores = fotos.findByIdReclamoOrderByCreadoEnAscIdAsc(reclamo.getId());
    fotos.deleteAll(anteriores);
    ArchivosDeLaTransaccion.borrarAlConfirmar(
        almacenArchivos, anteriores.stream().map(FotoReclamo::getUbicacion).toList());
  }

  private void avanzar(Reclamo reclamo) {
    reclamo.avanzar(cantidadFotos(reclamo));
  }

  private long cantidadFotos(Reclamo reclamo) {
    return fotos.countByIdReclamo(reclamo.getId());
  }
}

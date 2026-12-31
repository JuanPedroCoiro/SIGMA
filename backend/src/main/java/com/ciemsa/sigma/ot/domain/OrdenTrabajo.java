package com.ciemsa.sigma.ot.domain;

import com.ciemsa.sigma.shared.domain.BaseEntity;
import com.ciemsa.sigma.shared.domain.ReglaNegocioException;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Generated;

/**
 * Orden de trabajo (Fig. 7). Las operaciones delegan en su {@link EstadoOT} (patrón State): solo el
 * estado la cambia. Cada cambio queda como evento pendiente hasta que el servicio lo publica.
 */
@Entity
@Table(name = "orden_trabajo")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OrdenTrabajo extends BaseEntity {

  /** Largo máximo del motivo de una observación (motivo_observacion). */
  public static final int LARGO_MAXIMO_OBSERVACION = 500;

  /** Deja lugar para el prefijo de motivoNoComunica dentro de los 500 de la observación. */
  public static final int LARGO_MAXIMO_COMENTARIO_VERIFICACION = 450;

  private static final String PREFIJO_NO_COMUNICA = "Verificación remota: no comunica.";

  /**
   * Los orígenes de incidente cuyas OTs llevan la verificación remota (CU-5 3b, #167). La usan
   * {@link #requiereVerificacion(OrigenIncidente)} y la consulta de «Por verificar», para que la
   * regla viva en un solo lugar.
   */
  public static final Set<OrigenIncidente> ORIGENES_CON_VERIFICACION =
      Set.of(OrigenIncidente.MONITOREO);

  /** Largo máximo de la descripción del trabajo de una preventiva (descripcion). */
  public static final int LARGO_MAXIMO_DESCRIPCION = 2000;

  /** Las fotos que el cierre tiene que tener para validarlo sin advertencia (CU-5 3a). */
  private static final Set<MomentoFoto> MOMENTOS_OBLIGATORIOS =
      EnumSet.of(MomentoFoto.ANTES, MomentoFoto.DESPUES);

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "id_orden_trabajo")
  private Long id;

  /** OT-nnnn: lo asigna la base con una secuencia. */
  @Generated
  @Column(insertable = false, updatable = false, length = 20)
  private String numero;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private TipoOT tipo;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private EstadoOT estado;

  /** Las preventivas no tienen incidente. */
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "id_incidente")
  private Incidente incidente;

  /** Del módulo activos: se referencia por id. */
  @Column(name = "id_instalacion", nullable = false)
  private Long idInstalacion;

  /** Del módulo administracion: se referencia por id. */
  @Column(name = "id_cuadrilla")
  private Long idCuadrilla;

  private LocalDate fechaEjecucion;

  /** Desde cuándo corre el SLA; se mueve al reanudar tras una pausa por un tercero. */
  private Instant inicioSla;

  /** Null = «SLA sin definir» (no hay regla) o preventiva. */
  private Instant fechaLimite;

  /** Solo en las preventivas: qué hay que hacer. Las correctivas la toman del incidente. */
  @Column(length = LARGO_MAXIMO_DESCRIPCION)
  private String descripcion;

  /**
   * Solo en las preventivas: cuándo se planea hacerla (HU-06). A diferencia de {@code
   * fechaEjecucion}, no se borra al liberar: es la referencia para ordenar y planificar.
   */
  private LocalDate fechaPrevista;

  /** Estado al que vuelve al reanudar; solo en EN_PAUSA. */
  @Enumerated(EnumType.STRING)
  @Column(length = 20)
  private EstadoOT estadoAnteriorPausa;

  @Column(length = 500)
  private String motivoAnulacion;

  /** Primer inicio de la intervención (CU-3, paso 2). */
  private Instant iniciadaEn;

  /** Cierre técnico: base del cumplimiento del SLA (CU-5). */
  private Instant cerradaEn;

  @Column(length = CierreTecnico.LARGO_MAXIMO)
  @Getter(AccessLevel.NONE)
  private String diagnostico;

  @Column(length = CierreTecnico.LARGO_MAXIMO)
  @Getter(AccessLevel.NONE)
  private String solucion;

  @Column(name = "observaciones_cierre", length = CierreTecnico.LARGO_MAXIMO)
  @Getter(AccessLevel.NONE)
  private String observacionesCierre;

  /** El envío que cerró la OT: un reintento con el mismo no la cierra de nuevo (R8). */
  @Column(name = "id_operacion_cierre")
  private UUID idOperacionCierre;

  /** La última observación de la Jefatura (HU-09, CU-5 4a): la cuadrilla la ve en «Mis OTs». */
  @Column(name = "motivo_observacion", length = LARGO_MAXIMO_OBSERVACION)
  private String motivoObservacion;

  /** Cuándo se hizo la última observación; null si nunca se observó. */
  private Instant observadaEn;

  /** La aprobación de la Jefatura (HU-09): la fecha del historial de la instalación (CU-8). */
  private Instant validadaEn;

  /** La verificación remota del último cierre (CU-5 3b); null si no se verificó. */
  @Enumerated(EnumType.STRING)
  @Column(name = "resultado_verificacion", length = 20)
  private ResultadoVerificacion resultadoVerificacion;

  @Column(name = "comentario_verificacion", length = 500)
  private String comentarioVerificacion;

  private Instant verificadaEn;

  /** Por qué se validó sin una verificación «comunica» (CU-5 3b). */
  @Column(name = "motivo_sin_verificacion", length = LARGO_MAXIMO_OBSERVACION)
  private String motivoSinVerificacion;

  /** Historial de pausas; a lo sumo una abierta (uq_pausa_ot_abierta). */
  @OneToMany(mappedBy = "ordenTrabajo", cascade = CascadeType.ALL, orphanRemoval = true)
  @OrderBy("inicio")
  @Getter(AccessLevel.NONE)
  private final List<PausaOT> pausas = new ArrayList<>();

  /**
   * Qué cuadrilla tuvo la OT y cuándo; a lo sumo un tramo abierto (uq_tramo_cuadrilla_ot_abierto).
   */
  @OneToMany(mappedBy = "ordenTrabajo", cascade = CascadeType.ALL, orphanRemoval = true)
  @OrderBy("desde")
  @Getter(AccessLevel.NONE)
  private final List<TramoCuadrillaOT> tramos = new ArrayList<>();

  /** La OT es la única que agrega reprogramaciones. */
  @OneToMany(mappedBy = "ordenTrabajo", cascade = CascadeType.ALL, orphanRemoval = true)
  @OrderBy("id")
  @Getter(AccessLevel.NONE)
  private final List<Reprogramacion> reprogramaciones = new ArrayList<>();

  @Transient
  @Getter(AccessLevel.NONE)
  private final List<Pendiente> pendientes = new ArrayList<>();

  /** OT correctiva de un incidente: nace PENDIENTE con su vencimiento (CU-1). */
  static OrdenTrabajo correctiva(Incidente incidente, Instant inicioSla, Instant fechaLimite) {
    OrdenTrabajo ot = new OrdenTrabajo();
    ot.tipo = TipoOT.CORRECTIVA;
    ot.estado = EstadoOT.PENDIENTE;
    ot.incidente = Objects.requireNonNull(incidente);
    ot.idInstalacion = incidente.getIdInstalacion();
    ot.inicioSla = Objects.requireNonNull(inicioSla);
    ot.fechaLimite = fechaLimite;
    ot.pendientes.add(new CambioPendiente(null, EstadoOT.PENDIENTE, inicioSla));
    return ot;
  }

  /**
   * OT preventiva (HU-06, CU-6): sin incidente ni SLA, con la descripción del trabajo y la fecha
   * prevista. Nace PENDIENTE y sin cuadrilla; la asignación es aparte (CU-2).
   */
  public static OrdenTrabajo preventiva(
      Long idInstalacion, String descripcion, LocalDate fechaPrevista, Instant ahora) {
    if (descripcion == null || descripcion.isBlank()) {
      throw new ReglaNegocioException("La descripción del trabajo es obligatoria.");
    }
    String limpia = descripcion.strip();
    if (limpia.length() > LARGO_MAXIMO_DESCRIPCION) {
      throw new ReglaNegocioException(
          "La descripción admite hasta " + LARGO_MAXIMO_DESCRIPCION + " caracteres.");
    }
    OrdenTrabajo ot = new OrdenTrabajo();
    ot.tipo = TipoOT.PREVENTIVA;
    ot.estado = EstadoOT.PENDIENTE;
    ot.idInstalacion = Objects.requireNonNull(idInstalacion);
    ot.descripcion = limpia;
    ot.fechaPrevista = Objects.requireNonNull(fechaPrevista, "Falta la fecha prevista.");
    ot.pendientes.add(new CambioPendiente(null, EstadoOT.PENDIENTE, Objects.requireNonNull(ahora)));
    return ot;
  }

  /**
   * Condición derivada, no un estado: tiene fecha límite, sigue abierta y ya la pasó. En pausa por
   * un tercero no vence, porque el SLA se reinicia al reanudar.
   */
  public boolean estaVencida(Instant ahora) {
    MotivoPausa motivo = pausaAbierta().map(PausaOT::getMotivo).orElse(null);
    return estado.estaAbierta() && vencida(motivo, fechaLimite, ahora);
  }

  /**
   * La regla de {@link #estaVencida} con los datos sueltos, para las consultas que no cargan la
   * entidad y ya leen solo OTs abiertas (tablero, «Mis OTs», planificación). {@code motivoPausa} es
   * el de la pausa abierta, o null si no está en pausa.
   */
  public static boolean vencida(MotivoPausa motivoPausa, Instant fechaLimite, Instant ahora) {
    boolean reiniciaSla = motivoPausa != null && motivoPausa.reiniciaSla();
    return !reiniciaSla && fechaLimite != null && ahora.isAfter(fechaLimite);
  }

  /** La pausa en curso, si está EN_PAUSA. */
  public Optional<PausaOT> pausaAbierta() {
    return pausas.stream().filter(PausaOT::estaAbierta).findFirst();
  }

  /** Las pausas de la OT, de la más vieja a la más nueva. */
  public List<PausaOT> getPausas() {
    return Collections.unmodifiableList(pausas);
  }

  /** El tramo de la cuadrilla que tiene la OT a cargo, si alguna la tiene. */
  public Optional<TramoCuadrillaOT> tramoAbierto() {
    return tramos.stream().filter(TramoCuadrillaOT::estaAbierto).findFirst();
  }

  /** Los tramos de la OT, del más viejo al más nuevo. */
  public List<TramoCuadrillaOT> getTramos() {
    return Collections.unmodifiableList(tramos);
  }

  /** Los cambios de fecha de la OT, del más viejo al más nuevo. */
  public List<Reprogramacion> getReprogramaciones() {
    return Collections.unmodifiableList(reprogramaciones);
  }

  /**
   * Tiempos de la OT hasta {@code ahora}: total desde que se generó, en pausa por motivo (la
   * abierta cuenta hasta ahora) y efectivo. Null si ya no está abierta: no se guarda cuándo se
   * cerró y el total crecería para siempre (pendiente para los informes de tiempos).
   */
  public TiemposOT tiempos(Instant ahora) {
    if (!estado.estaAbierta()) {
      return null;
    }
    Instant generada =
        Objects.requireNonNull(getCreadoEn(), "La OT debe guardarse antes de medir sus tiempos.");
    Duration total = Duration.between(generada, ahora);
    Map<MotivoPausa, Duration> enPausa = new EnumMap<>(MotivoPausa.class);
    for (PausaOT pausa : pausas) {
      enPausa.merge(pausa.getMotivo(), pausa.duracion(ahora), Duration::plus);
    }
    Duration pausado = enPausa.values().stream().reduce(Duration.ZERO, Duration::plus);
    return new TiemposOT(total, Collections.unmodifiableMap(enPausa), total.minus(pausado));
  }

  // Operaciones (Fig. 7 y Fig. 18): delegan en el estado

  /**
   * Asignar o reasignar (Jefatura, HU-05) sin motivo: sirve mientras no cambie la fecha de una OT
   * asignada.
   */
  public void asignar(Long idCuadrilla, LocalDate fechaEjecucion, Instant ahora) {
    asignar(idCuadrilla, fechaEjecucion, null, null, null, ahora);
  }

  /**
   * Asignar o reasignar. Cambiar la fecha de una OT asignada es reprogramarla y exige el motivo
   * (RF-10, CU-6 5a); en los demás casos el motivo se ignora. Deja pendiente un {@link
   * OrdenAsignada} con la cuadrilla anterior; si la cuadrilla y la fecha son las mismas, no cambia
   * nada y no hay evento. El técnico usa {@link #tomar}.
   */
  public void asignar(
      Long idCuadrilla,
      LocalDate fechaEjecucion,
      MotivoReprogramacion motivo,
      String detalle,
      Long idUsuario,
      Instant ahora) {
    Long anterior = this.idCuadrilla;
    LocalDate fechaAnterior = this.fechaEjecucion;
    boolean sinCambios =
        Objects.equals(idCuadrilla, anterior) && Objects.equals(fechaEjecucion, fechaAnterior);
    // Se valida antes de cambiar nada
    Reprogramacion reprogramacion =
        estado == EstadoOT.ASIGNADA
                && fechaAnterior != null
                && !fechaAnterior.equals(fechaEjecucion)
            ? Reprogramacion.registrar(
                this, fechaAnterior, fechaEjecucion, motivo, detalle, idUsuario)
            : null;
    estado.asignar(this, idCuadrilla, fechaEjecucion, ahora);
    if (reprogramacion != null) {
      reprogramaciones.add(reprogramacion);
    }
    if (!sinCambios) {
      pendientes.add(
          new AsignacionPendiente(
              anterior,
              idCuadrilla,
              fechaAnterior,
              fechaEjecucion,
              reprogramacion == null ? null : reprogramacion.getMotivo(),
              reprogramacion == null ? null : reprogramacion.getDetalle(),
              ahora));
    }
  }

  /**
   * El técnico toma una OT pendiente para su cuadrilla con la fecha de hoy (HU-20, CU-2 1a). Deja
   * un {@link OrdenAsignada} sin cuadrilla anterior, como una primera asignación.
   */
  public void tomar(Long idCuadrilla, LocalDate hoy, Instant ahora) {
    estado.tomar(this, idCuadrilla, hoy, ahora);
    pendientes.add(new AsignacionPendiente(null, idCuadrilla, null, hoy, null, null, ahora));
  }

  /**
   * La cuadrilla suelta la OT (HU-20): vuelve a Pendiente sin asignar. La hora de inicio se
   * conserva (es el primer inicio de la intervención); los tramos dicen quién la tuvo. Una OT
   * observada también se puede liberar (#116): la observación sigue con la OT y la ve la cuadrilla
   * que la tome.
   */
  public void liberar(Instant ahora) {
    Long cuadrilla = this.idCuadrilla; // quitarCuadrilla la pone en null
    estado.liberar(this, ahora);
    pendientes.add(new LiberacionPendiente(cuadrilla, ahora));
  }

  public void iniciar(Instant ahora) {
    estado.iniciar(this, ahora);
  }

  /** Pausa con motivo; el detalle es obligatorio con TERCERO y OTRO. */
  public void pausar(MotivoPausa motivo, String detalle, Long idUsuario, Instant ahora) {
    estado.pausar(this, motivo, detalle, idUsuario, ahora);
    PausaOT pausa = pausaAbierta().orElseThrow();
    pendientes.add(new PausaPendiente(pausa.getMotivo(), pausa.getDetalle(), idUsuario, ahora));
  }

  /** Vuelve al estado anterior a la pausa; tras un tercero, el SLA arranca completo. */
  public void reanudar(Long idUsuario, Instant ahora) {
    Optional<PausaOT> pausa = pausaAbierta();
    estado.reanudar(this, idUsuario, ahora);
    pendientes.add(
        new ReanudacionPendiente(pausa.orElseThrow().getMotivo(), idUsuario, ahora, fechaLimite));
  }

  /** Solo desde En proceso; {@code idOperacion} identifica el envío (R8). */
  public void cerrarTecnicamente(CierreTecnico cierre, UUID idOperacion, Instant ahora) {
    estado.cerrarTecnicamente(this, cierre, idOperacion, ahora);
  }

  /**
   * Si ya se cerró con ese envío: el reintento devuelve el resultado anterior sin cerrar de nuevo
   * (R8, 7b y 8a). Sigue valiendo después de validada.
   */
  public boolean cerradaCon(UUID idOperacion) {
    return idOperacion != null && idOperacion.equals(idOperacionCierre);
  }

  /** Los datos del último cierre técnico; null si nunca se cerró. */
  public CierreTecnico getCierre() {
    return cerradaEn == null ? null : new CierreTecnico(diagnostico, solucion, observacionesCierre);
  }

  /**
   * Solo desde Cerrada técnica (HU-09, CU-5). Si {@link #requiereVerificacion()} y no hay una
   * verificación «comunica», exige el motivo (3b); si no, el motivo se ignora.
   */
  public void validar(String motivoSinVerificacion, Instant ahora) {
    estado.validar(this, motivoSinVerificacion, ahora);
    if (this.motivoSinVerificacion != null) {
      pendientes.add(new SinVerificacionPendiente(this.motivoSinVerificacion, ahora));
    }
  }

  /** Vuelve a Asignada, a la misma cuadrilla, con el motivo (HU-09, CU-5 4a). */
  public void observar(String motivo, Instant ahora) {
    estado.observar(this, motivo, ahora);
    pendientes.add(new ObservacionPendiente(motivoObservacion, ahora));
  }

  /**
   * Solo desde Cerrada técnica (CU-5 3b) y si {@link #requiereVerificacion()}; si no, 409
   * /errores/verificacion-no-aplica. «No comunica» la devuelve a la misma cuadrilla.
   */
  public void verificar(ResultadoVerificacion resultado, String comentario, Instant ahora) {
    if (!requiereVerificacion()) {
      throw new VerificacionNoAplicaException();
    }
    estado.verificar(this, resultado, comentario, ahora);
    pendientes.add(new VerificacionPendiente(resultado, comentarioVerificacion, ahora));
  }

  /**
   * Si lleva verificación remota (CU-5 3b, #167): solo las OTs de incidentes detectados por
   * monitoreo, porque los problemas de comunicación los ve el Operador desde el centro de
   * monitoreo. Las de reclamos de un organismo y las preventivas (sin incidente) no la llevan.
   */
  public boolean requiereVerificacion() {
    return requiereVerificacion(incidente == null ? null : incidente.getOrigen());
  }

  /**
   * La misma regla a partir del origen del incidente (null si es preventiva), para el detalle, que
   * ya lo trae de su consulta y no carga el incidente.
   */
  public static boolean requiereVerificacion(OrigenIncidente origenIncidente) {
    return origenIncidente != null && ORIGENES_CON_VERIFICACION.contains(origenIncidente);
  }

  /**
   * Si el último cierre técnico fue dentro de la fecha límite (CU-5). Se mide con la fecha del
   * cierre, no con la de validación. Cuenta el último cierre (#116): si la Jefatura observa una OT
   * cerrada en plazo y la cuadrilla la vuelve a cerrar después del límite, queda fuera de plazo,
   * porque el cierre observado no resolvió la falla. Null si nunca se cerró o no tiene SLA.
   */
  public Boolean cerradaEnPlazo() {
    return cumplePlazo(cerradaEn, fechaLimite);
  }

  /**
   * La regla de {@link #cerradaEnPlazo()} con los datos sueltos, para las consultas que no cargan
   * la entidad (la lista de OTs por validar): cerrar justo en el límite cumple.
   */
  public static Boolean cumplePlazo(Instant cerradaEn, Instant fechaLimite) {
    if (cerradaEn == null || fechaLimite == null) {
      return null;
    }
    return !cerradaEn.isAfter(fechaLimite);
  }

  /**
   * Los momentos obligatorios (Antes y Después; Durante es opcional) sin foto en el último cierre
   * (HU-09, CU-5 3a), en ese orden. {@code fotos} son las del cierre de esta OT: las anteriores a
   * la última observación no cuentan, porque ese cierre se rechazó.
   */
  public List<MomentoFoto> momentosFaltantes(List<Adjunto> fotos) {
    Set<MomentoFoto> presentes = EnumSet.noneOf(MomentoFoto.class);
    for (Adjunto foto : fotos) {
      if (observadaEn == null || foto.getCreadoEn().isAfter(observadaEn)) {
        presentes.add(foto.getMomento());
      }
    }
    return MOMENTOS_OBLIGATORIOS.stream().filter(m -> !presentes.contains(m)).toList();
  }

  /** Si estaba en pausa, la cierra con quien anula. */
  public void anular(String motivo, Long idUsuario, Instant ahora) {
    estado.anular(this, motivo, idUsuario, ahora);
    pendientes.add(new AnulacionPendiente(motivoAnulacion, idUsuario, ahora));
  }

  /**
   * Devuelve los eventos de dominio pendientes ({@link OrdenGenerada}, {@link EstadoOrdenCambiado},
   * {@link OrdenAsignada}, {@link OrdenPausada}, {@link OrdenReanudada}, {@link OrdenLiberada},
   * {@link OrdenObservada}, {@link OrdenVerificada}, {@link OrdenValidadaSinVerificacion}, {@link
   * OrdenAnulada}) en el orden en que ocurrieron y los descarta. Se llama después de guardar,
   * porque los eventos llevan el id de la OT. {@code idUsuario} es quien hizo la acción: lo pasa el
   * servicio, que conoce al usuario actual, y queda en los eventos que no lo traen de la operación
   * (para la bitácora).
   */
  public List<Object> extraerEventos(Long idUsuario) {
    if (id == null) {
      throw new IllegalStateException("La OT debe guardarse antes de extraer sus eventos.");
    }
    List<Object> eventos = pendientes.stream().map(p -> aEvento(p, idUsuario)).toList();
    pendientes.clear();
    return eventos;
  }

  private Object aEvento(Pendiente pendiente, Long idUsuario) {
    return switch (pendiente) {
      case CambioPendiente c when c.anterior() == null ->
          new OrdenGenerada(
              id, tipo, incidente == null ? null : incidente.getId(), idUsuario, c.ocurridoEn());
      case CambioPendiente c ->
          new EstadoOrdenCambiado(id, c.anterior(), c.nuevo(), idUsuario, c.ocurridoEn());
      case AsignacionPendiente a ->
          new OrdenAsignada(
              id,
              a.cuadrillaAnterior(),
              a.cuadrillaNueva(),
              a.fechaEjecucionAnterior(),
              a.fechaEjecucion(),
              idUsuario,
              a.ocurridoEn(),
              a.motivo(),
              a.detalle());
      case PausaPendiente p ->
          new OrdenPausada(id, p.motivo(), p.detalle(), p.idUsuario(), p.ocurridoEn());
      case ReanudacionPendiente r ->
          new OrdenReanudada(id, r.motivo(), r.idUsuario(), r.ocurridoEn(), r.fechaLimite());
      case LiberacionPendiente l ->
          new OrdenLiberada(id, l.idCuadrilla(), idUsuario, l.ocurridoEn());
      case ObservacionPendiente o -> new OrdenObservada(id, o.motivo(), idUsuario, o.ocurridoEn());
      case VerificacionPendiente v ->
          new OrdenVerificada(id, v.resultado(), v.comentario(), idUsuario, v.ocurridoEn());
      case SinVerificacionPendiente s ->
          new OrdenValidadaSinVerificacion(id, s.motivo(), idUsuario, s.ocurridoEn());
      case AnulacionPendiente a -> new OrdenAnulada(id, a.motivo(), a.idUsuario(), a.ocurridoEn());
    };
  }

  // Solo las usa EstadoOT

  /**
   * Una cuadrilla nueva cierra el tramo de la anterior y abre el suyo. Si es la misma cuadrilla,
   * solo cambia la fecha de ejecución.
   */
  void registrarAsignacion(Long idCuadrilla, LocalDate fechaEjecucion, Instant ahora) {
    Objects.requireNonNull(idCuadrilla);
    if (!idCuadrilla.equals(this.idCuadrilla)) {
      cerrarTramo(ahora);
      tramos.add(TramoCuadrillaOT.abrir(this, idCuadrilla, ahora));
    }
    this.idCuadrilla = idCuadrilla;
    this.fechaEjecucion = fechaEjecucion;
  }

  /** Al liberar: sin cuadrilla tampoco hay fecha de ejecución. */
  void quitarCuadrilla(Instant ahora) {
    cerrarTramo(ahora);
    this.idCuadrilla = null;
    this.fechaEjecucion = null;
  }

  /** Abre la pausa; la valida (motivo y detalle) antes de cambiar nada. */
  void abrirPausa(MotivoPausa motivo, String detalle, Long idUsuario, Instant ahora) {
    PausaOT pausa = PausaOT.abrir(this, motivo, detalle, idUsuario, ahora);
    pausas.add(pausa);
    this.estadoAnteriorPausa = estado;
  }

  /**
   * Cierra la pausa abierta. Al reanudar tras un tercero, el SLA arranca completo: se conserva el
   * plazo (fecha límite menos inicio) y se cuenta desde ahora. Sin fecha límite queda sin definir.
   */
  void cerrarPausa(Long idUsuario, Instant ahora, boolean alReanudar) {
    PausaOT pausa = pausaAbierta().orElseThrow();
    pausa.cerrar(idUsuario, ahora);
    this.estadoAnteriorPausa = null;
    if (alReanudar && pausa.getMotivo().reiniciaSla() && fechaLimite != null) {
      Duration plazo = Duration.between(inicioSla, fechaLimite);
      this.inicioSla = ahora;
      this.fechaLimite = ahora.plus(plazo);
    }
  }

  /** Solo el primer inicio: si vuelve por una observación (HU-09), se conserva. */
  void registrarInicio(Instant ahora) {
    if (iniciadaEn == null) {
      this.iniciadaEn = Objects.requireNonNull(ahora);
    }
  }

  /** Un cierre posterior (tras una observación, HU-09) pisa los datos del anterior. */
  void registrarCierre(CierreTecnico cierre, UUID idOperacion, Instant ahora) {
    Objects.requireNonNull(cierre, "Faltan los datos del cierre.");
    this.idOperacionCierre = Objects.requireNonNull(idOperacion, "Falta el id de operación.");
    this.diagnostico = cierre.diagnostico();
    this.solucion = cierre.solucion();
    this.observacionesCierre = cierre.observaciones();
    this.cerradaEn = Objects.requireNonNull(ahora);
    // La verificación era del cierre anterior (CU-5 3b).
    this.resultadoVerificacion = null;
    this.comentarioVerificacion = null;
    this.verificadaEn = null;
  }

  void registrarValidacion(String motivoSinVerificacion, Instant ahora) {
    if (!requiereVerificacion() || resultadoVerificacion == ResultadoVerificacion.COMUNICA) {
      this.motivoSinVerificacion = null;
    } else if (motivoSinVerificacion == null || motivoSinVerificacion.isBlank()) {
      throw new VerificacionFaltanteException();
    } else if (motivoSinVerificacion.strip().length() > LARGO_MAXIMO_OBSERVACION) {
      throw new ReglaNegocioException(
          "El motivo admite hasta " + LARGO_MAXIMO_OBSERVACION + " caracteres.");
    } else {
      this.motivoSinVerificacion = motivoSinVerificacion.strip();
    }
    this.validadaEn = Objects.requireNonNull(ahora);
  }

  /** Valida el motivo antes de que EstadoOT cambie el estado: sin motivo no hay observación. */
  void registrarObservacion(String motivo, Instant ahora) {
    if (motivo == null || motivo.isBlank()) {
      throw new ReglaNegocioException("El motivo de la observación es obligatorio.");
    }
    String limpio = motivo.trim();
    if (limpio.length() > LARGO_MAXIMO_OBSERVACION) {
      throw new ReglaNegocioException(
          "El motivo de la observación admite hasta " + LARGO_MAXIMO_OBSERVACION + " caracteres.");
    }
    this.motivoObservacion = limpio;
    this.observadaEn = Objects.requireNonNull(ahora);
  }

  /** Valida el comentario antes de cambiar el estado. */
  void registrarVerificacion(ResultadoVerificacion resultado, String comentario, Instant ahora) {
    Objects.requireNonNull(resultado, "Falta el resultado de la verificación.");
    String limpio = comentario == null || comentario.isBlank() ? null : comentario.strip();
    if (limpio != null && limpio.length() > LARGO_MAXIMO_COMENTARIO_VERIFICACION) {
      throw new ReglaNegocioException(
          "El comentario admite hasta " + LARGO_MAXIMO_COMENTARIO_VERIFICACION + " caracteres.");
    }
    this.resultadoVerificacion = resultado;
    this.comentarioVerificacion = limpio;
    this.verificadaEn = Objects.requireNonNull(ahora);
  }

  /** El motivo que ve la cuadrilla cuando el cruce no comunica. */
  String motivoNoComunica() {
    return comentarioVerificacion == null
        ? PREFIJO_NO_COMUNICA
        : PREFIJO_NO_COMUNICA + " " + comentarioVerificacion;
  }

  void registrarAnulacion(String motivo, Instant ahora) {
    if (motivo == null || motivo.isBlank()) {
      throw new ReglaNegocioException("El motivo de anulación es obligatorio.");
    }
    this.motivoAnulacion = motivo.trim();
    cerrarTramo(ahora);
  }

  private void cerrarTramo(Instant ahora) {
    tramoAbierto().ifPresent(tramo -> tramo.cerrar(ahora));
  }

  void cambiarEstado(EstadoOT nuevo, Instant ahora) {
    pendientes.add(new CambioPendiente(estado, nuevo, Objects.requireNonNull(ahora)));
    this.estado = nuevo;
  }

  /** Evento todavía sin publicar: le falta el id de la OT, que se conoce al guardar. */
  private sealed interface Pendiente
      permits CambioPendiente,
          AsignacionPendiente,
          PausaPendiente,
          ReanudacionPendiente,
          AnulacionPendiente,
          LiberacionPendiente,
          ObservacionPendiente,
          VerificacionPendiente,
          SinVerificacionPendiente {}

  /** Cambio de estado; anterior null = la OT recién generada. */
  private record CambioPendiente(EstadoOT anterior, EstadoOT nuevo, Instant ocurridoEn)
      implements Pendiente {}

  private record PausaPendiente(
      MotivoPausa motivo, String detalle, Long idUsuario, Instant ocurridoEn)
      implements Pendiente {}

  private record AsignacionPendiente(
      Long cuadrillaAnterior,
      Long cuadrillaNueva,
      LocalDate fechaEjecucionAnterior,
      LocalDate fechaEjecucion,
      MotivoReprogramacion motivo,
      String detalle,
      Instant ocurridoEn)
      implements Pendiente {}

  private record AnulacionPendiente(String motivo, Long idUsuario, Instant ocurridoEn)
      implements Pendiente {}

  /** {@code fechaLimite} es la vigente después de reanudar. */
  private record ReanudacionPendiente(
      MotivoPausa motivo, Long idUsuario, Instant ocurridoEn, Instant fechaLimite)
      implements Pendiente {}

  /** {@code idCuadrilla} es la que tenía la OT antes de liberarla. */
  private record LiberacionPendiente(Long idCuadrilla, Instant ocurridoEn) implements Pendiente {}

  /** {@code motivo} ya viene sin espacios de más. */
  private record ObservacionPendiente(String motivo, Instant ocurridoEn) implements Pendiente {}

  /** {@code comentario} ya viene sin espacios de más; puede ser null. */
  private record VerificacionPendiente(
      ResultadoVerificacion resultado, String comentario, Instant ocurridoEn)
      implements Pendiente {}

  private record SinVerificacionPendiente(String motivo, Instant ocurridoEn) implements Pendiente {}
}

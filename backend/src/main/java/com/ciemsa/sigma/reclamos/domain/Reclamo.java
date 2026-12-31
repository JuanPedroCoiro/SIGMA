package com.ciemsa.sigma.reclamos.domain;

import com.ciemsa.sigma.shared.domain.BaseEntity;
import com.ciemsa.sigma.shared.domain.ReglaNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Generated;

/**
 * Reclamo recibido por un canal de mensajería (RF-31, CU-23). Nace En conversación con el primer
 * mensaje; las transiciones las decide {@link EstadoReclamo}. La instalación, la categoría y el
 * incidente son de otros módulos: se referencian por id.
 */
@Entity
@Table(name = "reclamo")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Reclamo extends BaseEntity {

  /** Sin respuesta durante este tiempo, la conversación se abandona (CU-23 *a). */
  public static final Duration INACTIVIDAD_MAXIMA = Duration.ofMinutes(30);

  /** Mensajes de la persona; si con el último no confirmó, se abandona (CU-23 *a). */
  public static final int MENSAJES_MAXIMOS = 15;

  static final int LARGO_DIRECCION = 300;
  static final int LARGO_DESCRIPCION = 2000;
  static final int LARGO_BUSQUEDA = 200;
  private static final int DIRECCION_MINIMA = 5;
  private static final int LETRAS_DESCRIPCION = 3;

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "id_reclamo")
  private Long id;

  /** REC-nnnn: lo asigna la base con una secuencia. */
  @Generated
  @Column(insertable = false, updatable = false, length = 20)
  private String numero;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private CanalReclamo canal;

  /** Id del chat en el canal. Dato personal: no se envía al modelo de IA (R16). */
  @Column(name = "id_chat", nullable = false, length = 100)
  private String idChat;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private EstadoReclamo estado;

  @Column(name = "id_instalacion")
  private Long idInstalacion;

  @Column(precision = 9, scale = 6)
  private BigDecimal latitud;

  @Column(precision = 9, scale = 6)
  private BigDecimal longitud;

  /** Cuando la persona no sabe la instalación ni puede mandar la ubicación (CU-23 3a). */
  @Column(length = 300)
  private String direccion;

  @Column(length = 2000)
  private String descripcion;

  /**
   * Propuesta de la IA (RF-32, #185): se muestra como sugerencia, nunca se aplica sola. La guarda
   * {@code ReclamoRepository.guardarPropuesta} sin subir la versión, y por eso esta entidad no
   * lleva {@code @DynamicUpdate}: la decisión tiene que escribir también estas columnas.
   */
  @Column(name = "id_categoria_falla_propuesta")
  private Long idCategoriaFallaPropuesta;

  @Column(name = "id_instalacion_propuesta")
  private Long idInstalacionPropuesta;

  @Column(name = "foto_es_semaforo")
  private Boolean fotoEsSemaforo;

  /** El incidente que generó al convertirse (CU-23 paso 12). */
  @Column(name = "id_incidente")
  private Long idIncidente;

  @Enumerated(EnumType.STRING)
  @Column(name = "motivo_descarte", length = 20)
  private MotivoDescarte motivoDescarte;

  @Column(name = "detalle_descarte", length = 500)
  private String detalleDescarte;

  /** El Operador que lo convirtió o lo descartó. */
  @Column(name = "id_usuario_decision")
  private Long idUsuarioDecision;

  @Column(name = "decidido_en")
  private Instant decididoEn;

  @Column(name = "ultimo_mensaje_en", nullable = false)
  private Instant ultimoMensajeEn;

  /** Cuándo pasó a Por revisar: ordena la bandeja del más viejo al más nuevo (#186). */
  @Column(name = "confirmado_en")
  private Instant confirmadoEn;

  /** Qué se le está preguntando; se guarda porque la app se apaga entre mensajes (#184). */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private PasoConversacion paso;

  /**
   * Sube con cada pregunta nueva y con cada dato que cambia: un botón de un turno anterior no puede
   * confirmar datos que la persona no vio.
   */
  @Column(nullable = false)
  private int turno;

  /** Ya se le ofreció mandar fotos y siguió. */
  @Column(name = "fotos_cerradas", nullable = false)
  private boolean fotosCerradas;

  /** Lo que escribió para buscar la instalación, para volver a armar los botones. */
  @Column(name = "texto_busqueda", length = LARGO_BUSQUEDA)
  private String textoBusqueda;

  /** El primer mensaje de la persona abre el reclamo (CU-23 pasos 1 y 2). */
  public static Reclamo iniciar(CanalReclamo canal, String idChat, Instant ahora) {
    Reclamo reclamo = new Reclamo();
    reclamo.canal = Objects.requireNonNull(canal);
    reclamo.idChat = Objects.requireNonNull(idChat);
    reclamo.estado = EstadoReclamo.EN_CONVERSACION;
    reclamo.paso = PasoConversacion.DONDE;
    reclamo.ultimoMensajeEn = Objects.requireNonNull(ahora);
    return reclamo;
  }

  // --- Operaciones: cada una delega en el estado ---

  /** La persona confirma el resumen (CU-23 paso 8): pasa a la bandeja del Operador. */
  public void confirmar(Instant ahora) {
    estado.confirmar(this, ahora);
  }

  public void abandonar(Instant ahora) {
    estado.abandonar(this, ahora);
  }

  /** Falla si no se puede convertir: se pregunta antes de crear el incidente. */
  public void exigirConvertible() {
    estado.validarConversion();
  }

  public void convertir(Long idIncidente, Long idUsuario, Instant ahora) {
    estado.convertir(this, idIncidente, idUsuario, ahora);
  }

  public void descartar(MotivoDescarte motivo, String detalle, Long idUsuario, Instant ahora) {
    estado.descartar(this, motivo, detalle, idUsuario, ahora);
  }

  /**
   * Sigue En conversación y pasó el tiempo máximo sin mensajes: la tarea programada lo abandona.
   */
  public boolean debeAbandonarse(Instant ahora) {
    return estado == EstadoReclamo.EN_CONVERSACION
        && !ultimoMensajeEn.plus(INACTIVIDAD_MAXIMA).isAfter(ahora);
  }

  // --- Conversación (#184): solo valen En conversación ---

  /** La persona escribió: empieza de nuevo el plazo de inactividad. */
  public void registrarMensaje(Instant ahora) {
    estado.cargarDatos(() -> this.ultimoMensajeEn = Objects.requireNonNull(ahora));
  }

  /** Reemplaza a la dirección escrita; la ubicación que mandó queda, para verla en el mapa. */
  public void indicarInstalacion(Long idInstalacion) {
    cambiarDato(
        () -> {
          this.idInstalacion = Objects.requireNonNull(idInstalacion);
          this.direccion = null;
          this.textoBusqueda = null;
        });
  }

  public void indicarUbicacion(BigDecimal latitud, BigDecimal longitud) {
    cambiarDato(
        () -> {
          this.latitud = Objects.requireNonNull(latitud);
          this.longitud = Objects.requireNonNull(longitud);
        });
  }

  public void indicarDireccion(String direccion) {
    if (!alcanzaComoDireccion(direccion)) {
      throw new ReglaNegocioException("La dirección es muy corta.");
    }
    cambiarDato(
        () -> {
          this.direccion = recortar(direccion, LARGO_DIRECCION);
          this.textoBusqueda = null;
        });
  }

  /** Las palabras de la persona, no una redacción del modelo de IA. */
  public void indicarDescripcion(String descripcion) {
    if (!alcanzaComoDescripcion(descripcion)) {
      throw new ReglaNegocioException("Falta contar qué pasó.");
    }
    cambiarDato(() -> this.descripcion = recortar(descripcion, LARGO_DESCRIPCION));
  }

  /** Se guardó una foto: van en FotoReclamo, pero el resumen que vio la persona ya no vale. */
  public void registrarFoto() {
    cambiarDato(() -> {});
  }

  /** La persona sigue sin mandar más fotos. */
  public void cerrarFotos() {
    cambiarDato(() -> this.fotosCerradas = true);
  }

  /**
   * Borra el dato que la persona quiere cambiar; {@link #avanzar} lo vuelve a preguntar y después
   * sigue en el resumen. Las fotos las borra quien llama, antes de avanzar.
   */
  public void corregir(DatoReclamo dato) {
    cambiarDato(
        () -> {
          switch (dato) {
            case DONDE -> {
              this.idInstalacion = null;
              this.latitud = null;
              this.longitud = null;
              this.direccion = null;
              this.textoBusqueda = null;
            }
            case QUE_PASO -> this.descripcion = null;
            case FOTOS -> this.fotosCerradas = false;
          }
        });
  }

  /** Pasa al primer dato que falta: dónde, qué pasó, fotos y, con todo, el resumen. */
  public void avanzar(long cantidadFotos) {
    PasoConversacion siguiente = primerPasoPendiente(cantidadFotos);
    if (siguiente != paso) {
      preguntar(siguiente);
    }
  }

  /** Hace otra pregunta dentro del mismo dato: elegir de una lista o qué corregir. */
  public void preguntar(PasoConversacion paso) {
    cambiarDato(() -> this.paso = Objects.requireNonNull(paso));
  }

  /** Varias instalaciones coinciden: guarda lo que se buscó y pregunta en ese paso. */
  public void preguntarPorBusqueda(PasoConversacion paso, String textoBusqueda) {
    cambiarDato(
        () -> {
          this.paso = Objects.requireNonNull(paso);
          this.textoBusqueda = recortar(textoBusqueda, LARGO_BUSQUEDA);
        });
  }

  public boolean tieneLugar() {
    return idInstalacion != null || latitud != null || (direccion != null && !direccion.isBlank());
  }

  public boolean tieneDescripcion() {
    return descripcion != null && !descripcion.isBlank();
  }

  /** Al menos 5 caracteres y una letra: «?» o «no» no dicen dónde es. */
  public static boolean alcanzaComoDireccion(String texto) {
    return texto != null
        && texto.strip().length() >= DIRECCION_MINIMA
        && texto.codePoints().anyMatch(Character::isLetter);
  }

  /** Al menos 3 letras: un emoji o un signo no dicen qué pasó. */
  public static boolean alcanzaComoDescripcion(String texto) {
    return texto != null
        && texto.codePoints().filter(Character::isLetter).count() >= LETRAS_DESCRIPCION;
  }

  private PasoConversacion primerPasoPendiente(long cantidadFotos) {
    if (!tieneLugar()) {
      return PasoConversacion.DONDE;
    }
    if (!tieneDescripcion()) {
      return PasoConversacion.QUE_PASO;
    }
    if (!fotosCerradas && cantidadFotos < FotoReclamo.MAXIMO_POR_RECLAMO) {
      return PasoConversacion.FOTO;
    }
    return PasoConversacion.RESUMEN;
  }

  private void cambiarDato(Runnable cambio) {
    estado.cargarDatos(
        () -> {
          cambio.run();
          this.turno++;
        });
  }

  /** Corta sin partir un emoji, que son dos caracteres. */
  private static String recortar(String texto, int largo) {
    String limpio = texto.strip();
    if (limpio.length() <= largo) {
      return limpio;
    }
    int fin = Character.isHighSurrogate(limpio.charAt(largo - 1)) ? largo - 1 : largo;
    return limpio.substring(0, fin);
  }

  // --- Solo para EstadoReclamo (de paquete): registran los datos de cada transición ---

  void registrarConfirmacion(Instant ahora) {
    if (!tieneDescripcion()) {
      throw new ReglaNegocioException("Falta qué pasó para confirmar el reclamo.");
    }
    if (!tieneLugar()) {
      throw new ReglaNegocioException("Falta la instalación, la ubicación o la dirección.");
    }
    this.confirmadoEn = Objects.requireNonNull(ahora);
  }

  void registrarConversion(Long idIncidente, Long idUsuario, Instant ahora) {
    this.idIncidente = Objects.requireNonNull(idIncidente);
    registrarDecision(idUsuario, ahora);
  }

  void registrarDescarte(MotivoDescarte motivo, String detalle, Long idUsuario, Instant ahora) {
    String limpio = detalle == null || detalle.isBlank() ? null : detalle.strip();
    if (motivo == MotivoDescarte.OTRO && limpio == null) {
      throw new ReglaNegocioException("Indicá el motivo del descarte.");
    }
    if (limpio != null && limpio.length() > 500) {
      throw new ReglaNegocioException("El detalle del descarte no puede pasar de 500 caracteres.");
    }
    this.motivoDescarte = Objects.requireNonNull(motivo);
    this.detalleDescarte = limpio;
    registrarDecision(idUsuario, ahora);
  }

  void cambiarEstado(EstadoReclamo nuevo) {
    this.estado = nuevo;
  }

  private void registrarDecision(Long idUsuario, Instant ahora) {
    this.idUsuarioDecision = Objects.requireNonNull(idUsuario);
    this.decididoEn = Objects.requireNonNull(ahora);
  }
}

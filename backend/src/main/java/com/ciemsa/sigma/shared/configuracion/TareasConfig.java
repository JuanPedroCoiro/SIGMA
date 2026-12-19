package com.ciemsa.sigma.shared.configuracion;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Habilita las tareas programadas ({@code @Scheduled}). Cada una toma la hora del {@code Clock}
 * inyectado, nunca de now(), así se prueba con un reloj fijo.
 */
@Configuration
@EnableScheduling
class TareasConfig {}

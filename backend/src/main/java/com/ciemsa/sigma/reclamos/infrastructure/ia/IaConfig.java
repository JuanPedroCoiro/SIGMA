package com.ciemsa.sigma.reclamos.infrastructure.ia;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** El adaptador se elige por {@code sigma.ia.proveedor} (SIGMA_IA_PROVEEDOR), no por perfil. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(PropiedadesIa.class)
public class IaConfig {}

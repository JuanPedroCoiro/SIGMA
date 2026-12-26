package com.ciemsa.sigma.reclamos.infrastructure.ia;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

/** El adaptador se elige por {@code sigma.ia.proveedor} (SIGMA_IA_PROVEEDOR), no por perfil. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(PropiedadesIa.class)
public class IaConfig {

  private static final URI API_ANTHROPIC = URI.create("https://api.anthropic.com");
  private static final Duration TIMEOUT_CONEXION = Duration.ofSeconds(3);

  @Bean
  @ConditionalOnProperty(name = "sigma.ia.proveedor", havingValue = "anthropic")
  ModeloIAAnthropic modeloIAAnthropic(PropiedadesIa propiedades, JsonMapper json) {
    return new ModeloIAAnthropic(
        builder(API_ANTHROPIC, propiedades.timeout()),
        json,
        propiedades.clave(),
        propiedades.modelo());
  }

  /** El tiempo total lo corta {@code InterpreteMensajes}: el de lectura no deja un pedido vivo. */
  static RestClient.Builder builder(URI api, Duration timeoutLectura) {
    HttpClient http =
        HttpClient.newBuilder()
            .connectTimeout(TIMEOUT_CONEXION)
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();
    JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory(http);
    fabrica.setReadTimeout(timeoutLectura);
    return RestClient.builder().baseUrl(api.toString()).requestFactory(fabrica);
  }
}

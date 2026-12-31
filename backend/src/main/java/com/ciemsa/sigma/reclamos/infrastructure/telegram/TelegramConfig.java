package com.ciemsa.sigma.reclamos.infrastructure.telegram;

import java.net.http.HttpClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.util.unit.DataSize;
import org.springframework.web.client.RestClient;

/**
 * Canal de Telegram (#183): existe solo con {@code sigma.canales.telegram.habilitado=true}
 * (SIGMA_TELEGRAM_HABILITADO). Apagado, la app arranca igual que sin Telegram.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnBooleanProperty("sigma.canales.telegram.habilitado")
@EnableConfigurationProperties(PropiedadesTelegram.class)
public class TelegramConfig {

  @Bean
  ClienteTelegram clienteTelegram(PropiedadesTelegram propiedades) {
    return new ClienteTelegram(builder(propiedades), propiedades.token());
  }

  @Bean
  CanalTelegram canalTelegram(
      ClienteTelegram cliente,
      @Value("${sigma.canales.foto-tamanio-maximo}") DataSize tamanioMaximoFoto) {
    return new CanalTelegram(cliente, tamanioMaximoFoto.toBytes());
  }

  /** Timeout de conexión en el cliente HTTP del JDK y de lectura en cada pedido. */
  static RestClient.Builder builder(PropiedadesTelegram propiedades) {
    HttpClient http =
        HttpClient.newBuilder()
            .connectTimeout(propiedades.timeoutConexion())
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();
    JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory(http);
    fabrica.setReadTimeout(propiedades.timeoutLectura());
    return RestClient.builder().baseUrl(propiedades.urlApi().toString()).requestFactory(fabrica);
  }
}

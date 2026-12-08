package com.ciemsa.sigma.shared.configuracion;

import java.io.IOException;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

/**
 * El frontend en la misma imagen que la API (#96): mismo origen, para la sesión por cookie y el
 * CSRF. Sirve los estáticos de classpath:/static (el build de Vite, que el Dockerfile copia ahí).
 * Una ruta de React (sin extensión y fuera de la API) que no es un archivo, como /ordenes/4 al
 * recargar, devuelve index.html y la resuelve React Router. Los controllers tienen prioridad: acá
 * solo llega lo que no es un endpoint; una ruta de la API que no existe sigue dando 404.
 */
@Configuration
public class FrontendConfig implements WebMvcConfigurer {

  private static final String ESTATICOS = "classpath:/static/";

  @Override
  public void addResourceHandlers(ResourceHandlerRegistry registry) {
    registry
        .addResourceHandler("/**")
        .addResourceLocations(ESTATICOS)
        .resourceChain(true)
        .addResolver(new RutasDeReact());
  }

  /** El archivo pedido si existe; si no, index.html para las rutas de React. */
  static class RutasDeReact extends PathResourceResolver {

    @Override
    protected Resource getResource(String ruta, Resource ubicacion) throws IOException {
      Resource pedido = ubicacion.createRelative(ruta);
      if (pedido.exists() && pedido.isReadable()) {
        return pedido;
      }
      return esRutaDeReact(ruta) ? indice() : null;
    }

    /** Ni la API ni Actuator, y sin extensión: un .js o .png que no existe es un 404. */
    static boolean esRutaDeReact(String ruta) {
      String ultimo = ruta.substring(ruta.lastIndexOf('/') + 1);
      return !ruta.startsWith("api/") && !ruta.startsWith("actuator/") && !ultimo.contains(".");
    }

    private static Resource indice() {
      Resource indice = new ClassPathResource("static/index.html");
      return indice.exists() ? indice : null;
    }
  }
}

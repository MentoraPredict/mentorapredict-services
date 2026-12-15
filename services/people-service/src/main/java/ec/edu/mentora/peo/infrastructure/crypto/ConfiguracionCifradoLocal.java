package ec.edu.mentora.peo.infrastructure.crypto;

import ec.edu.mentora.peo.application.port.out.CifradoDatosPersonalesPort;
import ec.edu.mentora.peo.infrastructure.crypto.SobreAesGcm.ClaveId;
import ec.edu.mentora.peo.infrastructure.crypto.SobreAesGcm.Contexto;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/** Explicit opt-in: incomplete configuration prevents startup. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "peo.crypto.local.enabled", havingValue = "true")
class ConfiguracionCifradoLocal {
  @Bean
  GestorClaves gestorClavesLocales(
      Environment environment,
      @Value("${peo.crypto.local.active}") String activa,
      @Value("${peo.crypto.local.allowed}") String permitidas,
      @Value("${peo.crypto.local.max-encryptions}") long limite) {
    Set<ClaveId> referencias =
        Arrays.stream(permitidas.split(",", -1))
            .map(ConfiguracionCifradoLocal::referencia)
            .collect(Collectors.toUnmodifiableSet());
    String directorio = environment.getRequiredProperty("peo.crypto.local.directory");
    String directorioUsos = environment.getProperty("peo.crypto.local.usage-directory", directorio);
    return new ClavesLocales(
        new ClavesLocales.Directorios(Path.of(directorio), Path.of(directorioUsos)),
        referencia(activa),
        referencias,
        limite);
  }

  @Bean
  CifradoPersonal cifradoPersonal(GestorClaves claves) {
    return new CifradoPersonal(claves);
  }

  @Bean
  CifradoDatosPersonalesPort cifradoDatosPersonalesPort(CifradoPersonal cifrado) {
    return (datos, tenant, persona) ->
        cifrado.sellar(datos, new Contexto(tenant, persona, "persona"));
  }

  private static ClaveId referencia(String valor) {
    String[] partes = valor.split(":", -1);
    if (partes.length != 2
        || !partes[0].matches("[A-Za-z0-9_-]{1,64}")
        || !partes[1].matches("[1-9][0-9]{0,8}")) {
      throw new IllegalArgumentException("Invalid key reference");
    }
    return new ClaveId(partes[0], Integer.parseInt(partes[1]));
  }
}

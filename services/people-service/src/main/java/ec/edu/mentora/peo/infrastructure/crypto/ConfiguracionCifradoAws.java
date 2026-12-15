package ec.edu.mentora.peo.infrastructure.crypto;

import ec.edu.mentora.peo.application.port.out.CifradoDatosPersonalesPort;
import ec.edu.mentora.peo.infrastructure.crypto.SobreAesGcm.Contexto;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.services.secretsmanager.SecretsManagerClient;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "peo.crypto.aws.enabled", havingValue = "true")
class ConfiguracionCifradoAws {
  @Bean(destroyMethod = "close")
  SecretsManagerClient secretosPeo() {
    return SecretsManagerClient.create();
  }

  @Bean
  GestorClaves gestorClavesAws(
      SecretsManagerClient cliente,
      DataSource fuente,
      @Value("${peo.crypto.aws.secret-arn}") String arn) {
    return new ClavesSecretsManager(cliente, fuente, arn);
  }

  @Bean
  CifradoPersonal cifradoPersonalAws(GestorClaves claves) {
    return new CifradoPersonal(claves);
  }

  @Bean
  CifradoDatosPersonalesPort cifradoDatosPersonalesAws(CifradoPersonal cifrado) {
    return (datos, tenant, persona) ->
        cifrado.sellar(datos, new Contexto(tenant, persona, "persona"));
  }
}

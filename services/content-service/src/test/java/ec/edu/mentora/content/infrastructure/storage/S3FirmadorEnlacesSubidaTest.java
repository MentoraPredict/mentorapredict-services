package ec.edu.mentora.content.infrastructure.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.content.application.port.out.FirmadorEnlacesSubida.EnlaceFirmado;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/** LocalStack-compatible presigned PUT links: expected object, bound headers and expiry. */
@SuppressWarnings("NullAway")
class S3FirmadorEnlacesSubidaTest {

  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-000000000001");
  private static final UUID CONTENIDO = UUID.fromString("0190f2b4-0000-7000-8000-000000000002");
  private static final UUID ARCHIVO = UUID.fromString("0190f2b4-0000-7000-8000-000000000003");
  private static final Instant AHORA = Instant.parse("2026-09-01T12:00:00Z");
  private static final Instant EXPIRA = AHORA.plusSeconds(300);
  private static final String BUCKET = "mentora-test";
  private static final String ENDPOINT = "http://localhost:4566";

  private final S3Presigner presigner = presignador();
  private final S3FirmadorEnlacesSubida firmador = new S3FirmadorEnlacesSubida(presigner, BUCKET);

  @AfterEach
  void cerrar() {
    presigner.close();
  }

  @Test
  void signsAPutLinkForTheExpectedObjectWithBoundTypeLengthAndSingleUse() {
    EnlaceFirmado enlace = firmar();

    URI uri = URI.create(enlace.url());
    assertThat(enlace.metodo()).isEqualTo("PUT");
    assertThat(enlace.expiraEn()).isEqualTo(EXPIRA);
    assertThat(uri.getScheme()).isEqualTo("http");
    assertThat(uri.getHost()).isEqualTo("localhost");
    assertThat(uri.getPort()).isEqualTo(4566);
    assertThat(uri.getPath())
        .isEqualTo(
            "/"
                + BUCKET
                + "/instituciones/"
                + TENANT
                + "/contenidos/"
                + CONTENIDO
                + "/archivos/"
                + ARCHIVO);
    assertThat(claveObjeto())
        .isEqualTo("instituciones/" + TENANT + "/contenidos/" + CONTENIDO + "/archivos/" + ARCHIVO);
  }

  @Test
  void theSignedQueryBindsMethodExpiryAndRequiredHeaders() {
    Map<String, String> query = query(firmar().url());

    assertThat(query)
        .containsEntry("X-Amz-Algorithm", "AWS4-HMAC-SHA256")
        .containsEntry("X-Amz-Expires", "300")
        .containsEntry("X-Amz-SignedHeaders", "content-length;content-type;host;if-none-match")
        .containsKey("X-Amz-Credential")
        .containsKey("X-Amz-Date")
        .containsKey("X-Amz-Signature");
    String fecha = query.get("X-Amz-Date");
    assertThat(fecha).matches("[0-9]{8}T[0-9]{6}Z");
    assertThat(query.get("X-Amz-Credential"))
        .isEqualTo("test/" + fecha.substring(0, 8) + "/us-east-1/s3/aws4_request");
    assertThat(query.get("X-Amz-Signature")).matches("[0-9a-f]{64}");
  }

  @Test
  void rejectsABlankBucketAndNonFutureExpiry() {
    assertThatThrownBy(() -> new S3FirmadorEnlacesSubida(presigner, " "))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("bucket");
    assertThatThrownBy(
            () ->
                firmador.firmarPut(
                    TENANT, CONTENIDO, ARCHIVO, "application/pdf", 2048L, AHORA, AHORA))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("future");
    assertThatThrownBy(
            () ->
                firmador.firmarPut(
                    TENANT,
                    CONTENIDO,
                    ARCHIVO,
                    "application/pdf",
                    2048L,
                    AHORA,
                    AHORA.minusSeconds(1)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("future");
  }

  private EnlaceFirmado firmar() {
    return firmador.firmarPut(TENANT, CONTENIDO, ARCHIVO, "application/pdf", 2048L, AHORA, EXPIRA);
  }

  private static String claveObjeto() {
    return S3FirmadorEnlacesSubida.claveObjeto(TENANT, CONTENIDO, ARCHIVO);
  }

  private static S3Presigner presignador() {
    return S3Presigner.builder()
        .region(Region.US_EAST_1)
        .credentialsProvider(
            StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test")))
        .endpointOverride(URI.create(ENDPOINT))
        .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
        .build();
  }

  private static Map<String, String> query(String url) {
    Map<String, String> valores = new LinkedHashMap<>();
    String raw = java.util.Objects.requireNonNull(URI.create(url).getRawQuery());
    int inicio = 0;
    while (inicio <= raw.length()) {
      int fin = raw.indexOf('&', inicio);
      String par = fin < 0 ? raw.substring(inicio) : raw.substring(inicio, fin);
      int separador = par.indexOf('=');
      valores.put(
          URLDecoder.decode(par.substring(0, separador), StandardCharsets.UTF_8),
          URLDecoder.decode(par.substring(separador + 1), StandardCharsets.UTF_8));
      if (fin < 0) {
        break;
      }
      inicio = fin + 1;
    }
    return valores;
  }
}

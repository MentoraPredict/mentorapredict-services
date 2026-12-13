package ec.edu.mentora.aca.infrastructure;

import ec.edu.mentora.aca.application.port.in.SolicitudPagina;
import ec.edu.mentora.aca.application.port.out.NivelEducativoRepositoryPort;
import ec.edu.mentora.aca.domain.NivelEducativo;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** PostgreSQL persistence adapter for education levels. */
@Component
@Profile("!test")
public class NivelEducativoJdbcAdapter implements NivelEducativoRepositoryPort {
  private final TenantJdbc jdbc;
  private final TenantJdbcQuery consultas;

  public NivelEducativoJdbcAdapter(TenantJdbc jdbc, TenantJdbcQuery consultas) {
    this.jdbc = jdbc;
    this.consultas = consultas;
  }

  @Override
  public void guardar(NivelEducativo nivel) {
    jdbc.update(
        "insert into nivel_educativo (tenant_id, id, codigo, nombre, orden, estado) values (?, ?,"
            + " ?, ?, ?, ?)",
        nivel.id(),
        nivel.codigo().valor(),
        nivel.nombre(),
        nivel.orden(),
        nivel.estado().name());
  }

  @Override
  public Optional<NivelEducativo> buscar(UUID id) {
    return consultas
        .query(
            "select id, codigo, nombre, orden, estado from nivel_educativo where tenant_id = ? and"
                + " id = ?",
            NivelEducativoMapper.ROW_MAPPER,
            id)
        .stream()
        .findFirst();
  }

  @Override
  public Optional<NivelEducativo> buscarParaValidar(UUID id) {
    return consultas
        .queryParaValidar(
            "select id, codigo, nombre, orden, estado from nivel_educativo where tenant_id = ? and"
                + " id = ? for share",
            NivelEducativoMapper.ROW_MAPPER,
            id)
        .stream()
        .findFirst();
  }

  @Override
  public Optional<NivelEducativo> buscarParaActualizar(UUID id) {
    return consultas
        .queryParaValidar(
            "select id, codigo, nombre, orden, estado from nivel_educativo where tenant_id = ? and"
                + " id = ? for update",
            NivelEducativoMapper.ROW_MAPPER,
            id)
        .stream()
        .findFirst();
  }

  @Override
  public List<NivelEducativo> pagina(SolicitudPagina solicitud) {
    return consultas.pagina(
        "select id, codigo, nombre, orden, estado from nivel_educativo where tenant_id = ?",
        NivelEducativoMapper.ROW_MAPPER,
        solicitud);
  }

  @Override
  public List<NivelEducativo> listar() {
    return consultas.query(
        "select id, codigo, nombre, orden, estado from nivel_educativo where tenant_id = ? order by"
            + " orden",
        NivelEducativoMapper.ROW_MAPPER);
  }

  @Override
  public int actualizar(NivelEducativo nivel) {
    return jdbc.update(
        "with tenant as (select ?::uuid as tenant_id) update nivel_educativo n set codigo = ?,"
            + " nombre = ?, orden = ?, estado = ? from tenant where n.tenant_id = tenant.tenant_id"
            + " and n.id = ?",
        nivel.codigo().valor(),
        nivel.nombre(),
        nivel.orden(),
        nivel.estado().name(),
        nivel.id());
  }
}

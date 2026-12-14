package ec.edu.mentora.aca.infrastructure;

import ec.edu.mentora.aca.application.port.in.SolicitudPagina;
import ec.edu.mentora.aca.application.port.out.GradoCursoRepositoryPort;
import ec.edu.mentora.aca.domain.GradoCurso;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** PostgreSQL persistence adapter for grades and courses. */
@Component
@Profile("!test")
public class GradoCursoJdbcAdapter implements GradoCursoRepositoryPort {
  private final TenantJdbc jdbc;
  private final TenantJdbcQuery consultas;

  public GradoCursoJdbcAdapter(TenantJdbc jdbc, TenantJdbcQuery consultas) {
    this.jdbc = jdbc;
    this.consultas = consultas;
  }

  @Override
  public void guardar(GradoCurso curso) {
    jdbc.update(
        "insert into grado_curso (tenant_id, id, nivel_id, codigo, nombre, orden, estado) values"
            + " (?, ?, ?, ?, ?, ?, ?)",
        curso.id(),
        curso.nivelEducativoId(),
        curso.codigo().valor(),
        curso.nombre(),
        curso.orden(),
        curso.estado().name());
  }

  @Override
  public Optional<GradoCurso> buscar(UUID id) {
    return consultas
        .query(
            "select id, nivel_id, codigo, nombre, orden, estado from grado_curso where tenant_id ="
                + " ? and id = ?",
            GradoCursoMapper.ROW_MAPPER,
            id)
        .stream()
        .findFirst();
  }

  @Override
  public Optional<GradoCurso> buscarParaValidar(UUID id) {
    return consultas
        .queryParaValidar(
            "select id, nivel_id, codigo, nombre, orden, estado from grado_curso where tenant_id ="
                + " ? and id = ? for share",
            GradoCursoMapper.ROW_MAPPER,
            id)
        .stream()
        .findFirst();
  }

  @Override
  public Optional<GradoCurso> buscarParaActualizar(UUID id) {
    return consultas
        .queryParaValidar(
            "select id, nivel_id, codigo, nombre, orden, estado from grado_curso where tenant_id ="
                + " ? and id = ? for update",
            GradoCursoMapper.ROW_MAPPER,
            id)
        .stream()
        .findFirst();
  }

  @Override
  public boolean existeActivoEnNivel(UUID nivelId) {
    return !consultas
        .query(
            "select 1 from grado_curso where tenant_id = ? and nivel_id = ? and estado = 'ACTIVO'"
                + " limit 1",
            (rs, row) -> rs.getInt(1),
            nivelId)
        .isEmpty();
  }

  @Override
  public List<GradoCurso> listarPorNivel(UUID nivelEducativoId) {
    return consultas.query(
        "select id, nivel_id, codigo, nombre, orden, estado from grado_curso where tenant_id = ?"
            + " and nivel_id = ? order by orden",
        GradoCursoMapper.ROW_MAPPER,
        nivelEducativoId);
  }

  @Override
  public List<GradoCurso> pagina(SolicitudPagina solicitud) {
    return consultas.pagina(
        "select id, nivel_id, codigo, nombre, orden, estado from grado_curso where tenant_id = ?",
        GradoCursoMapper.ROW_MAPPER,
        solicitud);
  }

  @Override
  public List<GradoCurso> paginaPorNivel(UUID nivelId, SolicitudPagina solicitud) {
    return consultas.pagina(
        "select id, nivel_id, codigo, nombre, orden, estado from grado_curso where tenant_id = ?"
            + " and nivel_id = ?",
        GradoCursoMapper.ROW_MAPPER,
        solicitud,
        nivelId);
  }

  @Override
  public List<GradoCurso> listar() {
    return consultas.query(
        "select id, nivel_id, codigo, nombre, orden, estado from grado_curso where tenant_id = ?"
            + " order by nivel_id, orden",
        GradoCursoMapper.ROW_MAPPER);
  }

  @Override
  public int actualizar(GradoCurso curso) {
    return jdbc.update(
        "with tenant as (select ?::uuid as tenant_id) update grado_curso c set nivel_id = ?, codigo"
            + " = ?, nombre = ?, orden = ?, estado = ? from tenant where c.tenant_id ="
            + " tenant.tenant_id and c.id = ?",
        curso.nivelEducativoId(),
        curso.codigo().valor(),
        curso.nombre(),
        curso.orden(),
        curso.estado().name(),
        curso.id());
  }
}

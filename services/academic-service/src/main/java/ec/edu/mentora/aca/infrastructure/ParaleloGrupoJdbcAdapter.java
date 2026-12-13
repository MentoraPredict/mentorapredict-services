package ec.edu.mentora.aca.infrastructure;

import ec.edu.mentora.aca.application.port.out.ParaleloGrupoRepositoryPort;
import ec.edu.mentora.aca.domain.ParaleloGrupo;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** PostgreSQL persistence adapter for groups/parallels and their capacity. */
@Component
@Profile("!test")
public class ParaleloGrupoJdbcAdapter implements ParaleloGrupoRepositoryPort {
  private final TenantJdbc jdbc;
  private final TenantJdbcQuery consultas;

  public ParaleloGrupoJdbcAdapter(TenantJdbc jdbc, TenantJdbcQuery consultas) {
    this.jdbc = jdbc;
    this.consultas = consultas;
  }

  @Override
  public void guardar(ParaleloGrupo grupo) {
    jdbc.update(
        "insert into paralelo_grupo (tenant_id, id, periodo_id, curso_id, codigo, capacidad,"
            + " ocupados, estado, version) values (?, ?, ?, ?, ?, ?, ?, ?, ?)",
        grupo.id(),
        grupo.periodoAcademicoId(),
        grupo.gradoCursoId(),
        grupo.codigo().valor(),
        grupo.cupo().capacidad(),
        grupo.cupo().ocupados(),
        grupo.estado().name(),
        grupo.version());
  }

  @Override
  public Optional<ParaleloGrupo> buscar(UUID id) {
    return consultas
        .query(
            "select id, periodo_id, curso_id, codigo, capacidad, ocupados, estado, version from"
                + " paralelo_grupo where tenant_id = ? and id = ?",
            ParaleloGrupoMapper.ROW_MAPPER,
            id)
        .stream()
        .findFirst();
  }

  @Override
  public List<ParaleloGrupo> listarPorPeriodo(UUID periodoId) {
    return consultas.query(
        "select id, periodo_id, curso_id, codigo, capacidad, ocupados, estado, version from"
            + " paralelo_grupo where tenant_id = ? and periodo_id = ? order by curso_id, codigo",
        ParaleloGrupoMapper.ROW_MAPPER,
        periodoId);
  }

  @Override
  public List<ParaleloGrupo> listar() {
    return consultas.query(
        "select id, periodo_id, curso_id, codigo, capacidad, ocupados, estado, version from"
            + " paralelo_grupo where tenant_id = ? order by periodo_id, curso_id, codigo",
        ParaleloGrupoMapper.ROW_MAPPER);
  }

  @Override
  public boolean existeOperativoEnPeriodoVigente(UUID cursoId) {
    return !consultas
        .query(
            "select 1 from paralelo_grupo g join periodo_academico p on p.tenant_id = g.tenant_id"
                + " and p.id = g.periodo_id where g.tenant_id = ? and g.curso_id = ? and g.estado"
                + " in ('PLANIFICADO', 'ABIERTO') and p.estado in ('PLANIFICADO', 'ACTIVO') limit"
                + " 1",
            (rs, row) -> rs.getInt(1),
            cursoId)
        .isEmpty();
  }

  @Override
  public int actualizarCupo(UUID id, int capacidad, long versionEsperada) {
    return jdbc.update(
        "with tenant as (select ?::uuid as tenant_id) update paralelo_grupo g set capacidad = ?,"
            + " version = version + 1 from tenant where g.tenant_id = tenant.tenant_id and g.id = ?"
            + " and g.version = ? and g.ocupados <= ?",
        capacidad,
        id,
        versionEsperada,
        capacidad);
  }
}

package ec.edu.mentora.peo.infrastructure;

import ec.edu.mentora.peo.application.port.out.VinculosRepositoryPort;
import ec.edu.mentora.peo.domain.VinculoEstudianteRepresentante;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class VinculosJdbcAdapter implements VinculosRepositoryPort {
  private final TenantJdbc jdbc;

  public VinculosJdbcAdapter(TenantJdbc jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  @Transactional
  public void guardar(VinculoEstudianteRepresentante vinculo) {
    jdbc.update(
        "insert into vinculo_estudiante_representante (tenant_id, estudiante_id, representante_id, tipo, principal) values (?, ?, ?, ?, ?) "
            + "on conflict (tenant_id, estudiante_id, representante_id) do update set tipo = excluded.tipo, principal = excluded.principal",
        vinculo.estudianteId(),
        vinculo.representanteId(),
        vinculo.tipo().name(),
        vinculo.principal());
  }

  @Override
  @Transactional(readOnly = true)
  public List<VinculoEstudianteRepresentante> porEstudiante(UUID estudianteId) {
    return jdbc.query(
        "select estudiante_id, representante_id, tipo, principal from vinculo_estudiante_representante "
            + "where tenant_id = ? and estudiante_id = ? order by representante_id",
        (rs, row) ->
            new VinculoEstudianteRepresentante(
                Objects.requireNonNull(rs.getObject("estudiante_id", UUID.class)),
                Objects.requireNonNull(rs.getObject("representante_id", UUID.class)),
                VinculoEstudianteRepresentante.TipoVinculo.valueOf(
                    Objects.requireNonNull(rs.getString("tipo"))),
                rs.getBoolean("principal")),
        estudianteId);
  }
}

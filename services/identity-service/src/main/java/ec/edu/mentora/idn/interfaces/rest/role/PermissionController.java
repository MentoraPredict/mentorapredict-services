package ec.edu.mentora.idn.interfaces.rest.role;

import ec.edu.mentora.idn.domain.role.PermissionCatalogue;
import ec.edu.mentora.idn.interfaces.rest.api.PermissionsApi;
import ec.edu.mentora.idn.interfaces.rest.model.PermissionCatalogueResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** REST adapter for the permission catalogue. */
@RestController
public class PermissionController implements PermissionsApi {

  @Override
  public ResponseEntity<PermissionCatalogueResponse> listPermissions() {
    return ResponseEntity.ok(new PermissionCatalogueResponse(PermissionCatalogue.all()));
  }
}

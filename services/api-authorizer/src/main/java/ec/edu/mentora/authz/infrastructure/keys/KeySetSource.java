package ec.edu.mentora.authz.infrastructure.keys;

import java.io.IOException;
import java.net.URI;

/** Where key sets are downloaded from. */
interface KeySetSource {

  String download(URI address) throws IOException;
}

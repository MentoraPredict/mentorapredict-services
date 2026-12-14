/**
 * Writes the audit record of a read of sensitive data, and refuses the read when it cannot be
 * written (RF-AUD-009, HU-AUD-009). The record follows {@code
 * libs/contracts/audit/audit-record-events-v1.md} and goes to the outbox of the service, in the
 * transaction of the read.
 *
 * <p>Use {@link ec.edu.mentora.platform.audit.FailClosedAudit#beforeReading} inside a transaction:
 * the data is only fetched after the record is in the outbox. The relay of the service publishes
 * the message with the key {@code <tenant>:<resource>}, both of which the message itself names.
 *
 * <p>{@link ec.edu.mentora.platform.audit.JdbcProducerSequence} needs this table in the database of
 * the service:
 *
 * <pre>{@code
 * CREATE TABLE audit_producer_sequence (
 *     tenant_id uuid PRIMARY KEY,
 *     value bigint NOT NULL
 * );
 * }</pre>
 */
@NullMarked
package ec.edu.mentora.platform.audit;

import org.jspecify.annotations.NullMarked;

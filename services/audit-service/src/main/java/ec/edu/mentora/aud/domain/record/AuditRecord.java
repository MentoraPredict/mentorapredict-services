package ec.edu.mentora.aud.domain.record;

import java.time.Instant;

/**
 * A stored entry with its place in the chain.
 *
 * @param entry what was recorded
 * @param number the position in the chain of the institution, from 1 and without gaps
 * @param recordedAt when this service stored it
 * @param previousHash the hash of the previous record in hexadecimal
 * @param hash the hash of this record in hexadecimal
 */
public record AuditRecord(
    AuditEntry entry, long number, Instant recordedAt, String previousHash, String hash) {}

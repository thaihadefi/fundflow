package com.fundflow.investor;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Only an explicit download reads the content column into Java. */
@Repository
class DocumentRepository {
    record Metadata(String type, String fileName, long size, Instant uploadedAt) {}

    private final JdbcClient db;

    DocumentRepository(JdbcClient db) {
        this.db = db;
    }

    List<Metadata> list(UUID id) {
        return db.sql("""
                SELECT type, file_name, octet_length(content) AS size, uploaded_at
                FROM investor_document WHERE investor_id = ?
                """).param(id).query(Metadata.class).list();
    }

    Optional<DocumentService.Download> read(UUID id, String type) {
        return db.sql("SELECT file_name, content_type, content FROM investor_document WHERE investor_id = ? AND type = ?")
                .params(id, type).query(DocumentService.Download.class).optional();
    }

    void save(UUID id, String type, String name, String mime, byte[] bytes) {
        db.sql("""
                INSERT INTO investor_document (investor_id, type, file_name, content_type, content, uploaded_at)
                VALUES (?, ?, ?, ?, ?, clock_timestamp())
                ON CONFLICT (investor_id, type) DO UPDATE SET file_name = excluded.file_name,
                    content_type = excluded.content_type, content = excluded.content, uploaded_at = excluded.uploaded_at
                """).params(id, type, name, mime, bytes).update();
    }

    void removeOtherTypes(UUID id, List<String> types) {
        db.sql("DELETE FROM investor_document WHERE investor_id = :id AND type NOT IN (:types)")
                .param("id", id).param("types", types).update();
    }
}

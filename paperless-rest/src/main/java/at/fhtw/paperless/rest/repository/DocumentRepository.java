package at.fhtw.paperless.rest.repository;

import at.fhtw.paperless.rest.entity.Document;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DocumentRepository extends JpaRepository<Document, Long> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from Document d where d.id = :id")
    java.util.Optional<Document> findForSummaryUpdate(@Param("id") Long id);

    boolean existsByCategoryId(Long categoryId);

    @Modifying
    @Query(value = "DELETE FROM document_labels WHERE label_id = :labelId", nativeQuery = true)
    void deleteLabelReference(@Param("labelId") Long labelId);
}

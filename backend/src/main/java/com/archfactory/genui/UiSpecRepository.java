package com.archfactory.genui;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface UiSpecRepository extends JpaRepository<UiSpecEntity, UUID> {

    List<UiSpecEntity> findByLineageIdOrderByVersionAsc(UUID lineageId);

    @Query("""
            select s from UiSpecEntity s
            where s.version = (
                select max(other.version) from UiSpecEntity other where other.lineageId = s.lineageId
            )
            order by s.createdAt desc
            """)
    List<UiSpecEntity> findLatestPerLineage();

    @Query("select coalesce(max(s.version), 0) from UiSpecEntity s where s.lineageId = :lineageId")
    int findMaxVersion(UUID lineageId);
}

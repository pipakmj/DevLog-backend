package com.devlog.devlog.auth.repository;

import com.devlog.devlog.auth.entity.PostEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface PostRepository extends JpaRepository<PostEntity, Long> {
    @Modifying(flushAutomatically = true)
    @Query("update PostEntity p set p.project = null where p.project.id = :projectId")
    void detachFromProject(@Param("projectId") Long projectId);
}

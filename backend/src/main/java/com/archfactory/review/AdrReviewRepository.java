package com.archfactory.review;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AdrReviewRepository extends JpaRepository<AdrReview, UUID> {

    List<AdrReview> findAllByOrderByCreatedAtDesc();
}

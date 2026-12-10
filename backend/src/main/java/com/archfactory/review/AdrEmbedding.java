package com.archfactory.review;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * Stores the hash of an ADR next to a future embedding.
 * TODO(real-integration): populate the unmapped vector column from a local Ollama embedding model
 * and use it for similar-ADR search. The column stays null in this MVP. Do not call an external embedding API.
 */
@Entity
@Table(name = "adr_embedding")
public class AdrEmbedding {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "review_id", nullable = false)
    private UUID reviewId;

    @Column(name = "content_sha256", nullable = false, length = 64)
    private String contentSha256;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    protected AdrEmbedding() {
    }

    public static AdrEmbedding placeholder(UUID reviewId, String contentSha256) {
        AdrEmbedding row = new AdrEmbedding();
        row.reviewId = reviewId;
        row.contentSha256 = contentSha256;
        row.createdAt = OffsetDateTime.now(ZoneOffset.UTC);
        return row;
    }

    public Long getId() {
        return id;
    }

    public UUID getReviewId() {
        return reviewId;
    }

    public String getContentSha256() {
        return contentSha256;
    }
}

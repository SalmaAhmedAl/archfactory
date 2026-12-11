package com.archfactory.factory;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface FactoryRunRepository extends JpaRepository<FactoryRun, UUID> {

    List<FactoryRun> findAllByOrderByCreatedAtDesc();

    java.util.Optional<FactoryRun> findByWebhookDeliveryId(String webhookDeliveryId);
}

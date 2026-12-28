package com.cipherly.server.todevice;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ToDeviceRepository extends JpaRepository<ToDeviceRecord, Long> {

    List<ToDeviceRecord> findByRecipientIdAndDeliveredAtIsNullOrderById(UUID recipientId, Limit limit);

    List<ToDeviceRecord> findByRecipientIdAndIdIn(UUID recipientId, Collection<Long> ids);
}
